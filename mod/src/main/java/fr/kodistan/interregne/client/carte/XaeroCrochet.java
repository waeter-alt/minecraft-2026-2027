package fr.kodistan.interregne.client.carte;

import fr.kodistan.interregne.InterregneMod;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.ModList;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.ClientTickEvent;

/**
 * Hooks the Écurie marker into Xaero's World Map when that mod is there. NeoForge loads every {@code @EventBusSubscriber}
 * class while scanning, so this one must never name a {@code xaero.*} type, not even in a signature: without Xaero that
 * would be a NoClassDefFoundError at startup. {@link XaeroEcurie}, which does, is only reached from here, after
 * {@code isLoaded}. Xaero creates its render handler during its own client setup, whose order against ours is not known:
 * we try again every client tick until the registration goes through, then stop.
 */
@EventBusSubscriber(modid = InterregneMod.MODID, value = Dist.CLIENT)
public final class XaeroCrochet
{
    private static final String XAERO = "xaeroworldmap";

    /** Null until the mod list was asked; then true while there is still something to try. */
    private static Boolean enAttente;
    private static boolean averti;

    private XaeroCrochet()
    {
    }

    @SubscribeEvent
    public static void onTick(final ClientTickEvent.Post event)
    {
        if (enAttente == null)
        {
            enAttente = ModList.get() != null && ModList.get().isLoaded(XAERO);
        }
        if (!enAttente)
        {
            return;
        }
        try
        {
            if (XaeroEcurie.essayer())
            {
                enAttente = false;
                InterregneMod.LOGGER.info("L'Interregne: repère de l'écurie inscrit sur la carte de Xaero");
            }
        }
        catch (final LinkageError | RuntimeException e)
        {
            // An other Xaero version whose API moved: no marker, but the game goes on, and one line in the log
            enAttente = false;
            if (!averti)
            {
                averti = true;
                InterregneMod.LOGGER.warn("L'Interregne: repère de l'écurie impossible sur la carte de Xaero", e);
            }
        }
    }
}
