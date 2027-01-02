package fr.kodistan.interregne.arena.build;

import com.google.gson.Gson;
import com.google.gson.JsonElement;
import fr.kodistan.interregne.InterregneMod;
import fr.kodistan.interregne.rpg.classes.ClasseRpg;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.packs.resources.ResourceManager;
import net.minecraft.server.packs.resources.SimpleJsonResourceReloadListener;
import net.minecraft.util.profiling.ProfilerFiller;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.event.AddReloadListenerEvent;
import org.jetbrains.annotations.Nullable;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Map;

/**
 * The build files (data/&lt;namespace&gt;/arene_build/&lt;id&gt;.json), read with the data packs: a /reload picks up an edit.
 * A malformed file only takes its own build out. Server side: a client on a dedicated server has none, it reads
 * {@code ArenaBuildsPayload}.
 */
@EventBusSubscriber(modid = InterregneMod.MODID)
public final class ArenaBuilds extends SimpleJsonResourceReloadListener
{
    public static final String DOSSIER = "arene_build";

    /** In the order of the screen: by class, then by rank. */
    private static volatile List<ArenaBuild> loaded = List.of();

    private ArenaBuilds()
    {
        super(new Gson(), DOSSIER);
    }

    @SubscribeEvent
    public static void onAddReloadListeners(final AddReloadListenerEvent event)
    {
        event.addListener(new ArenaBuilds());
    }

    @Override
    protected void apply(final Map<ResourceLocation, JsonElement> files, final ResourceManager manager, final ProfilerFiller profiler)
    {
        final List<ArenaBuild> builds = new ArrayList<>();
        files.forEach((location, json) -> {
            try
            {
                if (!json.isJsonObject())
                {
                    throw new IllegalArgumentException("le fichier doit contenir un objet { … }");
                }
                builds.add(ArenaBuild.parse(location.getPath(), json.getAsJsonObject()));
            }
            catch (final IllegalArgumentException e)
            {
                InterregneMod.LOGGER.error("Build d'arène {} désactivé, fichier invalide : {}", location, e.getMessage());
            }
        });
        loaded = trier(builds);
        InterregneMod.LOGGER.info("Builds d'arène en jeu : {}", loaded.stream().map(ArenaBuild::id).toList());
    }

    static List<ArenaBuild> trier(final List<ArenaBuild> builds)
    {
        return builds.stream().sorted(Comparator.comparing(ArenaBuild::classe).thenComparingInt(ArenaBuild::rang).thenComparing(ArenaBuild::id)).toList();
    }

    public static List<ArenaBuild> all()
    {
        return loaded;
    }

    /** Null when unknown (a forged packet, a build gone from the files). */
    @Nullable
    public static ArenaBuild get(final String id)
    {
        return loaded.stream().filter(build -> build.id().equals(id)).findFirst().orElse(null);
    }

    public static List<ArenaBuild> deClasse(final ClasseRpg classe)
    {
        return loaded.stream().filter(build -> build.classe() == classe).toList();
    }
}
