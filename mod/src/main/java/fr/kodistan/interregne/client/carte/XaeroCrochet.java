package fr.kodistan.interregne.client.carte;

import fr.kodistan.interregne.InterregneMod;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.ModList;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.fml.event.lifecycle.FMLClientSetupEvent;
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

    @EventBusSubscriber(modid = InterregneMod.MODID, value = Dist.CLIENT, bus = EventBusSubscriber.Bus.MOD)
    public static final class Init
    {
        private Init()
        {
        }

        @SubscribeEvent
        public static void onSetup(final FMLClientSetupEvent event)
        {
            if (ModList.get().isLoaded(XAERO))
            {
                event.enqueueWork(XaeroCrochet::chargerServiceClient);
            }
        }
    }

    /**
     * XaeroLib 1.7.3 looks this service up through the context class loader of whichever thread asks first, usually World
     * Map's own thread. That thread is born on a "Worker-Main" one and inherits its loader, which on some launches is the
     * JVM's: it does not see the mods, the lookup fails, and the game crashes on entering a world. Loaded here once, before
     * any world and with the right loader, the class stays initialized for every thread.
     */
    private static void chargerServiceClient()
    {
        final Thread fil = Thread.currentThread();
        final ClassLoader avant = fil.getContextClassLoader();
        final ClassLoader mods = XaeroCrochet.class.getClassLoader();
        fil.setContextClassLoader(mods);
        try
        {
            Class.forName("xaero.lib.platform.ClientOnlyServices", true, mods);
        }
        catch (final ClassNotFoundException | LinkageError e)
        {
            InterregneMod.LOGGER.warn("L'Interregne: service client de XaeroLib non préchargé", e);
        }
        finally
        {
            fil.setContextClassLoader(avant);
        }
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
