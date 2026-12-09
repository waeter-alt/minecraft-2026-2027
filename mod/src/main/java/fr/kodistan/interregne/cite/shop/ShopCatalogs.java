package fr.kodistan.interregne.cite.shop;

import com.google.gson.Gson;
import com.google.gson.JsonElement;
import fr.kodistan.interregne.InterregneMod;
import net.minecraft.core.HolderLookup;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.packs.resources.ResourceManager;
import net.minecraft.server.packs.resources.SimpleJsonResourceReloadListener;
import net.minecraft.util.profiling.ProfilerFiller;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.event.AddReloadListenerEvent;
import org.jetbrains.annotations.Nullable;

import java.util.HashMap;
import java.util.Map;

/**
 * Every vendor's catalogue, read from the data packs at start and again on /reload. A file named after no known vendor
 * still loads (a structure may place a new vendor before the list in {@link Vendors} is updated), with a warning.
 */
@EventBusSubscriber(modid = InterregneMod.MODID)
public final class ShopCatalogs extends SimpleJsonResourceReloadListener
{
    public static final String FOLDER = "cite_shops";

    private static volatile Map<String, ShopCatalog> catalogs = Map.of();

    private final HolderLookup.Provider registries;

    private ShopCatalogs(final HolderLookup.Provider registries)
    {
        super(new Gson(), FOLDER);
        this.registries = registries;
    }

    @SubscribeEvent
    public static void onAddReloadListeners(final AddReloadListenerEvent event)
    {
        event.addListener(new ShopCatalogs(event.getRegistryAccess()));
    }

    @Override
    protected void apply(final Map<ResourceLocation, JsonElement> files, final ResourceManager manager, final ProfilerFiller profiler)
    {
        final Map<String, ShopCatalog> loaded = new HashMap<>();
        files.forEach((id, json) -> {
            final String vendor = id.getPath();
            if (!Vendors.known(vendor))
            {
                InterregneMod.LOGGER.warn("Cité : catalogue {} pour un vendeur absent de Vendors.IDS", id);
            }
            try
            {
                loaded.put(vendor, ShopCatalog.parse(vendor, json.getAsJsonObject(), registries, w -> InterregneMod.LOGGER.warn("Cité : catalogue {}", w)));
            }
            catch (final RuntimeException e)
            {
                InterregneMod.LOGGER.warn("Cité : catalogue {} illisible, ignoré : {}", id, e.getMessage());
            }
        });
        catalogs = Map.copyOf(loaded);
        InterregneMod.LOGGER.info("Cité : {} catalogues de vendeurs chargés", loaded.size());
    }

    @Nullable
    public static ShopCatalog get(final String vendor)
    {
        return catalogs.get(vendor);
    }

    /**
     * Puts a catalogue in place of the loaded one, until the next reload (tests).
     */
    public static void put(final ShopCatalog catalog)
    {
        final Map<String, ShopCatalog> copy = new HashMap<>(catalogs);
        copy.put(catalog.vendor(), catalog);
        catalogs = Map.copyOf(copy);
    }
}
