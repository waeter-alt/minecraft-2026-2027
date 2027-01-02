package fr.kodistan.interregne.dev;

import fr.kodistan.interregne.InterregneMod;
import fr.kodistan.interregne.deplacement.Deplacement;
import net.neoforged.bus.api.EventPriority;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.event.server.ServerStoppingEvent;
import net.neoforged.neoforge.event.tick.ServerTickEvent;
import org.jetbrains.annotations.Nullable;

import java.io.IOException;
import java.io.PrintWriter;
import java.lang.management.GarbageCollectorMXBean;
import java.lang.management.ManagementFactory;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.TreeMap;

/**
 * La durée de chaque tick du serveur et la part d'un déplacement de bâtiment, en millisecondes. Un scénario les lit ; avec la
 * variable d'environnement {@code INTERREGNE_TICKS=<fichier>}, un serveur dédié les écrit toutes, une ligne par tick.
 */
@EventBusSubscriber(modid = InterregneMod.MODID)
public final class ReleveTicks
{
    /** @param etape ce que le déplacement faisait, vide s'il ne faisait rien */
    public record Tick(double total, double deplacement, String etape)
    {
    }

    @Nullable
    private static final String FICHIER = System.getenv("INTERREGNE_TICKS");

    private static final double LONG_MS = 25;
    /** Entre deux ticks, le serveur attend le reste des 50 ms : au-delà, autre chose l'a retenu. */
    private static final double ATTENTE_MS = 75;
    private static final List<StackTraceElement[]> PILES = new ArrayList<>();

    @Nullable
    private static Thread guetteur;
    @Nullable
    private static PrintWriter sortie;
    @Nullable
    private static List<Tick> releve;
    private static long debut;
    private static long fin;
    private static long memoire;
    private static long calcul;

    private ReleveTicks()
    {
    }

    public static void commencer()
    {
        releve = new ArrayList<>();
    }

    public static List<Tick> finir()
    {
        final List<Tick> tous = releve == null ? List.of() : releve;
        releve = null;
        return tous;
    }

    /** « étape : pire part », pour chaque étape du déplacement. */
    public static String parEtape(final List<Tick> ticks)
    {
        final Map<String, Double> pires = new TreeMap<>();
        ticks.stream().filter(t -> !t.etape().isEmpty()).forEach(t -> pires.merge(t.etape(), t.deplacement(), Math::max));
        final List<String> out = new ArrayList<>();
        pires.forEach((etape, ms) -> out.add(String.format(Locale.ROOT, "%s %.1f", etape, ms)));
        return String.join(", ", out);
    }

    @SubscribeEvent(priority = EventPriority.HIGHEST)
    public static void onPre(final ServerTickEvent.Pre event)
    {
        debut = System.nanoTime();
        if (FICHIER != null)
        {
            final double attente = (debut - fin) / 1e6;
            if (fin != 0 && attente > ATTENTE_MS)
            {
                InterregneMod.LOGGER.info("[ticks] avant le {} : {} ms entre deux ticks, {} de mémoire, {} de calcul du fil principal, {}", event.getServer().getTickCount() + 1, Math.round(attente),
                  memoire() - memoire, (ManagementFactory.getThreadMXBean().getCurrentThreadCpuTime() - calcul) / 1_000_000, pourquoi());
            }
            if (guetteur == null)
            {
                guetteur = new Thread(() -> guetter(Thread.currentThread(), event.getServer().getRunningThread()), "Relevé des ticks");
                guetteur.setDaemon(true);
                guetteur.start();
            }
            synchronized (PILES)
            {
                PILES.clear();
            }
            memoire = memoire();
            calcul = ManagementFactory.getThreadMXBean().getCurrentThreadCpuTime();
        }
    }

    /** Temps passé depuis le démarrage à nettoyer la mémoire, tout le programme étant arrêté ou presque. */
    private static long memoire()
    {
        return ManagementFactory.getGarbageCollectorMXBeans().stream().mapToLong(GarbageCollectorMXBean::getCollectionTime).sum();
    }

    /** Ce que fait le serveur, toutes les deux millisecondes : un tick long dit ainsi pourquoi. */
    private static void guetter(final Thread moi, final Thread serveur)
    {
        while (!moi.isInterrupted() && serveur.isAlive())
        {
            java.util.concurrent.locks.LockSupport.parkNanos(2_000_000L);
            final StackTraceElement[] pile = serveur.getStackTrace();
            synchronized (PILES)
            {
                PILES.add(pile);
            }
        }
    }

    /** Les appels les plus présents dans les piles du tick, du plus gros au plus petit. */
    private static String pourquoi()
    {
        final Map<String, Integer> vus = new java.util.HashMap<>();
        final int total;
        synchronized (PILES)
        {
            total = PILES.size();
            for (final StackTraceElement[] pile : PILES)
            {
                java.util.Arrays.stream(pile).map(e -> e.getClassName().substring(e.getClassName().lastIndexOf('.') + 1) + "." + e.getMethodName()).distinct().forEach(m -> vus.merge(m, 1, Integer::sum));
            }
        }
        return total + " piles : " + vus.entrySet().stream().sorted(Map.Entry.<String, Integer>comparingByValue().reversed()).limit(60).map(e -> e.getKey() + " " + e.getValue()).collect(java.util.stream.Collectors.joining(", "));
    }

    @SubscribeEvent(priority = EventPriority.LOWEST)
    public static void onPost(final ServerTickEvent.Post event)
    {
        if (releve == null && FICHIER == null)
        {
            return;
        }
        final Tick t = new Tick((System.nanoTime() - debut) / 1e6, Deplacement.dernierCout(), Deplacement.derniereEtape());
        if (releve != null)
        {
            releve.add(t);
        }
        if (FICHIER != null)
        {
            ecrire(event.getServer().getTickCount(), t);
            if (t.total() > LONG_MS)
            {
                InterregneMod.LOGGER.info("[ticks] {} : {} ms dont {} de déplacement ({}), {} de mémoire, {} de calcul du fil principal, {}", event.getServer().getTickCount(), Math.round(t.total()), Math.round(t.deplacement()), t.etape(),
                  memoire() - memoire, (ManagementFactory.getThreadMXBean().getCurrentThreadCpuTime() - calcul) / 1_000_000, pourquoi());
            }
            synchronized (PILES)
            {
                PILES.clear();
            }
            memoire = memoire();
            calcul = ManagementFactory.getThreadMXBean().getCurrentThreadCpuTime();
            fin = System.nanoTime();
        }
    }

    private static void ecrire(final int tick, final Tick t)
    {
        try
        {
            if (sortie == null)
            {
                sortie = new PrintWriter(Files.newBufferedWriter(Path.of(FICHIER), StandardCharsets.UTF_8));
                sortie.println("tick;heure;total;deplacement;etape");
            }
            sortie.printf(Locale.ROOT, "%d;%d;%.2f;%.2f;%s%n", tick, System.currentTimeMillis(), t.total(), t.deplacement(), t.etape());
            if (tick % 100 == 0)
            {
                sortie.flush();
            }
        }
        catch (final IOException e)
        {
            throw new IllegalStateException(e);
        }
    }

    @SubscribeEvent
    public static void onStopping(final ServerStoppingEvent event)
    {
        if (sortie != null)
        {
            sortie.close();
            sortie = null;
        }
    }
}
