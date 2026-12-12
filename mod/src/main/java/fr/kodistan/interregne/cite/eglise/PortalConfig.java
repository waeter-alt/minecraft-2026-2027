package fr.kodistan.interregne.cite.eglise;

import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import fr.kodistan.interregne.InterregneMod;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.packs.resources.ResourceManager;
import net.minecraft.server.packs.resources.SimplePreparableReloadListener;
import net.minecraft.util.profiling.ProfilerFiller;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.event.AddReloadListenerEvent;
import org.jetbrains.annotations.Nullable;

import java.io.IOException;
import java.io.Reader;
import java.time.Instant;
import java.util.HashMap;
import java.util.Map;
import java.util.function.Consumer;

/**
 * Where each portal of the hall leads, read from data/interregne/cite_portails.json at start and on /reload:
 *
 * <pre>
 * { "portails": { "donjon_1": { "nom": "Donjon 1",
 *                               "destination": { "dimension": "minecraft:overworld", "x": 120.5, "y": 70, "z": -40.5, "orientation": 90 } },
 *                 "arene":    { "nom": "Arène du jour",
 *                               "jours": { "1": { "nom": "Le Croissant", "destination": { … } }, … "7": { … } } } } }
 * </pre>
 *
 * The arena portal has no destination of its own: it leads to the arena of the day ({@link ArenaDuJour}, days 1 to 7),
 * and its name says which one.
 *
 * A portal whose destination is empty (no dimension, or a missing coordinate) is inactive: stepping into it puts the
 * player in its queue instead. Whatever is wrong with an entry is reported in the log and makes that portal inactive,
 * never the whole file.
 */
@EventBusSubscriber(modid = InterregneMod.MODID)
public final class PortalConfig extends SimplePreparableReloadListener<Map<String, PortalConfig.Entry>>
{
    public static final ResourceLocation FILE = ResourceLocation.fromNamespaceAndPath(InterregneMod.MODID, "cite_portails.json");

    /**
     * @param yaw the way the player faces on arrival, degrees (0 = south, 90 = west, 180 = north, -90 = east).
     */
    public record Destination(ResourceLocation dimension, double x, double y, double z, float yaw)
    {
    }

    /**
     * @param name        the display name, or null for the default one;
     * @param destination where it leads, or null while the portal is inactive;
     * @param days        for the arena only: the arena of each day (1…7), its name and destination.
     */
    public record Entry(@Nullable String name, @Nullable Destination destination, Map<Integer, Entry> days)
    {
        public Entry
        {
            days = Map.copyOf(days);
        }

        public Entry(@Nullable final String name, @Nullable final Destination destination)
        {
            this(name, destination, Map.of());
        }
    }

    private static volatile Map<String, Entry> entries = Map.of();

    @SubscribeEvent
    public static void onAddReloadListeners(final AddReloadListenerEvent event)
    {
        event.addListener(new PortalConfig());
    }

    @Override
    protected Map<String, Entry> prepare(final ResourceManager manager, final ProfilerFiller profiler)
    {
        try (Reader reader = manager.getResource(FILE).orElseThrow(() -> new IOException("fichier absent")).openAsReader())
        {
            return parse(JsonParser.parseReader(reader), w -> InterregneMod.LOGGER.warn("Cité : portails : {}", w));
        }
        catch (final IOException | RuntimeException e)
        {
            InterregneMod.LOGGER.warn("Cité : cite_portails.json illisible, tous les portails restent inactifs : {}", e.getMessage());
            return Map.of();
        }
    }

    @Override
    protected void apply(final Map<String, Entry> loaded, final ResourceManager manager, final ProfilerFiller profiler)
    {
        entries = Map.copyOf(loaded);
        InterregneMod.LOGGER.info("Cité : {} portails configurés, {} actifs", loaded.size(), loaded.values().stream()
          .filter(e -> e.destination() != null || e.days().values().stream().anyMatch(d -> d.destination() != null)).count());
    }

    /**
     * Reads the file's content; {@code warn} gets one line for each portal or value it has to ignore.
     */
    public static Map<String, Entry> parse(final JsonElement root, final Consumer<String> warn)
    {
        final Map<String, Entry> out = new HashMap<>();
        if (!root.isJsonObject() || !root.getAsJsonObject().has("portails") || !root.getAsJsonObject().get("portails").isJsonObject())
        {
            warn.accept("il manque l'objet \"portails\"");
            return out;
        }
        for (final Map.Entry<String, JsonElement> e : root.getAsJsonObject().getAsJsonObject("portails").entrySet())
        {
            final String id = e.getKey();
            if (PortalDefs.byId(id) == null)
            {
                warn.accept(id + " n'est pas un portail de la salle (arene, donjon_1…donjon_3), ignoré");
                continue;
            }
            if (!e.getValue().isJsonObject())
            {
                warn.accept(id + " : un objet est attendu");
                continue;
            }
            final JsonObject o = e.getValue().getAsJsonObject();
            if (PortalDefs.ARENA.equals(id))
            {
                if (destination(id, o.get("destination"), warn) != null)
                {
                    warn.accept(id + " : la destination se donne jour par jour, dans \"jours\" ; celle-ci est ignorée");
                }
                out.put(id, new Entry(name(o), null, days(id, o.get("jours"), warn)));
            }
            else
            {
                if (o.has("jours"))
                {
                    warn.accept(id + " : seul le portail de l'arène change de destination selon le jour, \"jours\" est ignoré");
                }
                out.put(id, new Entry(name(o), destination(id, o.get("destination"), warn)));
            }
        }
        return out;
    }

