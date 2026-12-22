package fr.kodistan.interregne.cite.build;

import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import fr.kodistan.interregne.cite.CiteCirculation;
import fr.kodistan.interregne.cite.CitePlan;
import fr.kodistan.interregne.cite.CitePlan.Element;
import fr.kodistan.interregne.cite.CitePlan.Line;
import fr.kodistan.interregne.cite.CiteTerrain;
import net.minecraft.core.Direction;
import org.jetbrains.annotations.Nullable;

import java.util.Locale;
import java.util.Random;
import java.util.function.IntBinaryOperator;

/**
 * Where a structure is built and what it may know about it: its plot in its own frame, the ground, its seed, the plan.
 * Local coordinates: x 0…width-1 along the front, z 0…depth-1 from the back (z = 0) to the front (z = depth-1, the
 * entrance side, facing south before the frame turns it); Y is absolute (the plan's, river at Y62).
 */
public final class Site
{
    /**
     * Whether a plan column belongs to the plot.
     */
    public interface Area
    {
        boolean contains(int x, int z);
    }

    private final Canvas            root;
    private final Frame             frame;
    private final Canvas            canvas;
    private final int               width;
    private final int               depth;
    private final int               y;
    private final long              seed;
    private final IntBinaryOperator ground;
    private final Area              area;
    private final String            key;
    @Nullable
    private final CitePlan          plan;
    @Nullable
    private final Element           element;

    private Site(final Canvas root, final Frame frame, final int width, final int depth, final int y, final long seed, final IntBinaryOperator ground,
      final Area area, final String key, @Nullable final CitePlan plan, @Nullable final Element element)
    {
        this.root = root;
        this.frame = frame;
        this.canvas = frame.equals(Frame.IDENTITY) ? root : new LocalCanvas(root, frame);
        this.width = width;
        this.depth = depth;
        this.y = y;
        this.seed = seed;
        this.ground = ground;
        this.area = area;
        this.key = key;
        this.plan = plan;
        this.element = element;
    }

    /**
     * The plot of a plan element, its frame turned toward its entrance.
     */
    public static Site of(final CitePlan plan, final CiteTerrain terrain, final Element element, final Canvas root, final String structure)
    {
        return of(plan, terrain::ground, element, root, structure);
    }

    /**
     * The same on a ground of one's own (a test's flat ground).
     */
    public static Site of(final CitePlan plan, final IntBinaryOperator ground, final Element element, final Canvas root, final String structure)
    {
        final double[] b = element.shape().bounds();
        final int x0 = (int) Math.ceil(b[0] - 0.5);
        final int z0 = (int) Math.ceil(b[1] - 0.5);
        final int x1 = (int) Math.floor(b[2] - 0.5);
        final int z1 = (int) Math.floor(b[3] - 0.5);
        final Direction entrance = entrance(plan, element);
        final int[] size = Frame.footprint(x1 - x0 + 1, z1 - z0 + 1, entrance);
        final int width = size[0];
        final int depth = size[1];
        final Frame frame = Frame.onto(x0, z0, width, depth, entrance);
        return new Site(root, frame, width, depth, element.y(), seed(structure + "/" + element.id()), ground, element.shape()::containsBlock,
          structure + "/" + element.id(), plan, element);
    }

    /**
     * The whole plan, in plan coordinates, for a pass that works across the city (paving, street lamps…).
     */
    public static Site whole(final CitePlan plan, final CiteTerrain terrain, final Canvas root, final String structure)
    {
        return new Site(root, Frame.IDENTITY, 0, 0, plan.riverY + 16, seed(structure), terrain::ground, (x, z) -> true, structure, plan, null);
    }

    /**
     * A flat plot at the plan's origin (ground at Y {@code y}) for a stand-alone example.
     */
    public static Site flat(final Canvas root, final int width, final int depth, final int y, final long seed, final String key)
    {
        return new Site(root, Frame.IDENTITY, width, depth, y, seed, (x, z) -> y, (x, z) -> x >= 0 && x < width && z >= 0 && z < depth, key, null, null);
    }

    /**
     * A smaller plot inside this one: the box lx…lx+w-1, lz…lz+d-1 of this frame (w along this frame's x), holding a
     * building whose front faces {@code facing} in this frame. The child's own width runs along its front.
     */
    public Site lot(final int lx, final int lz, final int w, final int d, final Direction facing, final long childSeed, final String name)
    {
        final int[] size = Frame.footprint(w, d, facing);
        final Frame child = frame.then(Frame.onto(lx, lz, size[0], size[1], facing));
        // The lot is a plain box: its own area, not the parent's whole shape
        final int px0 = Math.min(frame.x(lx, lz), frame.x(lx + w - 1, lz + d - 1));
        final int px1 = Math.max(frame.x(lx, lz), frame.x(lx + w - 1, lz + d - 1));
        final int pz0 = Math.min(frame.z(lx, lz), frame.z(lx + w - 1, lz + d - 1));
        final int pz1 = Math.max(frame.z(lx, lz), frame.z(lx + w - 1, lz + d - 1));
        return new Site(root, child, size[0], size[1], y, childSeed, ground, (x, z) -> x >= px0 && x <= px1 && z >= pz0 && z <= pz1, key + "/" + name, plan,
          element);
    }

