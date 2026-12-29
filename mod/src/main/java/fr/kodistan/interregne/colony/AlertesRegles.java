package fr.kodistan.interregne.colony;

import java.util.ArrayList;
import java.util.EnumMap;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;

/**
 * When one town's problems are announced: each once, those that come together in one banner, none during an assault (what is
 * still true after it is announced then). Pure, {@code AlertesReglesTest}; {@link Alertes} feeds it.
 * <p>
 * A problem is a key, {@code who} or {@code who/what}: two tools asked by one hut are two problems but one worker.
 */
public final class AlertesRegles
{
    /** What comes within this time of the first problem is told with it. */
    static final long GROUPE = 40;
    /** A tool is told only once still missing after this long: the warehouse often settles it at once. */
    static final long PATIENCE_OUTIL = 100;
    /** An announced problem is new again only after this long without it: a citizen's hunger comes and goes. */
    static final long OUBLI = 1200;

    /** @param nombre the citizens or workers concerned */
    public record Annonce(AlerteGenre genre, int nombre)
    {
    }

    private static final class Suivi
    {
        private final long vuA;
        private long dernierA;
        private boolean annonce;

        private Suivi(final long now)
        {
            vuA = now;
        }
    }

    private final Map<AlerteGenre, Map<String, Suivi>> suivis = new EnumMap<>(AlerteGenre.class);

    /**
     * @param now      in ticks, never going back
     * @param presents the problems true now, by kind
     * @param retenu   an assault touches the town: nothing is announced
     */
    public List<Annonce> passer(final long now, final Map<AlerteGenre, Set<String>> presents, final boolean retenu)
    {
        final List<Annonce> annonces = new ArrayList<>();
        for (final AlerteGenre genre : AlerteGenre.values())
        {
            final Set<String> ici = presents.getOrDefault(genre, Set.of());
            final Map<String, Suivi> connus = suivis.computeIfAbsent(genre, g -> new HashMap<>());
            ici.forEach(cle -> connus.computeIfAbsent(cle, c -> new Suivi(now)).dernierA = now);
            connus.entrySet().removeIf(e -> !ici.contains(e.getKey()) && (!e.getValue().annonce || now - e.getValue().dernierA > OUBLI));

            final long delai = genre == AlerteGenre.OUTIL ? PATIENCE_OUTIL : GROUPE;
            final List<String> nouveaux = connus.entrySet().stream().filter(e -> !e.getValue().annonce).map(Map.Entry::getKey).toList();
            if (retenu || nouveaux.stream().noneMatch(cle -> now - connus.get(cle).vuA >= delai))
            {
                continue;
            }
            nouveaux.forEach(cle -> connus.get(cle).annonce = true);
            annonces.add(new Annonce(genre, qui(nouveaux)));
        }
        return annonces;
    }

    /** How many citizens or workers these problems are about. */
    static int qui(final java.util.Collection<String> cles)
    {
        return (int) cles.stream().map(cle -> cle.indexOf('/') < 0 ? cle : cle.substring(0, cle.indexOf('/'))).distinct().count();
    }

    /** How many problems of this kind were announced and are not forgotten yet. */
    public int annonces(final AlerteGenre genre)
    {
        return (int) suivis.getOrDefault(genre, Map.of()).values().stream().filter(s -> s.annonce).count();
    }
}
