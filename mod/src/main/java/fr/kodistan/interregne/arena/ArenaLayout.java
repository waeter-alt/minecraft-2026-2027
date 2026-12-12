package fr.kodistan.interregne.arena;

import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import net.minecraft.core.BlockPos;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.level.levelgen.structure.BoundingBox;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import org.jetbrains.annotations.Nullable;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Set;

/**
 * What the lots 5 to 8 add to an arena file (mod/docs/arenes-gameplay.md, 9): safe zones, launchpads, arena equipment,
 * the gimmick's own data, typed objectives and grappling anchors. Read from the same file as {@link ArenaDefinition},
 * which stays as it is (the GameTests build it by hand); a file without these fields gives {@link #EMPTY}.
 *
 * @param anchors informative: {@code /arene verifier} checks them, the build carries the blocks
 */
public record ArenaLayout(
  List<SafeZone> safeZones,
  List<Launchpad> launchpads,
  List<Equipment> equipment,
  @Nullable Gimmick gimmick,
  List<Objective> objectives,
  List<BlockPos> anchors)
{
    public static final ArenaLayout EMPTY = new ArenaLayout(List.of(), List.of(), List.of(), null, List.of(), List.of());

    public static final Set<String> OBJECTIVE_TYPES = Set.of("zone", "porteur", "porte");

    /** How one leaves a safe zone or takes a launchpad: thrown along an arc, or a plain drop down a free column. */
    public enum Exit
    {
        ARC,
        DROP
    }

    /**
     * A spawn balcony (4 per arena, one per side): no damage given or taken inside, one way out.
     *
     * @param box     the zone, block-aligned, both corners included
     * @param pad     the launchpad (or the trapdoor of a drop) at the threshold
     * @param landing where the way out lands
     * @param apex    height of the arc above the higher of the two ends (ignored for a drop)
     * @param exit    the point just outside the opening, where an intruder is sent back to
     */
    public record SafeZone(String side, BoundingBox box, Exit type, BlockPos pad, BlockPos landing, double apex, BlockPos exit)
    {
        public boolean contains(final Vec3 point)
        {
            return aabb().contains(point);
        }

        public boolean contains(final BlockPos pos)
        {
            return box.isInside(pos);
        }

        /** The zone as a volume of whole blocks, for entity checks. */
        public AABB aabb()
        {
            return AABB.of(box);
        }
    }

    /** A launchpad of the build: the block alone does nothing, this entry says where it throws. */
    public record Launchpad(BlockPos pos, Exit type, BlockPos landing, double apex)
    {
    }

    /**
     * An arena item given at each appearance (grapple, glider, weighted cape, trident).
     *
     * @param slot  {@code barre:<0-8>}, {@code sac:<0-26>} or {@code accessoire:<slot>}
     * @param stack the {@code pile} object, read like a kit's item ({@code id}, {@code nombre}, {@code composants})
     */
    public record Equipment(String slot, ResourceLocation item, JsonObject stack)
    {
        /** {@code barre}, {@code sac} or {@code accessoire}. */
        public String where()
        {
            return slot.substring(0, slot.indexOf(':'));
        }

        /** The hotbar or bag index, -1 for an accessory. */
        public int index()
        {
            return where().equals("accessoire") ? -1 : Integer.parseInt(slot.substring(slot.indexOf(':') + 1));
        }

        /** The Accessories slot name, empty for the hotbar or the bag. */
        public String accessory()
        {
            return where().equals("accessoire") ? slot.substring(slot.indexOf(':') + 1) : "";
        }
    }

    /**
     * The gimmick of the arena: its type ({@code glace}, {@code feu}…) and its free fields, read and checked by the
     * gimmick's class (positions with {@link #pos}, volumes with {@link #box}).
     */
    public record Gimmick(String type, JsonObject data)
    {
        public boolean has(final String field)
        {
            return data.has(field) && !data.get(field).isJsonNull();
        }

        public BlockPos pos(final String field)
        {
            return ArenaLayout.pos(field(data, field), "gimmick." + field);
        }

        public List<BlockPos> positions(final String field)
        {
            final List<BlockPos> list = new ArrayList<>();
            for (final JsonElement element : array(data, field))
            {
                list.add(ArenaLayout.pos(element, "gimmick." + field));
            }
            return List.copyOf(list);
        }

        /** A volume {@code {"de": [x, y, z], "a": [x, y, z]}}. */
        public BoundingBox box(final String field)
        {
            return ArenaLayout.box(field(data, field), "gimmick." + field);
        }

        public List<BoundingBox> boxes(final String field)
        {
            final List<BoundingBox> list = new ArrayList<>();
            for (final JsonElement element : array(data, field))
            {
                list.add(ArenaLayout.box(element, "gimmick." + field));
            }
            return List.copyOf(list);
        }

        public double number(final String field, final double fallback)
        {
            return has(field) ? ArenaLayout.number(data, field) : fallback;
        }

        public String text(final String field, final String fallback)
        {
            return has(field) ? ArenaLayout.string(data, field) : fallback;
        }

        /** A list of objects (traps, beds of lava…), each to be read by the gimmick. */
        public List<JsonObject> objects(final String field)
        {
            final List<JsonObject> list = new ArrayList<>();
            for (final JsonElement element : array(data, field))
            {
                list.add(asObject(element, "gimmick." + field));
            }
            return List.copyOf(list);
        }
    }

    /**
     * An objective: a hill to hold ({@code zone}), a relic to carry ({@code porteur}), a door to go through first
     * ({@code porte}). It moves between its positions.
     *
     * @param points  the Influence it pays, 0 for {@code influenceObjectiveDefault}
     * @param options the whole entry, for the fields of each type ({@link #radius}, {@link #height}…)
     */
    public record Objective(String id, String type, List<BlockPos> positions, int points, JsonObject options)
    {
        public double radius()
        {
            return options.has("rayon") ? number(options, "rayon") : 4;
        }

        public double height()
        {
            return options.has("hauteur") ? number(options, "hauteur") : 4;
        }

        @Nullable
        public BlockPos optionalPos(final String field)
        {
            return options.has(field) ? pos(field(options, field), id + "." + field) : null;
        }
    }

    /** The safe zone that holds this point, null when none. */
    @Nullable
    public SafeZone zoneAt(final Vec3 point)
    {
        for (final SafeZone zone : safeZones)
        {
            if (zone.contains(point))
            {
                return zone;
            }
        }
        return null;
    }

    @Nullable
    public SafeZone zoneOn(final String side)
    {
        for (final SafeZone zone : safeZones)
        {
            if (zone.side().equals(side))
            {
                return zone;
            }
        }
        return null;
    }

    @Nullable
    public Objective objective(final String id)
    {
        for (final Objective objective : objectives)
        {
            if (objective.id().equals(id))
            {
                return objective;
            }
        }
        return null;
    }

    public boolean isEmpty()
    {
        return safeZones.isEmpty() && launchpads.isEmpty() && equipment.isEmpty() && gimmick == null && objectives.isEmpty() && anchors.isEmpty();
    }

    /**
     * Reads the lots 5 to 8 fields of one arena file; all of them are optional.
     *
     * @throws IllegalArgumentException naming the faulty field, in French: the message goes to the server log and the
     *                                  arena is disabled, like a faulty {@link ArenaDefinition}.
     */
    public static ArenaLayout parse(final String id, final JsonObject json)
    {
        final List<SafeZone> zones = new ArrayList<>();
        if (has(json, "zonesSures"))
        {
            final Set<String> sides = new HashSet<>();
            for (final JsonElement element : array(json, "zonesSures"))
            {
                final JsonObject zone = asObject(element, "zonesSures");
                final String side = string(zone, "cote").toLowerCase(Locale.ROOT);
                if (!ArenaDefinition.SIDES.contains(side))
                {
                    throw new IllegalArgumentException("« cote » de « zonesSures » doit valoir est, ouest, nord ou sud, pas " + side);
                }
                if (!sides.add(side))
                {
                    throw new IllegalArgumentException("deux zones sûres du côté " + side);
                }
                final BoundingBox box = BoundingBox.fromCorners(pos(zone, "de"), pos(zone, "a"));
                final Exit type = exit(zone, "zonesSures");
                zones.add(new SafeZone(side, box, type, pos(zone, "tremplin"), pos(zone, "atterrissage"),
                  has(zone, "apogee") ? number(zone, "apogee") : 3, pos(zone, "sortie")));
            }
        }

        final List<Launchpad> pads = new ArrayList<>();
        if (has(json, "tremplins"))
        {
            for (final JsonElement element : array(json, "tremplins"))
            {
                final JsonObject pad = asObject(element, "tremplins");
                pads.add(new Launchpad(pos(pad, "pos"), exit(pad, "tremplins"), pos(pad, "atterrissage"),
                  has(pad, "apogee") ? number(pad, "apogee") : 3));
            }
        }

        final List<Equipment> equipment = new ArrayList<>();
        if (has(json, "equipement"))
        {
            for (final JsonElement element : array(json, "equipement"))
            {
                final JsonObject entry = asObject(element, "equipement");
                final String slot = string(entry, "case").toLowerCase(Locale.ROOT);
                checkSlot(slot);
                final JsonObject stack = asObject(field(entry, "pile"), "equipement.pile");
                final ResourceLocation item = ResourceLocation.tryParse(string(stack, "id"));
                if (item == null)
                {
                    throw new IllegalArgumentException("« equipement.pile.id » n'est pas un identifiant valide");
                }
                equipment.add(new Equipment(slot, item, stack));
            }
        }

        Gimmick gimmick = null;
        if (has(json, "gimmick"))
        {
            final JsonObject data = asObject(field(json, "gimmick"), "gimmick");
            gimmick = new Gimmick(string(data, "type").toLowerCase(Locale.ROOT), data);
        }

        final List<Objective> objectives = new ArrayList<>();
        if (has(json, "objectifs"))
        {
            final Set<String> ids = new HashSet<>();
            for (final JsonElement element : array(json, "objectifs"))
            {
                final JsonObject objective = asObject(element, "objectifs");
                final String objectiveId = string(objective, "id");
                if (!ids.add(objectiveId))
                {
                    throw new IllegalArgumentException("deux objectifs « " + objectiveId + " »");
                }
                final String type = string(objective, "type").toLowerCase(Locale.ROOT);
                if (!OBJECTIVE_TYPES.contains(type))
                {
                    throw new IllegalArgumentException("type d'objectif inconnu : " + type + " (attendu : zone, porteur, porte)");
                }
                final List<BlockPos> positions = new ArrayList<>();
                for (final JsonElement position : array(objective, "positions"))
                {
                    positions.add(pos(position, "objectifs." + objectiveId + ".positions"));
                }
                if (positions.isEmpty())
                {
                    throw new IllegalArgumentException("objectif « " + objectiveId + " » sans position");
                }
                final int points = has(objective, "points") ? (int) Math.round(number(objective, "points")) : 0;
                objectives.add(new Objective(objectiveId, type, List.copyOf(positions), points, objective));
            }
        }

        final List<BlockPos> anchors = new ArrayList<>();
        if (has(json, "ancrages"))
        {
            for (final JsonElement element : array(json, "ancrages"))
            {
                anchors.add(pos(element, "ancrages"));
            }
        }

        if (zones.isEmpty() && pads.isEmpty() && equipment.isEmpty() && gimmick == null && objectives.isEmpty() && anchors.isEmpty())
        {
            return EMPTY;
        }
        return new ArenaLayout(List.copyOf(zones), List.copyOf(pads), List.copyOf(equipment), gimmick, List.copyOf(objectives),
          List.copyOf(anchors));
    }

    private static Exit exit(final JsonObject json, final String field)
    {
        if (!has(json, "type"))
        {
            return Exit.ARC;
        }
        final String type = string(json, "type").toLowerCase(Locale.ROOT);
        return switch (type)
        {
            case "arc", "tremplin" -> Exit.ARC;
            case "chute" -> Exit.DROP;
            default -> throw new IllegalArgumentException("« type » de « " + field + " » doit valoir tremplin ou chute, pas " + type);
        };
    }

    private static void checkSlot(final String slot)
    {
        final int colon = slot.indexOf(':');
        if (colon <= 0 || colon == slot.length() - 1)
        {
            throw new IllegalArgumentException("« equipement.case » doit valoir barre:<0-8>, sac:<0-26> ou accessoire:<emplacement>, pas " + slot);
        }
        final String where = slot.substring(0, colon);
        final String rest = slot.substring(colon + 1);
        switch (where)
        {
            case "accessoire" ->
            {
            }
            case "barre", "sac" ->
            {
                final int max = where.equals("barre") ? 8 : 26;
                final int index;
                try
                {
                    index = Integer.parseInt(rest);
                }
                catch (final NumberFormatException e)
                {
                    throw new IllegalArgumentException("« equipement.case » : " + slot + " n'a pas de numéro de case");
                }
                if (index < 0 || index > max)
                {
                    throw new IllegalArgumentException("« equipement.case » : " + slot + " hors de 0 à " + max);
                }
            }
            default -> throw new IllegalArgumentException("« equipement.case » doit commencer par barre, sac ou accessoire, pas " + where);
        }
    }

    // JSON helpers, the same messages as ArenaDefinition's (its own are private)

    private static boolean has(final JsonObject json, final String name)
    {
        return json.has(name) && !json.get(name).isJsonNull();
    }

    private static JsonElement field(final JsonObject json, final String name)
    {
        final JsonElement element = json.get(name);
        if (element == null || element.isJsonNull())
        {
            throw new IllegalArgumentException("champ « " + name + " » manquant");
        }
        return element;
    }

    private static String string(final JsonObject json, final String name)
    {
        final JsonElement element = field(json, name);
        if (!element.isJsonPrimitive() || !element.getAsJsonPrimitive().isString())
        {
            throw new IllegalArgumentException("« " + name + " » doit être un texte");
        }
        return element.getAsString();
    }

    private static double number(final JsonObject json, final String name)
    {
        final JsonElement element = field(json, name);
        if (!element.isJsonPrimitive() || !element.getAsJsonPrimitive().isNumber())
        {
            throw new IllegalArgumentException("« " + name + " » doit être un nombre");
        }
        return element.getAsDouble();
    }

    private static JsonObject asObject(final JsonElement element, final String name)
    {
        if (!element.isJsonObject())
        {
            throw new IllegalArgumentException("« " + name + " » doit contenir des objets { … }");
        }
        return element.getAsJsonObject();
    }

    private static JsonArray array(final JsonObject json, final String name)
    {
        final JsonElement element = field(json, name);
        if (!element.isJsonArray())
        {
            throw new IllegalArgumentException("« " + name + " » doit être une liste [ … ]");
        }
        return element.getAsJsonArray();
    }

    private static BlockPos pos(final JsonObject json, final String name)
    {
        return pos(field(json, name), name);
    }

    static BlockPos pos(final JsonElement element, final String name)
    {
        if (!element.isJsonArray() || element.getAsJsonArray().size() != 3)
        {
            throw new IllegalArgumentException("« " + name + " » doit être une position [x, y, z]");
        }
        final JsonArray array = element.getAsJsonArray();
        final int[] xyz = new int[3];
        for (int i = 0; i < 3; i++)
        {
            final JsonElement value = array.get(i);
            if (!value.isJsonPrimitive() || !value.getAsJsonPrimitive().isNumber())
            {
                throw new IllegalArgumentException("« " + name + " » doit être une position [x, y, z] en nombres");
            }
            xyz[i] = (int) Math.floor(value.getAsDouble());
        }
        return new BlockPos(xyz[0], xyz[1], xyz[2]);
    }

    static BoundingBox box(final JsonElement element, final String name)
    {
        final JsonObject box = asObject(element, name);
        return BoundingBox.fromCorners(pos(field(box, "de"), name + ".de"), pos(field(box, "a"), name + ".a"));
    }
}
