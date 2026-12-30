package fr.kodistan.interregne.client.dev;

import fr.kodistan.interregne.InterregneMod;
import net.minecraft.client.Minecraft;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.RenderFrameEvent;
import org.jetbrains.annotations.Nullable;

import java.io.IOException;
import java.io.PrintWriter;
import java.lang.management.GarbageCollectorMXBean;
import java.lang.management.ManagementFactory;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.concurrent.locks.LockSupport;
import java.util.stream.Collectors;

/**
 * Ce qu'un joueur voit saccader : avec la variable d'environnement {@code INTERREGNE_IMAGES}, un client de test écrit dans
 * {@code images.csv}, chaque seconde, son nombre d'images et la plus longue. L'heure est celle de {@code ReleveTicks}. Une image
 * de plus de {@link #LONGUE_MS} dit dans le journal ce que le jeu faisait.
 */
@EventBusSubscriber(modid = InterregneMod.MODID, value = Dist.CLIENT)
public final class ReleveImages
{
    private static final boolean ACTIF = System.getenv("INTERREGNE_IMAGES") != null;

    private static final double LONGUE_MS = 100;
    private static final List<StackTraceElement[]> PILES = new ArrayList<>();

    @Nullable
    private static PrintWriter sortie;
    private static long derniere;
    private static long seconde;
    private static int images;
    private static long pire;
    private static long calcul;
    private static long memoire;

    private ReleveImages()
    {
    }

    @SubscribeEvent
    public static void onImage(final RenderFrameEvent.Post event) throws IOException
    {
        if (!ACTIF || Minecraft.getInstance().level == null)
        {
            return;
        }
        final long maintenant = System.nanoTime();
        if (sortie == null)
        {
            sortie = new PrintWriter(Files.newBufferedWriter(Minecraft.getInstance().gameDirectory.toPath().resolve("images.csv"), StandardCharsets.UTF_8));
            sortie.println("heure;images;pire");
            derniere = maintenant;
            seconde = maintenant;
            guetter(Thread.currentThread());
        }
        images++;
        if ((maintenant - derniere) / 1e6 > LONGUE_MS)
        {
            InterregneMod.LOGGER.info("[images] {} ms, {} de calcul, {} de mémoire, {}", (maintenant - derniere) / 1_000_000, (calcul() - calcul) / 1_000_000, memoire() - memoire, pourquoi());
        }
        calcul = calcul();
        memoire = memoire();
        synchronized (PILES)
        {
            PILES.clear();
        }
        pire = Math.max(pire, maintenant - derniere);
        derniere = maintenant;
        if (maintenant - seconde >= 1_000_000_000L)
        {
            sortie.printf(Locale.ROOT, "%d;%d;%.1f%n", System.currentTimeMillis(), images, pire / 1e6);
            sortie.flush();
            seconde = maintenant;
            images = 0;
            pire = 0;
        }
    }

    private static long calcul()
    {
        return ManagementFactory.getThreadMXBean().getCurrentThreadCpuTime();
    }

    private static long memoire()
    {
        return ManagementFactory.getGarbageCollectorMXBeans().stream().mapToLong(GarbageCollectorMXBean::getCollectionTime).sum();
    }

    private static void guetter(final Thread jeu)
    {
        final Thread guetteur = new Thread(() -> {
            while (jeu.isAlive())
            {
                LockSupport.parkNanos(5_000_000L);
                final StackTraceElement[] pile = jeu.getStackTrace();
                synchronized (PILES)
                {
                    PILES.add(pile);
                }
            }
        }, "Relevé des images");
        guetteur.setDaemon(true);
        guetteur.start();
    }

    private static String pourquoi()
    {
        final Map<String, Integer> vus = new HashMap<>();
        synchronized (PILES)
        {
            for (final StackTraceElement[] pile : PILES)
            {
                Arrays.stream(pile).map(e -> e.getClassName().substring(e.getClassName().lastIndexOf('.') + 1) + "." + e.getMethodName()).distinct().forEach(m -> vus.merge(m, 1, Integer::sum));
            }
            return PILES.size() + " piles : " + vus.entrySet().stream().sorted(Map.Entry.<String, Integer>comparingByValue().reversed()).limit(50)
                                                  .map(e -> e.getKey() + " " + e.getValue()).collect(Collectors.joining(", "));
        }
    }
}
