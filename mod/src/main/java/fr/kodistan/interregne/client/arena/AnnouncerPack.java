package fr.kodistan.interregne.client.arena;

import fr.kodistan.interregne.InterregneMod;
import fr.kodistan.interregne.client.music.MusicPack;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.event.AddPackFindersEvent;

/**
 * The announcer's voice is a private resource pack, never committed: {@code ./gradlew annonceusePrivee} builds it from
 * {@code atelier/arenePVP/sorted/} into {@code <dossier du jeu>/interregne/annonceuse/}. Switched on by itself when the
 * folder is there; without it, the announcements are text only.
 */
@EventBusSubscriber(modid = InterregneMod.MODID, bus = EventBusSubscriber.Bus.MOD, value = Dist.CLIENT)
public final class AnnouncerPack
{
    public static final String FOLDER = "interregne/annonceuse";

    private AnnouncerPack()
    {
    }

    @SubscribeEvent
    public static void onAddPacks(final AddPackFindersEvent event)
    {
        MusicPack.folderPack(event, FOLDER, "interregne_annonceuse", "Interrègne : annonceuse");
    }
}