    @Nullable
    private static String name(final JsonObject o)
    {
        return o.has("nom") && o.get("nom").isJsonPrimitive() && !o.get("nom").getAsString().isBlank() ? o.get("nom").getAsString().trim() : null;
    }

    private static Map<Integer, Entry> days(final String id, @Nullable final JsonElement element, final Consumer<String> warn)
    {
        final Map<Integer, Entry> out = new HashMap<>();
        if (element == null || !element.isJsonObject())
        {
            warn.accept(id + " : il manque l'objet \"jours\" (1 à 7), le portail reste inactif");
            return out;
        }
        for (final Map.Entry<String, JsonElement> e : element.getAsJsonObject().entrySet())
        {
            final int day;
            try
            {
                day = Integer.parseInt(e.getKey().trim());
            }
            catch (final NumberFormatException ex)
            {
                warn.accept(id + " : le jour \"" + e.getKey() + "\" n'est pas un nombre de 1 à 7, ignoré");
                continue;
            }
            if (day < 1 || day > PortalDefs.ARENA_DAYS)
            {
                warn.accept(id + " : le jour " + day + " n'existe pas (1 à 7), ignoré");
                continue;
            }
            if (!e.getValue().isJsonObject())
            {
                warn.accept(id + " : jour " + day + " : un objet est attendu");
                continue;
            }
            final JsonObject o = e.getValue().getAsJsonObject();
            out.put(day, new Entry(name(o), destination(id + " (jour " + day + ")", o.get("destination"), warn)));
        }
        return out;
    }

    @Nullable
    private static Destination destination(final String id, @Nullable final JsonElement element, final Consumer<String> warn)
    {
        if (element == null || element.isJsonNull() || !element.isJsonObject())
        {
            return null;
        }
        final JsonObject d = element.getAsJsonObject();
        final String dimension = d.has("dimension") && d.get("dimension").isJsonPrimitive() ? d.get("dimension").getAsString().trim() : "";
        final Double x = number(d, "x");
        final Double y = number(d, "y");
        final Double z = number(d, "z");
        if (dimension.isEmpty() && x == null && y == null && z == null)
        {
            // Left blank on purpose: not configured yet
            return null;
        }
        final ResourceLocation dim = dimension.isEmpty() ? null : ResourceLocation.tryParse(dimension);
        if (dim == null || x == null || y == null || z == null)
        {
            warn.accept(id + " : destination incomplète (dimension, x, y et z sont tous nécessaires), portail inactif");
            return null;
        }
        final Double yaw = number(d, "orientation");
        return new Destination(dim, x, y, z, yaw == null ? 0f : yaw.floatValue());
    }

    @Nullable
    private static Double number(final JsonObject o, final String key)
    {
        if (!o.has(key) || !o.get(key).isJsonPrimitive() || !o.get(key).getAsJsonPrimitive().isNumber())
        {
            return null;
        }
        final double v = o.get(key).getAsDouble();
        return Double.isFinite(v) ? v : null;
    }

    /**
     * Where the portal leads at this instant: for the arena, the destination of the day; null while inactive.
     */
    @Nullable
    public static Destination destination(final PortalDefs.Def def, final Instant instant)
    {
        final Entry entry = entries.get(def.id());
        if (entry == null)
        {
            return null;
        }
        if (def.dungeon())
        {
            return entry.destination();
        }
        final Entry day = entry.days().get(ArenaDuJour.jour(instant));
        return day == null ? null : day.destination();
    }

    /**
     * The portal's name at this instant: for the arena, "Arène du jour : <the day's arena>".
     */
    public static String name(final PortalDefs.Def def, final Instant instant)
    {
        final Entry entry = entries.get(def.id());
        final String base = entry != null && entry.name() != null ? entry.name() : def.name();
        if (def.dungeon() || entry == null)
        {
            return base;
        }
        final Entry day = entry.days().get(ArenaDuJour.jour(instant));
        return day == null || day.name() == null ? base : base + " : " + day.name();
    }

    public static String name(final PortalDefs.Def def)
    {
        return name(def, ArenaDuJour.now());
    }

    /**
     * Replaces the loaded config until the next reload (tests).
     */
    public static void put(final Map<String, Entry> config)
    {
        entries = Map.copyOf(config);
    }
}
