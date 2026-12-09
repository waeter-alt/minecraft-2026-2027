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
import java.util.HashMap;
import java.util.Map;
import java.util.function.Consumer;

/**
 * Where each portal of the hall leads, read from data/interregne/cite_portails.json at start and on /reload:
 *
 * <pre>
 * { "portails": { "arene_1": { "nom": "Arène du Croissant",
 *                              "destination": { "dimension": "minecraft:overworld", "x": 120.5, "y": 70, "z": -40.5, "orientation": 90 } } } }
 * </pre>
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
     * @param destination where it leads, or null while the portal is inactive.
     */
    public record Entry(@Nullable String name, @Nullable Destination destination)
    {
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
        InterregneMod.LOGGER.info("Cité : {} portails configurés, {} actifs", loaded.size(), loaded.values().stream().filter(e -> e.destination() != null).count());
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
                warn.accept(id + " n'est pas un portail de la salle (arene_1…arene_7, donjon_1…donjon_3), ignoré");
                continue;
            }
            if (!e.getValue().isJsonObject())
            {
                warn.accept(id + " : un objet est attendu");
                continue;
            }
            final JsonObject o = e.getValue().getAsJsonObject();
            final String name = o.has("nom") && o.get("nom").isJsonPrimitive() && !o.get("nom").getAsString().isBlank() ? o.get("nom").getAsString().trim() : null;
            out.put(id, new Entry(name, destination(id, o.get("destination"), warn)));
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

    @Nullable
    public static Destination destination(final String id)
    {
        final Entry entry = entries.get(id);
        return entry == null ? null : entry.destination();
    }

    public static String name(final PortalDefs.Def def)
    {
        final Entry entry = entries.get(def.id());
        return entry != null && entry.name() != null ? entry.name() : def.name();
    }

    /**
     * Replaces the loaded config until the next reload (tests).
     */
    public static void put(final Map<String, Entry> config)
    {
        entries = Map.copyOf(config);
    }
}