    public Canvas canvas()
    {
        return canvas;
    }

    /**
     * The plan canvas itself, in plan coordinates.
     */
    public Canvas planCanvas()
    {
        return root;
    }

    public Frame frame()
    {
        return frame;
    }

    public int width()
    {
        return width;
    }

    public int depth()
    {
        return depth;
    }

    /**
     * The plot's reference ground (the element's "y", the top block of a levelled plot).
     */
    public int y()
    {
        return y;
    }

    public long seed()
    {
        return seed;
    }

    /**
     * A fresh generator on the site's seed: the same every time.
     */
    public Random random()
    {
        return new Random(seed);
    }

    /**
     * The plan direction the front faces.
     */
    public Direction entrance()
    {
        return frame.toParent(Direction.SOUTH);
    }

    /**
     * Top solid block of the ground at a local column, as the terrain layer leaves it.
     */
    public int ground(final int lx, final int lz)
    {
        return ground.applyAsInt(frame.x(lx, lz), frame.z(lx, lz));
    }

    /**
     * Whether a local column is on the plot (a round or odd-shaped plot fills only part of its box).
     */
    public boolean inside(final int lx, final int lz)
    {
        return area.contains(frame.x(lx, lz), frame.z(lx, lz));
    }

    public int planX(final int lx, final int lz)
    {
        return frame.x(lx, lz);
    }

    public int planZ(final int lx, final int lz)
    {
        return frame.z(lx, lz);
    }

    /**
     * Who this is, for markers: structure/element[/lot…].
     */
    public String key()
    {
        return key;
    }

    @Nullable
    public CitePlan plan()
    {
        return plan;
    }

    @Nullable
    public Element element()
    {
        return element;
    }

    /** Whether the logical plan declares this plot's entrance (plan-circulation.json › batiments › porte, or a lot's). */
    public boolean porteDeclaree()
    {
        return declaredEntrance() != null;
    }

    /** The local x of the front-row column nearest the declared entrance of the plot, or -1 when the plan declares none. */
    public int porteDeclareeX()
    {
        final CiteCirculation.Door door = declaredEntrance();
        if (door == null)
        {
            return -1;
        }
        int best = -1;
        double bestDistance = Double.MAX_VALUE;
        final int z = depth - 1;
        for (int x = 0; x < width; x++)
        {
            final double d = Math.hypot(planX(x, z) + 0.5 - door.x(), planZ(x, z) + 0.5 - door.z());
            if (d < bestDistance - 1e-9)
            {
                bestDistance = d;
                best = x;
            }
        }
        return best;
    }

    /**
     * The local cell {x, z} of the building's own door as the plan declares it ("porte_batiment", else the plot's
     * entrance), or null when it declares neither. The declared point lies on the door's outer face: the cell is the one
     * just behind it.
     */
    @Nullable
    public int[] porteBatiment()
    {
        final CiteCirculation c = circulation();
        final double[] p = c == null ? null : c.buildingDoor(element.id());
        if (p == null)
        {
            return null;
        }
        final Direction in = entrance().getOpposite();
        final double px = p[0] + 0.5 * in.getStepX();
        final double pz = p[1] + 0.5 * in.getStepZ();
        int[] best = null;
        double bestDistance = Double.MAX_VALUE;
        for (int x = 0; x < width; x++)
        {
            for (int z = 0; z < depth; z++)
            {
                final double d = Math.hypot(planX(x, z) + 0.5 - px, planZ(x, z) + 0.5 - pz);
                if (d < bestDistance - 1e-9)
                {
                    bestDistance = d;
                    best = new int[] {x, z};
                }
            }
        }
        return best;
    }

    /** Whether the plan declares the building's door an open threshold with no door block ("entree_ouverte"). */
    public boolean entreeOuverteDeclaree()
    {
        final CiteCirculation c = circulation();
        return c != null && c.openEntries.contains(element.id());
    }

    @Nullable
    private CiteCirculation circulation()
    {
        return plan == null || element == null ? null : plan.circulation;
    }

    @Nullable
    private CiteCirculation.Door declaredEntrance()
    {
        final CiteCirculation c = circulation();
        if (c == null)
        {
            return null;
        }
        final CiteCirculation.Door door = c.doors.get(element.id());
        if (door != null)
        {
            return door;
        }
        final int dot = element.id().indexOf('.');
        if (dot > 0)
        {
            for (final CiteCirculation.Lot lot : c.lotsOf(element.id().substring(0, dot)))
            {
                if (lot.id().equals(element.id().substring(dot + 1)))
                {
                    return lot.door();
                }
            }
        }
        return null;
    }

