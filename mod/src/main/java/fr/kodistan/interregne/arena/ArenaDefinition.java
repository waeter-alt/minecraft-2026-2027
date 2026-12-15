package fr.kodistan.interregne.arena;

import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import net.minecraft.core.BlockPos;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.level.levelgen.structure.BoundingBox;
import org.jetbrains.annotations.Nullable;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Set;

/**
 * One arena, read from data/&lt;namespace&gt;/arene/&lt;id&gt;.json (format: mod/docs/mode-pvp.md, 7.1). Every position of an
 * arena lives here, in the coordinates of its own dimension: the code has none.
 */
public record ArenaDefinition(
  String id,
  boolean active,
  String name,
  ResourceLocation dimension,
  int version,
  Kind kind,
  BoundingBox box,
  List<Layer> layers,
  List<Placement> spawns,
  List<Placement> counters,
  List<Pedestal> pedestals,
  List<BlockPos> dropZones,
  @Nullable BlockPos deathView,
  List<JsonElement> objectives,
  int deathBelow,
  @Nullable String welcome,
  @Nullable Integer ground)
{
    public static final Set<String> SIDES = Set.of("est", "ouest", "nord", "sud");
    public static final Set<String> PEDESTAL_TYPES = Set.of("cristal_petit", "cristal_gros", "bonus_petit", "bonus_gros");

    /** fermee: the rare items come in a chest rising from the ground; ouverte: they fall from the sky (lot 3). */
    public enum Kind
    {
        FERMEE,
        OUVERTE
    }

    /** A structure placed with its north-west-bottom corner at origin. */
    public record Layer(ResourceLocation structure, BlockPos origin)
    {
    }

    /** A spawn point or a counter. Angle is the Minecraft yaw: 0 looks south, 90 west, 180 north, -90 east. */
    public record Placement(String side, BlockPos pos, float angle)
    {
    }

    public record Pedestal(BlockPos pos, String type)
    {
    }

    /**
     * Whether the rotation may open this arena: active and with its four spawns, one per side.
     */
    public boolean openable()
    {
        if (!active || spawns.size() != 4)
        {
            return false;
        }
        final Set<String> sides = new HashSet<>();
        for (final Placement spawn : spawns)
        {
            sides.add(spawn.side());
        }
        return sides.size() == 4;
    }

    /**
     * Where a dead player waits: the file's point, or 5 blocks above the top of the box, at its centre. Never in the box:
     * the dead keep a hitbox, a shot or a hook going through there would stop on someone nobody sees.
     */
    public BlockPos deathViewOrDefault()
    {
        return deathView != null ? deathView : new BlockPos(box.getCenter().getX(), box.maxY() + 5, box.getCenter().getZ());
    }

    /**
     * Reads one arena file.
     *
     * @throws IllegalArgumentException naming the faulty field, in French: the message goes to the server log.
     */
    public static ArenaDefinition parse(final String id, final JsonObject json)
    {
        if (!json.has("active"))
        {
            throw new IllegalArgumentException("champ « active » manquant (obligatoire, true ou false)");
        }
        final boolean active = bool(json, "active");
        final String name = string(json, "nom");
        final ResourceLocation dimension = location(json, "dimension");
        final int version = json.has("version") ? integer(json, "version") : 1;
        final String kindName = string(json, "type");
        final Kind kind = switch (kindName)
        {
            case "fermee" -> Kind.FERMEE;
            case "ouverte" -> Kind.OUVERTE;
            default -> throw new IllegalArgumentException("« type » doit valoir fermee ou ouverte, pas " + kindName);
        };

        final JsonObject boxJson = object(json, "boite");
        final BlockPos from = pos(boxJson, "de");
        final BlockPos to = pos(boxJson, "a");
        final BoundingBox box = BoundingBox.fromCorners(from, to);

        final List<Layer> layers = new ArrayList<>();
        for (final JsonElement element : array(json, "couches"))
        {
            final JsonObject layer = asObject(element, "couches");
            layers.add(new Layer(location(layer, "structure"), pos(layer, "origine")));
        }
        if (layers.isEmpty())
        {
            throw new IllegalArgumentException("« couches » est vide : il faut au moins une structure à poser");
        }

        final List<Placement> spawns = placements(json, "apparitions", true);
        final List<Placement> counters = json.has("guichets") ? placements(json, "guichets", false) : List.of();

        final List<Pedestal> pedestals = new ArrayList<>();
        if (json.has("socles"))
        {
            for (final JsonElement element : array(json, "socles"))
            {
                final JsonObject pedestal = asObject(element, "socles");
                final String type = string(pedestal, "type");
                if (!PEDESTAL_TYPES.contains(type))
                {
                    throw new IllegalArgumentException("type de socle inconnu : " + type + " (attendu : " + String.join(", ", PEDESTAL_TYPES) + ")");
                }
                pedestals.add(new Pedestal(pos(pedestal, "pos"), type));
            }
        }

        final List<BlockPos> dropZones = new ArrayList<>();
        if (json.has("zonesLargage"))
        {
            for (final JsonElement element : array(json, "zonesLargage"))
            {
                dropZones.add(pos(element, "zonesLargage"));
            }
        }

        final BlockPos deathView = json.has("vueMort") ? pos(json, "vueMort") : null;
        final List<JsonElement> objectives = new ArrayList<>();
        if (json.has("objectifs"))
        {
            array(json, "objectifs").forEach(objectives::add);
        }
        final int deathBelow = json.has("mortSous") ? integer(json, "mortSous") : box.minY();
        final String welcome = json.has("bienvenue") ? string(json, "bienvenue") : null;
        final Integer ground = json.has("sol") ? integer(json, "sol") : null;
        if (ground != null && !box.isInside(new BlockPos(box.minX(), ground, box.minZ())))
        {
            throw new IllegalArgumentException("sol : " + ground + " hors de la boîte");
        }

        return new ArenaDefinition(id, active, name, dimension, version, kind, box, List.copyOf(layers), spawns, counters,
          List.copyOf(pedestals), List.copyOf(dropZones), deathView, List.copyOf(objectives), deathBelow, welcome, ground);
    }

    private static List<Placement> placements(final JsonObject json, final String field, final boolean required)
    {
        final List<Placement> list = new ArrayList<>();
        for (final JsonElement element : array(json, field))
        {
            final JsonObject placement = asObject(element, field);
            final String side = string(placement, "cote").toLowerCase(Locale.ROOT);
            if (!SIDES.contains(side))
            {
                throw new IllegalArgumentException("« cote » de « " + field + " » doit valoir est, ouest, nord ou sud, pas " + side);
            }
            final float angle = placement.has("angle") ? (float) number(placement, "angle") : 0;
            list.add(new Placement(side, pos(placement, "pos"), angle));
        }
        if (required && list.isEmpty())
        {
            throw new IllegalArgumentException("« " + field + " » est vide");
        }
        return List.copyOf(list);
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

    private static boolean bool(final JsonObject json, final String name)
    {
        final JsonElement element = field(json, name);
        if (!element.isJsonPrimitive() || !element.getAsJsonPrimitive().isBoolean())
        {
            throw new IllegalArgumentException("« " + name + " » doit valoir true ou false");
        }
        return element.getAsBoolean();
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

    private static int integer(final JsonObject json, final String name)
    {
        return (int) Math.round(number(json, name));
    }

    private static ResourceLocation location(final JsonObject json, final String name)
    {
        final ResourceLocation location = ResourceLocation.tryParse(string(json, name));
        if (location == null)
        {
            throw new IllegalArgumentException("« " + name + " » n'est pas un identifiant valide");
        }
        return location;
    }

    private static JsonObject object(final JsonObject json, final String name)
    {
        return asObject(field(json, name), name);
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

    private static BlockPos pos(final JsonElement element, final String name)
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
}
