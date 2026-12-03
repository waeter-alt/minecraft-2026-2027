package fr.kodistan.interregne.client.music;

import fr.kodistan.interregne.InterregneMod;
import net.minecraft.network.chat.Component;
import net.minecraft.server.packs.PackLocationInfo;
import net.minecraft.server.packs.PackSelectionConfig;
import net.minecraft.server.packs.PackType;
import net.minecraft.server.packs.PathPackResources;
import net.minecraft.server.packs.repository.Pack;
import net.minecraft.server.packs.repository.PackSource;
import net.minecraft.server.packs.resources.ResourceManagerReloadListener;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.fml.loading.FMLPaths;
import net.neoforged.neoforge.client.event.RegisterClientReloadListenersEvent;
import net.neoforged.neoforge.event.AddPackFindersEvent;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Optional;

/**
 * The music files are not in the mod's jar (a track weighs several MB): they live in a resource pack folder,
 * {@code <dossier du jeu>/interregne/musiques/}, that the launcher fills and that this mod switches on by itself, on top,
 * so the player has nothing to select. No folder, no pack: the mod's own placeholder tracks play instead.
 */
@EventBusSubscriber(modid = InterregneMod.MODID, bus = EventBusSubscriber.Bus.MOD, value = Dist.CLIENT)
public final class MusicPack
{
    /**
     * Where the pack sits, under the game directory.
     */
    public static final String FOLDER = "interregne/musiques";

    private MusicPack()
    {
    }

    @SubscribeEvent
    public static void onAddPacks(final AddPackFindersEvent event)
    {
        folderPack(event, FOLDER, "interregne_musiques", "Interrègne : musiques");
    }

    /**
     * Switches on, at the top, the client resource pack sitting in {@code <dossier du jeu>/<folder>}, if it has a
     * {@code pack.mcmeta}. Nothing otherwise. Shared with the announcer's private pack.
     */
    public static void folderPack(final AddPackFindersEvent event, final String folder, final String id, final String label)
    {
        if (event.getPackType() != PackType.CLIENT_RESOURCES)
        {
            return;
        }
        final Path dir = FMLPaths.GAMEDIR.get().resolve(folder);
        if (!Files.isRegularFile(dir.resolve("pack.mcmeta")))
        {
            return;
        }
        final PackLocationInfo info = new PackLocationInfo(id, Component.literal(label), PackSource.BUILT_IN, Optional.empty());
        final Pack pack = Pack.readMetaAndCreate(info, new PathPackResources.PathResourcesSupplier(dir), PackType.CLIENT_RESOURCES,
          new PackSelectionConfig(true, Pack.Position.TOP, false));
        if (pack == null)
        {
            InterregneMod.LOGGER.warn("Pack « {} » ignoré : {}/pack.mcmeta est illisible", label, dir);
            return;
        }
        event.addRepositorySource(consumer -> consumer.accept(pack));
        InterregneMod.LOGGER.info("Pack « {} » actif : {}", label, dir);
    }

    @SubscribeEvent
    public static void onReloadListeners(final RegisterClientReloadListenersEvent event)
    {
        // The tracks of each pool come from the sound events: read them again after every reload
        event.registerReloadListener((ResourceManagerReloadListener) manager -> ClientMusic.forgetPools());
    }
}
