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

    @Nullable
    private static PrintWriter sortie;
    @Nullable
    private static List<Tick> releve;
    private static long debut;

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
