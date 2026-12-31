package fr.kodistan.interregne.dev;

import fr.kodistan.interregne.InterregneMod;
import net.minecraft.server.MinecraftServer;
import net.neoforged.bus.api.EventPriority;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.event.server.ServerStartedEvent;
import net.neoforged.neoforge.event.tick.ServerTickEvent;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.lang.management.GarbageCollectorMXBean;
import java.lang.management.ManagementFactory;
import java.util.Map;

/**
 * What the server is doing when a tick freezes: on a dedicated server, past 400 ms, the stack of its thread goes to the log
 * every quarter second; nothing is written otherwise. {@code -Dinterregne.gels=<ms>} changes the threshold, 0 turns it off,
 * and turns it on in a single-player world. « guetteur en retard » means the whole machine (or the garbage collector) stood
 * still, not our code.
 */
@EventBusSubscriber(modid = InterregneMod.MODID)
public final class GuetteurGels
{
    private static final Logger LOG = LoggerFactory.getLogger("interregne/gels");
    private static final int SEUIL_SERVEUR = 400;
    private static final int PAS = 50;
    private static final int ENTRE_RELEVES = 250;
    /** A freeze of a minute must not fill the log. */
    private static final int RELEVES_PAR_GEL = 8;

    /** Milliseconds; 0 when off. */
    private static volatile int seuil;

    /** When the running tick began (nanoseconds); 0 between two ticks. */
    private static volatile long debut;

    private GuetteurGels()
    {
    }

    @SubscribeEvent
    public static void onStarted(final ServerStartedEvent event)
    {
        seuil = Integer.getInteger("interregne.gels", event.getServer().isDedicatedServer() ? SEUIL_SERVEUR : 0);
        if (seuil <= 0)
        {
            return;
        }
        final Thread fil = new Thread(() -> guetter(event.getServer()), "Interregne guetteur de gels");
        fil.setDaemon(true);
        fil.setPriority(Thread.MAX_PRIORITY);
        fil.start();
        LOG.info("Guetteur de gels en marche : ticks de plus de {} ms", seuil);
    }

    @SubscribeEvent(priority = EventPriority.HIGHEST)
    public static void onPre(final ServerTickEvent.Pre event)
    {
        debut = seuil > 0 ? System.nanoTime() : 0;
    }

    @SubscribeEvent(priority = EventPriority.LOWEST)
    public static void onPost(final ServerTickEvent.Post event)
    {
        if (debut != 0)
        {
            final long ms = (System.nanoTime() - debut) / 1_000_000;
            if (ms >= seuil)
            {
                LOG.warn("GEL fini : tick {} de {} ms", event.getServer().getTickCount(), ms);
            }
        }
        debut = 0;
    }

    private static void guetter(final MinecraftServer server)
    {
        long avant = System.nanoTime();
        long dernier = 0;
        long gel = 0;
        int releves = 0;
        while (server.isRunning())
        {
            try
            {
                Thread.sleep(PAS);
            }
            catch (final InterruptedException e)
            {
                return;
            }
            final long now = System.nanoTime();
            final long retard = (now - avant) / 1_000_000 - PAS;
            avant = now;
            if (retard >= seuil)
            {
                LOG.warn("guetteur en retard de {} ms (machine ou ramasse-miettes), {}", retard, ramasse());
            }
            final long tick = debut;
            if (tick == 0 || (now - tick) / 1_000_000 < seuil || (now - dernier) / 1_000_000 < ENTRE_RELEVES)
            {
                continue;
            }
            if (tick != gel)
            {
                gel = tick;
                releves = 0;
            }
            if (releves++ >= RELEVES_PAR_GEL)
            {
                continue;
            }
            dernier = now;
            final StringBuilder texte = new StringBuilder("GEL en cours : ").append((now - tick) / 1_000_000).append(" ms, ").append(ramasse());
            for (final StackTraceElement each : server.getRunningThread().getStackTrace())
            {
                texte.append("\n    ").append(each.getClassName()).append('.').append(each.getMethodName()).append(':').append(each.getLineNumber());
            }
            int ouvriers = 0;
            for (final Map.Entry<Thread, StackTraceElement[]> each : Thread.getAllStackTraces().entrySet())
            {
                if (each.getKey().getState() == Thread.State.RUNNABLE && each.getKey().getName().startsWith("Worker-") && ouvriers++ < 3 && each.getValue().length > 0)
                {
                    texte.append("\n  ouvrier ").append(each.getKey().getName()).append(" : ").append(each.getValue()[0]);
                }
            }
            LOG.warn(texte.append("\n  ouvriers occupés : ").append(ouvriers).toString());
        }
    }

    private static String ramasse()
    {
        long ms = 0;
        for (final GarbageCollectorMXBean each : ManagementFactory.getGarbageCollectorMXBeans())
        {
            ms += Math.max(0, each.getCollectionTime());
        }
        final Runtime runtime = Runtime.getRuntime();
        return "ramasse-miettes " + ms + " ms depuis le début, mémoire " + (runtime.totalMemory() - runtime.freeMemory() >> 20) + "/" + (runtime.maxMemory() >> 20) + " Mo";
    }
}
