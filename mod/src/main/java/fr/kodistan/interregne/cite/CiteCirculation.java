package fr.kodistan.interregne.cite;

import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonPrimitive;
import fr.kodistan.interregne.cite.CitePlan.Element;
import fr.kodistan.interregne.cite.CitePlan.Line;
import fr.kodistan.interregne.cite.CitePlan.Shape;
import fr.kodistan.interregne.cite.build.Site;
import net.minecraft.core.Direction;
import org.jetbrains.annotations.Nullable;

import java.util.ArrayList;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

/**
 * The logical plan (plan-circulation.json, mod/docs/cite-imperiale-plan-logique.md) once applied to a {@link CitePlan}:
 * what changed in the plan itself (roads, canals, moved plots, entrances) is done by {@link #apply}; what the plan has no
 * place for (path ranks and ends, squares, bridges, forecourts, doors, lots) is kept here for the streets, the decoration
 * mask ({@link CiteClearance}) and the tests. Format: docs/oneshot/cite-plan-logique-conception.md §3.
 */
public final class CiteCirculation
{
    /**
     * A path. {@code stair} paths belong to the Grand Staircase and {@code ref} paths (lanes) to their own structure:
     * neither is in {@link CitePlan#roads}, both are kept for the mask.
     */
    public record Path(String id, int rank, double[][] line, double width, @Nullable String end, boolean stair, @Nullable String ref,
                       @Nullable String replaces)
    {
        /** Whether this path became a road of the plan. */
        public boolean paved()
        {
            return !stair && ref == null;
        }

        public boolean containsBlock(final int x, final int z)
        {
            return CitePlan.Geo.distToPolyline(line, false, x + 0.5, z + 0.5) <= width / 2;
        }
    }

    /**
     * A free area of the plan: a square, a bridge or a forecourt, as a rectangle or as a band along a line. A square that
     * only names an existing element ({@code ref}) has neither.
     */
    public record Zone(String id, @Nullable Shape shape, @Nullable double[][] line, double width, @Nullable String ref, boolean cleared)
    {
        public boolean containsBlock(final int x, final int z)
        {
            if (shape != null)
            {
                return shape.containsBlock(x, z);
            }
            return line != null && CitePlan.Geo.distToPolyline(line, false, x + 0.5, z + 0.5) <= width / 2;
        }

        /** Whether the zone is drawn on the ground (rectangle or band), not just a name. */
        public boolean drawn()
        {
            return shape != null || line != null;
        }
    }

    /** A door the plan declares, the side it is on (raw text: "vers le croissant" too) and the path or square it looks at. */
    public record Door(double x, double z, @Nullable String facade, @Nullable String looksAt)
    {
    }

    /** One building of a group (a house, a stall, a shop of a row), inside its parent's plot. */
    public record Lot(String parent, String id, Shape shape, @Nullable String facade, @Nullable Door door, JsonObject data)
    {
    }

    public final String               variant;
    public final List<Path>           paths        = new ArrayList<>();
    public final List<Zone>           squares      = new ArrayList<>();
    public final List<Zone>           bridges      = new ArrayList<>();
    public final List<Zone>           cleared      = new ArrayList<>();
    /** Names of the canals that are gutters (one row of water, no quay): dug apart by the streets. */
    public final Set<String>          gutters      = new LinkedHashSet<>();
    /** Elements walked on (their floor is a path): never an obstacle. */
    public final Set<String>          walkable     = new LinkedHashSet<>();
    /** Element id → its declared door: the entrance of its plot, on the plot's edge. */
    public final Map<String, Door>    doors        = new LinkedHashMap<>();
    /**
     * Element id (or "parent.lot" for a lot) → the building's own door {x, z} when it is not on the plot's edge
     * ("porte_batiment": behind a forecourt, a porch, a yard). Absent: the building's door is the plot's entrance.
     */
    public final Map<String, double[]> buildingDoors = new LinkedHashMap<>();
    /** Element ids (or "parent.lot") whose building door is an open threshold with no door block ("entree_ouverte"). */
    public final Set<String>          openEntries  = new LinkedHashSet<>();
    /** Element id → its declared façade (cardinal for a building). */
    public final Map<String, String>  facades      = new LinkedHashMap<>();
    /** Parent id → its lots, in plan order. */
    public final Map<String, List<Lot>> lots       = new LinkedHashMap<>();
    /** Elements given a new plot. */
    public final Set<String>          moved        = new LinkedHashSet<>();
    /** Element id → the side it faced before the roads changed, now its "entree" (it named none and has no façade). */
    public final Map<String, String>  frozen       = new LinkedHashMap<>();
    /** Ids under "batiments" that name no element of the plan (the controller reports them too). */
    public final List<String>         unknown      = new ArrayList<>();
    /** The roads and canals as they were before the paths and the water variant replaced some (export for the controller). */
    public final List<Line>           originalRoads;
    public final List<Line>           originalCanals;

