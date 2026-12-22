package fr.kodistan.interregne.client.tutorial.consigne;

import org.jetbrains.annotations.Nullable;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * When the change of task is played (conception tuto-interface, P5, P6 and section 8, points 2 and 7): what the HUD shows
 * at each frame, the card or the central plate of {@link Changement}. No Minecraft, no clock of its own: the HUD gives the
 * time, the task of the moment and whether the top of the screen is free.
 * <ul>
 * <li>an objective paid: one sequence, success and reward, then the new task; several paid at once make one sequence, their
 * rewards added;</li>
 * <li>a new task with nothing paid: its entry at the centre alone; a line that only waits (« … en chantier… ») takes the
 * card's place without any entry;</li>
 * <li>never while a screen is open nor while {@code libre} is false (a banner, the town's sign): it waits, the card hidden,
 * and starts again from the beginning if a screen opened over it;</li>
 * <li>the gold objective paid with the visit of the counters still to come: success, then the visit, then the task.</li>
 * </ul>
 */
public final class ConsigneSuite
{
    /** How long the card waits for the visit of the counters to open after the gold objective's success. */
    public static final long VISITE_MS = 6000;

    public enum Son
    {
        REUSSITE, NOUVELLE
    }

    /**
     * One frame: the card settled, or the sequence at {@code t}; both null when nothing is to be drawn.
     */
    public record Vue(@Nullable Consigne carte, @Nullable Changement.Sequence sequence, long t, List<Son> sons)
    {
    }

    private record Payee(String id, String texte, String recompense)
    {
    }

    private static final Pattern GAIN = Pattern.compile("^\\+(\\d+) (.+)$");

    private final List<Payee> payees = new ArrayList<>();
    @Nullable
    private String cle;
    private boolean pose;
    @Nullable
    private Changement.Sequence sequence;
    private long debut;
    private boolean annoncee;
    private boolean pause;
    private boolean avantVisite;
    private long visiteDepuis = -1;

    /** An objective was paid: its task as the card wrote it, and what it gave (« +10 Couronnes, … », may be empty). */
    public void reussite(final String id, final String texte, @Nullable final String recompense)
    {
        payees.add(new Payee(id, texte, recompense == null ? "" : recompense));
    }

    /** A sequence plays or waits its turn: the other banners of the HUD wait for it. */
    public boolean occupe()
    {
        return sequence != null || !payees.isEmpty();
    }

    public boolean enSequence()
    {
        return sequence != null;
    }

    /** A screen is open at this frame: the sequence will start again once it has closed. */
    public void ecran()
    {
        pause = sequence != null;
    }

    public void oublier()
    {
        payees.clear();
        sequence = null;
        cle = null;
        pose = false;
        pause = false;
        visiteDepuis = -1;
    }

    /** The next task takes the card's place at once, without entry (captures, tests). */
    public void poser()
    {
        oublier();
        pose = true;
    }

    /** What tells two tasks apart: a counter that climbs or a reason that leaves is the same task. */
    public static String cle(final Consigne c)
    {
        return c.texte() + (c.attente() ? "|attente" : "");
    }

    /**
     * @param maintenant ms
     * @param c          the task of the moment, or null
     * @param libre      nothing else holds the top of the screen
     * @param visite     the visit of the counters is still to be seen
     * @param or         id of the objective after which the visit opens
     */
    public Vue image(final long maintenant, @Nullable final Consigne c, final boolean libre, final boolean visite, final String or)
    {
        final List<Son> sons = new ArrayList<>();
        final String nouvelle = c == null ? null : cle(c);
        if (sequence != null)
        {
            if (pause)
            {
                debut = maintenant;
                pause = false;
            }
            final Consigne n = sequence.nouvelle();
            if (n != null && c == null)
            {
                sequence = null;
                cle = null;
            }
            else if (n != null && !cle(n).equals(nouvelle))
            {
                if (maintenant - debut < Changement.debutAnnonce(sequence))
                {
                    sequence = new Changement.Sequence(sequence.reussite(), sequence.recompense(), c);
                }
                else
                {
                    // Another task was already announced: this one gets its own entry
                    sequence = new Changement.Sequence(null, null, c);
                    debut = maintenant;
                    annoncee = false;
                }
            }
            else if (n != null)
            {
                sequence = new Changement.Sequence(sequence.reussite(), sequence.recompense(), c);
            }
        }
        if (sequence != null)
        {
            final long t = maintenant - debut;
            if (t < Changement.duree(sequence))
            {
                if (sequence.nouvelle() != null && !annoncee && t >= Changement.debutAnnonce(sequence))
                {
                    annoncee = true;
                    sons.add(Son.NOUVELLE);
                }
                return new Vue(null, sequence, t, sons);
            }
            if (sequence.nouvelle() != null)
            {
                cle = cle(sequence.nouvelle());
            }
            else if (avantVisite)
            {
                visiteDepuis = maintenant;
            }
            sequence = null;
            avantVisite = false;
        }
        if (visiteDepuis >= 0)
        {
            if (visite && maintenant - visiteDepuis < VISITE_MS)
            {
                return new Vue(null, null, 0, sons);
            }
            visiteDepuis = -1;
        }
        if (pose)
        {
            pose = false;
            cle = nouvelle;
            return new Vue(c, null, 0, sons);
        }
        final boolean change = nouvelle != null && !nouvelle.equals(cle);
        if (!payees.isEmpty() || change && !c.attente())
        {
            if (!libre)
            {
                return new Vue(null, null, 0, sons);
            }
            if (!payees.isEmpty())
            {
                avantVisite = visite && payees.stream().anyMatch(p -> p.id().equals(or));
                final String recompense = additionner(payees.stream().map(Payee::recompense).toList());
                sequence = new Changement.Sequence(payees.get(payees.size() - 1).texte(), recompense.isEmpty() ? null : recompense, avantVisite ? null : c);
                payees.clear();
                annoncee = false;
                sons.add(Son.REUSSITE);
            }
            else
            {
                sequence = new Changement.Sequence(null, null, c);
                annoncee = true;
                sons.add(Son.NOUVELLE);
            }
            debut = maintenant;
            return new Vue(null, sequence, 0, sons);
        }
        if (change || nouvelle == null)
        {
            cle = nouvelle;
        }
        return new Vue(c, null, 0, sons);
    }

    /**
     * Several rewards as one line: « +10 Couronnes, +1 caisse de bois » and « +15 Couronnes, +1 caisse de bois » give
     * « +25 Couronnes, +2 caisses de bois ». What is not a count is kept once.
     */
    public static String additionner(final List<String> recompenses)
    {
        final Map<String, Integer> gains = new LinkedHashMap<>();
        for (final String each : recompenses)
        {
            for (final String part : each.split(", "))
            {
                if (part.isBlank())
                {
                    continue;
                }
                final Matcher m = GAIN.matcher(part.strip());
                if (m.matches())
                {
                    gains.merge(m.group(2).replaceFirst("^caisses ", "caisse "), Integer.parseInt(m.group(1)), Integer::sum);
                }
                else
                {
                    gains.putIfAbsent(part.strip(), -1);
                }
            }
        }
        final List<String> out = new ArrayList<>();
        gains.forEach((quoi, n) -> out.add(n < 0 ? quoi : "+" + n + " " + (n > 1 ? quoi.replaceFirst("^caisse ", "caisses ") : quoi)));
        return String.join(", ", out);
    }
}
