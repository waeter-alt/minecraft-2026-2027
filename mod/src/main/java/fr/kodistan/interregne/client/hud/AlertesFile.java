package fr.kodistan.interregne.client.hud;

import fr.kodistan.interregne.colony.AlerteGenre;
import fr.kodistan.interregne.network.AlertesPayload;
import org.jetbrains.annotations.Nullable;

import java.util.ArrayDeque;
import java.util.Deque;
import java.util.HashMap;
import java.util.Iterator;
import java.util.Map;

/**
 * The Intendance's banners, one at a time, and the badge's figure ({@link AlertesPayload#pastille}). A banner waits as long as {@link #avancer} is not told the
 * way is free, and what was settled meanwhile is dropped. {@link #visible} is true only while a banner really shows: the other
 * banners wait on that alone, never on this queue, or each would wait for the other. Pure: {@code AlertesFileTest}.
 */
final class AlertesFile
{
    /** The mock-up's times: on screen, the flight to the key's tab, and the moment the badge takes its new figure. */
    static final long VIE_MS = 4500;
    static final long VOL_MS = 500;
    static final long ARRIVEE_MS = VIE_MS + 400;
    /** Seen this long, a banner cut by a window does not come back. */
    static final long VU_MS = 1500;
    /** Shown this soon after the server's word, the badge still waits for the banner to bring it. */
    private static final long DIRECT_MS = 500;

    record Alerte(int ville, AlerteGenre genre, int nombre, long recueA)
    {
    }

    private final Map<Integer, AlertesPayload> etats = new HashMap<>();
    private final Deque<Alerte> file = new ArrayDeque<>();
    @Nullable
    private Alerte courante;
    private long debut;
    private boolean directe;
    private long arriveeA = Long.MAX_VALUE;

    void recevoir(final AlertesPayload p, final long now)
    {
        etats.put(p.ville(), p.annoncer(null, 0));
        if (p.genre() == null)
        {
            return;
        }
        // Two of a kind waiting make one banner
        int nombre = p.nombre();
        for (final Iterator<Alerte> it = file.iterator(); it.hasNext(); )
        {
            final Alerte each = it.next();
            if (each.ville() == p.ville() && each.genre() == p.genre())
            {
                nombre += each.nombre();
                it.remove();
            }
        }
        file.add(new Alerte(p.ville(), p.genre(), nombre, now));
    }

    /**
     * @param ville the town of the G key, -1 while it is not known
     * @param libre nothing else holds the top of the screen
     * @return true when a banner starts now
     */
    boolean avancer(final long now, final int ville, final boolean libre)
    {
        if (courante != null)
        {
            if (now - debut >= VIE_MS + VOL_MS)
            {
                courante = null;
            }
            else if (!calme(courante.ville()))
            {
                interrompre(now);
            }
            else
            {
                return false;
            }
        }
        while (ville >= 0 && !file.isEmpty())
        {
            final Alerte a = file.peek();
            final AlertesPayload etat = etats.get(a.ville());
            final int reste = a.ville() != ville || etat == null ? 0 : Math.min(a.nombre(), etat.compte(a.genre()));
            if (reste <= 0)
            {
                file.poll();
                continue;
            }
            if (!libre || !etat.calme())
            {
                return false;
            }
            file.poll();
            courante = new Alerte(a.ville(), a.genre(), reste, a.recueA());
            debut = now;
            directe = now - a.recueA() <= DIRECT_MS;
            arriveeA = now + ARRIVEE_MS;
            return true;
        }
        return false;
    }

    private boolean calme(final int ville)
    {
        final AlertesPayload etat = etats.get(ville);
        return etat == null || etat.calme();
    }

    /** A window or an assault takes the screen: the banner leaves, and comes back later unless it was read. */
    void interrompre(final long now)
    {
        if (courante == null)
        {
            return;
        }
        if (now - debut < VU_MS)
        {
            file.addFirst(courante);
        }
        courante = null;
        arriveeA = Long.MAX_VALUE;
    }

    /** The player opened the Intendance: he knows. */
    void vue()
    {
        courante = null;
        file.clear();
        arriveeA = Long.MAX_VALUE;
    }

    /** Nothing shows nor waits. */
    boolean rien()
    {
        return courante == null && file.isEmpty();
    }

    void vider()
    {
        vue();
        etats.clear();
    }

    boolean visible(final long now)
    {
        return courante != null && now - debut < VIE_MS + VOL_MS;
    }

    @Nullable
    Alerte courante()
    {
        return courante;
    }

    long age(final long now)
    {
        return now - debut;
    }

    /** What waits at the Intendance of this town, as its page counts it. */
    int total(final int ville)
    {
        final AlertesPayload etat = etats.get(ville);
        return etat == null ? 0 : etat.total();
    }

    /** The badge's figure: what a banner is bringing is added when it lands. */
    int pastille(final int ville, final long now)
    {
        final boolean enRoute = courante != null && directe && courante.ville() == ville && now - debut < ARRIVEE_MS;
        final AlertesPayload etat = etats.get(ville);
        return Math.max(0, (etat == null ? 0 : etat.pastille()) - (enRoute ? courante.nombre() : 0));
    }

    /** Milliseconds since the last banner landed on the tab, negative before. */
    long depuisArrivee(final long now)
    {
        return arriveeA == Long.MAX_VALUE ? -1 : now - arriveeA;
    }
}