    private CiteCirculation(final String variant, final List<Line> roads, final List<Line> canals)
    {
        this.variant = variant;
        this.originalRoads = Collections.unmodifiableList(new ArrayList<>(roads));
        this.originalCanals = Collections.unmodifiableList(new ArrayList<>(canals));
    }

    /** The water variant the plan retains ("eaux" › "defaut"). */
    public static String defaultVariant(final JsonObject json)
    {
        final JsonObject waters = json.has("eaux") ? json.getAsJsonObject("eaux") : null;
        return waters != null && waters.has("defaut") ? waters.get("defaut").getAsString() : "actuel";
    }

    @Nullable
    public Path path(final String id)
    {
        for (final Path p : paths)
        {
            if (p.id().equals(id))
            {
                return p;
            }
        }
        return null;
    }

    /** The lots of an element, empty when it has none. */
    public List<Lot> lotsOf(final String parent)
    {
        return lots.getOrDefault(parent, List.of());
    }

    /**
     * Applies the logical plan to {@code plan}, in this order: orientations that depend on the roads are frozen, plots
     * move, façades set their entrance, paths replace their roads, the water variant replaces its canal.
     */
    static CiteCirculation apply(final CitePlan plan, final JsonObject json, final String variant)
    {
        final CiteCirculation c = new CiteCirculation(variant, plan.roads, plan.canals);
        final JsonObject buildings = json.has("batiments") ? json.getAsJsonObject("batiments") : new JsonObject();

        for (final Map.Entry<String, JsonElement> entry : buildings.entrySet())
        {
            if (plan.element(entry.getKey()) == null)
            {
                c.unknown.add(entry.getKey());
            }
        }

        // 1. Freeze, on the roads of today, the side faced by every element that names none: replacing the roads must not
        // turn a building that the plan does not move or rotate (the quarters 26/27, the tolls, the plots outside the walls).
        for (int i = 0; i < plan.elements.size(); i++)
        {
            final Element e = plan.elements.get(i);
            final JsonObject b = object(buildings, e.id());
            if ((e.entree() != null && !e.entree().isJsonNull()) || (b != null && b.has("facade")) || (b != null && b.get("deplace") != null && b.get("deplace").isJsonObject()))
            {
                continue;
            }
            final String side = french(Site.entrance(plan, e));
            c.frozen.put(e.id(), side);
            plan.elements.set(i, withEntrance(e, new JsonPrimitive(side)));
        }

        // 2. Moved plots: new shape and height, data() rewritten too (some structures read their plot from it). 24 of the
        // 38 "deplace" are null: only an object moves.
        for (final Map.Entry<String, JsonElement> entry : buildings.entrySet())
        {
            final JsonElement move = entry.getValue().getAsJsonObject().get("deplace");
            final int index = indexOf(plan, entry.getKey());
            if (move == null || !move.isJsonObject() || index < 0)
            {
                continue;
            }
            plan.elements.set(index, moved(plan.elements.get(index), move.getAsJsonObject()));
            c.moved.add(entry.getKey());
        }

        // 3. Doors, façades and lots.
        for (final Map.Entry<String, JsonElement> entry : buildings.entrySet())
        {
            final String id = entry.getKey();
            final JsonObject b = entry.getValue().getAsJsonObject();
            final String facade = text(b, "facade");
            final double[] door = point(b.get("porte"));
            if (door != null)
            {
                c.doors.put(id, new Door(door[0], door[1], facade, text(b, "regarde")));
            }
            buildingDoor(c, id, b);
            if (facade != null)
            {
                c.facades.put(id, facade);
            }
            final int index = indexOf(plan, id);
            if (index >= 0 && facade != null && cardinal(facade) != null)
            {
                plan.elements.set(index, withEntrance(plan.elements.get(index), entrance(plan.elements.get(index), facade, door)));
            }
            if (b.has("lots"))
            {
                final List<Lot> list = new ArrayList<>();
                for (final JsonElement l : b.getAsJsonArray("lots"))
                {
                    final JsonObject o = l.getAsJsonObject();
                    final double[] p = point(o.get("porte"));
                    // A lot's façade stays raw text ("vers le croissant" has no cardinal side): its structure reads it
                    final String lotFacade = text(o, "facade");
                    list.add(new Lot(id, o.get("id").getAsString(), CitePlan.shape(o), lotFacade,
                      p == null ? null : new Door(p[0], p[1], lotFacade, text(o, "regarde")), o));
                    buildingDoor(c, id + "." + o.get("id").getAsString(), o);
                }
                c.lots.put(id, Collections.unmodifiableList(list));
            }
        }

        // 4. Paths: a path replaces the road of that exact name, then becomes a road itself (stairs and lanes excepted).
        if (json.has("chemins"))
        {
            for (final JsonElement e : json.getAsJsonArray("chemins"))
            {
                final JsonObject o = e.getAsJsonObject();
                final Path path = new Path(o.get("id").getAsString(), o.has("rang") ? o.get("rang").getAsInt() : 3, CitePlan.points(o.getAsJsonArray("line")),
                  o.get("largeur").getAsDouble(), text(o, "fin"), o.has("escalier") && o.get("escalier").getAsBoolean(), text(o, "ref"), text(o, "remplace"));
                c.paths.add(path);
                if (path.replaces() != null)
                {
                    remove(plan.roads, path.replaces(), "road", path.id());
                }
                if (path.paved())
                {
                    plan.roads.add(new Line(path.id(), path.line(), path.width()));
                }
            }
        }

        // 5. Water: the retained variant replaces or removes canals by exact name.
        final JsonObject waters = json.has("eaux") ? json.getAsJsonObject("eaux") : new JsonObject();
        final JsonObject variants = waters.has("variantes") ? waters.getAsJsonObject("variantes") : new JsonObject();
        if (variants.has(variant))
        {
            for (final JsonElement e : variants.getAsJsonArray(variant))
            {
                final JsonObject o = e.getAsJsonObject();
                final String target = text(o, "remplace") != null ? text(o, "remplace") : text(o, "supprime");
                if (target != null)
                {
                    remove(plan.canals, target, "canal", "variant " + variant);
                }
                if (o.has("supprime") || !o.has("line"))
                {
                    continue;
                }
                final String name = text(o, "id") != null ? text(o, "id") : text(o, "name");
                plan.canals.add(new Line(name, CitePlan.points(o.getAsJsonArray("line")), o.get("largeur").getAsDouble()));
                if ("rigole".equals(text(o, "nature")))
                {
                    c.gutters.add(name);
                }
            }
        }
        else if (!variant.equals("actuel"))
        {
            throw new IllegalStateException("plan-circulation.json: no water variant " + variant);
        }

        // 6. What the plan has no place for: squares, bridges, forecourts, walkable elements.
        zones(json, "places", c.squares);
        zones(json, "ponts", c.bridges);
        zones(json, "degages", c.cleared);
        if (json.has("traversables"))
        {
            for (final JsonElement e : json.getAsJsonArray("traversables"))
            {
                c.walkable.add(e.isJsonObject() ? e.getAsJsonObject().get("id").getAsString() : e.getAsString());
            }
        }
        return c;
    }