    /**
     * Distance from a local column to the nearest road's edge (MAX_VALUE without a plan).
     */
    public double roadDistance(final int lx, final int lz)
    {
        return plan == null ? Double.MAX_VALUE : roadDistance(plan, frame.x(lx, lz) + 0.5, frame.z(lx, lz) + 0.5);
    }

    /**
     * A vendor standing on this local block, looking toward {@code facing} (local).
     */
    public void vendor(final int lx, final int y, final int lz, final Direction facing, final String vendor)
    {
        canvas.marker(Marker.vendor(lx, y, lz, facing, vendor).withKey(key));
    }

    /**
     * One of several figurants of the same kind in this place (guards, passers-by): {@code tag} tells them apart, since a
     * vendor's marker key is only its id.
     */
    public void figurant(final int lx, final int y, final int lz, final Direction facing, final String vendor, final String tag)
    {
        canvas.marker(new Marker(Marker.Kind.PNJ, lx, y, lz, facing, vendor, vendor + "#" + tag).withKey(key));
    }

    /**
     * Same as {@link #figurant}, in plan coordinates (for the passes and structures drawn straight on the plan canvas).
     */
    public void planFigurant(final int x, final int y, final int z, final Direction facing, final String vendor, final String tag)
    {
        root.marker(new Marker(Marker.Kind.PNJ, x, y, z, facing, vendor, key + "/" + vendor + "#" + tag));
    }

    /**
     * A working block (e.g. interregne:guichet_imperial) the "pnj" layer puts here, turned toward {@code facing} (local).
     */
    public void counter(final int lx, final int y, final int lz, final Direction facing, final String block)
    {
        canvas.marker(Marker.counter(lx, y, lz, facing, block).withKey(key));
    }

    /**
     * An animal of the place (minecraft:cat, minecraft:chicken…) standing on this local block.
     */
    public void animal(final int lx, final int y, final int lz, final String entity, final String name)
    {
        canvas.marker(Marker.animal(lx, y, lz, entity, name).withKey(key));
    }

    public static double roadDistance(final CitePlan plan, final double x, final double z)
    {
        double best = Double.MAX_VALUE;
        for (final Line road : plan.roads)
        {
            best = Math.min(best, CitePlan.Geo.distToPolyline(road.points(), false, x, z) - road.width() / 2);
        }
        return best;
    }

    /**
     * Where an element's door faces: its "entree" (a direction or a point), else the side nearest a road.
     */
    public static Direction entrance(final CitePlan plan, final Element element)
    {
        final double[] b = element.shape().bounds();
        final double cx = (b[0] + b[2]) / 2;
        final double cz = (b[1] + b[3]) / 2;
        final JsonElement entree = element.entree();
        if (entree != null && entree.isJsonPrimitive())
        {
            return switch (entree.getAsString().toLowerCase(Locale.ROOT))
            {
                case "nord", "north" -> Direction.NORTH;
                case "est", "east" -> Direction.EAST;
                case "ouest", "west" -> Direction.WEST;
                case "sud", "south" -> Direction.SOUTH;
                default -> throw new IllegalArgumentException("Element " + element.id() + ": unknown entree " + entree);
            };
        }
        if (entree != null && entree.isJsonArray())
        {
            final JsonArray p = entree.getAsJsonArray();
            final double dx = p.get(0).getAsDouble() - cx;
            final double dz = p.get(1).getAsDouble() - cz;
            return Math.abs(dx) > Math.abs(dz) ? (dx > 0 ? Direction.EAST : Direction.WEST) : (dz > 0 ? Direction.SOUTH : Direction.NORTH);
        }
        Direction best = Direction.SOUTH;
        double bestDistance = Double.MAX_VALUE;
        for (final Direction side : new Direction[] {Direction.SOUTH, Direction.NORTH, Direction.EAST, Direction.WEST})
        {
            final double sx = side == Direction.EAST ? b[2] : side == Direction.WEST ? b[0] : cx;
            final double sz = side == Direction.SOUTH ? b[3] : side == Direction.NORTH ? b[1] : cz;
            final double d = roadDistance(plan, sx, sz);
            if (d < bestDistance - 0.5)
            {
                bestDistance = d;
                best = side;
            }
        }
        return best;
    }

    /**
     * A stable seed for a name.
     */
    public static long seed(final String name)
    {
        long h = 1125899906842597L;
        for (int i = 0; i < name.length(); i++)
        {
            h = 31 * h + name.charAt(i);
        }
        return h ^ (h >>> 29);
    }
}
