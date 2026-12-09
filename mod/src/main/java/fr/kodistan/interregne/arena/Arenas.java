package fr.kodistan.interregne.arena;

import com.google.gson.Gson;
import com.google.gson.JsonElement;
import fr.kodistan.interregne.InterregneMod;
import fr.kodistan.interregne.arena.gimmick.Gimmicks;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.packs.resources.ResourceManager;
import net.minecraft.server.packs.resources.SimpleJsonResourceReloadListener;
import net.minecraft.util.profiling.ProfilerFiller;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.event.AddReloadListenerEvent;
import org.jetbrains.annotations.Nullable;

import java.util.Collection;
import java.util.Collections;
import java.util.Map;
import java.util.TreeMap;

/**
 * The arena files (data/&lt;namespace&gt;/arene/&lt;id&gt;.json), read with the data packs: a /reload picks up an edit. A
 * malformed file only disables its own arena.
 */
@EventBusSubscriber(modid = InterregneMod.MODID)
public final class Arenas extends SimpleJsonResourceReloadListener
{
    private static volatile Map<String, ArenaDefinition> loaded = Map.of();

    private Arenas()
    {
        super(new Gson(), "arene");
    }

    @SubscribeEvent
    public static void onAddReloadListeners(final AddReloadListenerEvent event)
    {
        event.addListener(new Arenas());
    }

    @Nullable
    public static ArenaDefinition get(final String id)
    {
        return loaded.get(id);
    }

    public static Collection<ArenaDefinition> all()
    {
        return Collections.unmodifiableCollection(loaded.values());
    }

    @Override
    protected void apply(final Map<ResourceLocation, JsonElement> files, final ResourceManager manager, final ProfilerFiller profiler)
    {
        final Map<String, ArenaDefinition> arenas = new TreeMap<>();
        final Map<String, ArenaLayout> layouts = new TreeMap<>();
        files.forEach((location, json) -> {
            final String id = location.getPath();
            try
            {
                if (!json.isJsonObject())
                {
                    throw new IllegalArgumentException("le fichier doit contenir un objet { … }");
                }
                final ArenaDefinition arena = ArenaDefinition.parse(id, json.getAsJsonObject());
                final ArenaLayout layout = ArenaLayout.parse(id, json.getAsJsonObject());
                if (layout.gimmick() != null)
                {
                    Gimmicks.validate(layout.gimmick());
                }
                arenas.put(id, arena);
                layouts.put(id, layout);
            }
            catch (final IllegalArgumentException e)
            {
                InterregneMod.LOGGER.error("Arène {} désactivée, fichier {} invalide : {}", id, location, e.getMessage());
            }
        });
        loaded = Collections.unmodifiableMap(arenas);
        ArenaLayouts.set(layouts);
        InterregneMod.LOGGER.info("Arènes chargées : {}", arenas.keySet());
    }
}