    /** The building's own door, or the plot's entrance when the plan declares none apart; null when it declares neither. */
    @Nullable
    public double[] buildingDoor(final String id)
    {
        final double[] own = buildingDoors.get(id);
        if (own != null)
        {
            return own;
        }
        final Door door = doors.get(id);
        return door == null ? null : new double[] {door.x(), door.z()};
    }

    private static void buildingDoor(final CiteCirculation c, final String id, final JsonObject b)
    {
        final double[] own = point(b.get("porte_batiment"));
        if (own != null)
        {
            c.buildingDoors.put(id, own);
        }
        if (b.has("entree_ouverte") && b.get("entree_ouverte").getAsBoolean())
        {
            c.openEntries.add(id);
        }
    }

    /**
     * The door itself when it lies on the declared side ({@link Site#entrance} turns a point into the side it is on), else
     * the side: a door off-centre (the auction house, the casino) keeps its place, a door on a near-square plot that would
     * read as another side does not turn the building.
     */
    private static JsonElement entrance(final Element e, final String facade, @Nullable final double[] door)
    {
        if (door != null)
        {
            final JsonArray point = new JsonArray();
            point.add(door[0]);
            point.add(door[1]);
            final double[] b = e.shape().bounds();
            final double dx = door[0] - (b[0] + b[2]) / 2;
            final double dz = door[1] - (b[1] + b[3]) / 2;
            final Direction side = Math.abs(dx) > Math.abs(dz) ? (dx > 0 ? Direction.EAST : Direction.WEST) : (dz > 0 ? Direction.SOUTH : Direction.NORTH);
            if (side == cardinal(facade))
            {
                return point;
            }
        }
        return new JsonPrimitive(facade);
    }

    @Nullable
    public static Direction cardinal(final String side)
    {
        return switch (side)
        {
            case "nord", "north" -> Direction.NORTH;
            case "sud", "south" -> Direction.SOUTH;
            case "est", "east" -> Direction.EAST;
            case "ouest", "west" -> Direction.WEST;
            default -> null;
        };
    }

    public static String french(final Direction d)
    {
        return switch (d)
        {
            case NORTH -> "nord";
            case EAST -> "est";
            case WEST -> "ouest";
            default -> "sud";
        };
    }

    private static Element withEntrance(final Element e, final JsonElement entree)
    {
        final JsonObject data = e.data().deepCopy();
        data.add("entree", entree);
        return new Element(e.id(), e.ref(), e.name(), e.kind(), e.y(), e.shape(), e.structure(), entree, data);
    }

    private static Element moved(final Element e, final JsonObject move)
    {
        final JsonObject data = e.data().deepCopy();
        for (final String key : new String[] {"rect", "circle", "ring", "arc", "poly"})
        {
            data.remove(key);
        }
        for (final String key : new String[] {"rect", "circle", "ring", "arc", "poly"})
        {
            if (move.has(key))
            {
                data.add(key, move.get(key).deepCopy());
            }
        }
        final int y = move.has("y") ? move.get("y").getAsInt() : e.y();
        data.addProperty("y", y);
        return new Element(e.id(), e.ref(), e.name(), e.kind(), y, CitePlan.shape(data), e.structure(), e.entree(), data);
    }

    private static void zones(final JsonObject json, final String key, final List<Zone> into)
    {
        if (!json.has(key))
        {
            return;
        }
        for (final JsonElement e : json.getAsJsonArray(key))
        {
            final JsonObject o = e.getAsJsonObject();
            final boolean rect = o.has("rect") || o.has("circle") || o.has("poly");
            final double[][] line = o.has("line") ? CitePlan.points(o.getAsJsonArray("line")) : null;
            into.add(new Zone(o.get("id").getAsString(), rect ? CitePlan.shape(o) : null, line, o.has("largeur") ? o.get("largeur").getAsDouble() : 0,
              text(o, "ref"), o.has("degagee") && o.get("degagee").getAsBoolean()));
        }
    }

    private static void remove(final List<Line> lines, final String name, final String what, final String by)
    {
        if (!lines.removeIf(l -> l.name().equals(name)))
        {
            throw new IllegalStateException("plan-circulation.json: " + by + " replaces the " + what + " \"" + name + "\", which the plan does not have");
        }
    }

    private static int indexOf(final CitePlan plan, final String id)
    {
        for (int i = 0; i < plan.elements.size(); i++)
        {
            if (plan.elements.get(i).id().equals(id))
            {
                return i;
            }
        }
        return -1;
    }

    @Nullable
    private static JsonObject object(final JsonObject parent, final String key)
    {
        final JsonElement e = parent.get(key);
        return e != null && e.isJsonObject() ? e.getAsJsonObject() : null;
    }

    @Nullable
    private static String text(final JsonObject o, final String key)
    {
        final JsonElement e = o.get(key);
        return e != null && e.isJsonPrimitive() ? e.getAsString() : null;
    }

    @Nullable
    private static double[] point(@Nullable final JsonElement e)
    {
        if (e == null || !e.isJsonArray())
        {
            return null;
        }
        final JsonArray a = e.getAsJsonArray();
        return new double[] {a.get(0).getAsDouble(), a.get(1).getAsDouble()};
    }
}
