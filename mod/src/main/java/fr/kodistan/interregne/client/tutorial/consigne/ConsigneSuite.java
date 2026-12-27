package fr.kodistan.interregne.client.tutorial.consigne;

import org.jetbrains.annotations.Nullable;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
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
 * <li>never while a screen is open nor while {@code libre} is false (a big banner, the town's sign): it waits, the card
 * hidden. A screen opened over it: a success already seen ({@link #VUE_MS}) is never played again, the task enters alone
 * if it was not read; a success not seen yet is kept and joins whatever is paid meanwhile (naif-1b: each closing of a
 * window played the success before last again, then the new one, about ten seconds before the task was written);</li>
 * <li>an objective paid while a task is announced: its success takes the plate at once;</li>
 * <li>an objective paid whose pause is still to come (the mine, the crates, upgrading, the counters): success, then the pause,
 * then the task.</li>
 * </ul>
 */
public final class ConsigneSuite
{
    /** How long the card waits for the visit of the counters to open after the gold objective's success. */
    public static final long VISITE_MS = 6000;
    /** A success shown this long was seen: a window opened over it does not bring it back. */
    public static final long VUE_MS = 800;
    /** A task announced this long was read: after a window, the card takes its place without a second entry. */
    public static final long LUE_MS = 1000;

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
    /** The payments the sequence on screen tells: back in {@link #payees} if a window hides it before it was seen. */
    private List<Payee> jouees = List.of();
    private long dernierT;
    private long dernierMaintenant;
    @Nullable
    private String cle;
    private boolean pose;
    @Nullable
    private Changement.Sequence sequence;
    private long debut;
    private boolean annoncee;
    private boolean avantVisite;
    private long visiteDepuis = -1;
    /** The objective whose pause is waited for. */
    @Nullable
    private String attendue;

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

    /** A screen is open at this frame, over the sequence if one was playing: see the class comment. */
    public void ecran()
    {
        if (sequence == null)
        {
            return;
        }
        final Consigne n = sequence.nouvelle();
        if (sequence.reussite() != null && dernierT < VUE_MS)
        {
            payees.addAll(0, jouees);
        }
        else if (n != null && dernierT >= Changement.debutAnnonce(sequence) + LUE_MS)
        {
            cle = cle(n);
        }
        else if (n == null && avantVisite)
        {
            visiteDepuis = dernierMaintenant;
        }
        jouees = List.of();
        sequence = null;
        avantVisite = false;
    }

    /**
     * A banner or a window delays the pause waited for: its time starts over, or a « … est malade » used it up and the next
     * task was announced before the pause.
     */
    public void retenir(final long maintenant)
    {
        if (visiteDepuis >= 0)
        {
            visiteDepuis = maintenant;
        }
    }

    public void oublier()
    {
        payees.clear();
        jouees = List.of();
        sequence = null;
        cle = null;
        pose = false;
        avantVisite = false;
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

    /** The end card is no task: the big banner has just said « Tutoriel terminé », the plate said it again (verif3, 437). */
    @Nullable
    private static Consigne aAnnoncer(@Nullable final Consigne c)
    {
        return c == null || !c.pas().isEmpty() && c.pas().stream().allMatch(p -> p.etat() == Consigne.Etat.IDEE) ? null : c;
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
        return image(maintenant, c, libre, visite ? Set.of(or) : Set.of());
    }

    /**
     * @param pauses ids of the objectives after which a pause of the tutorial is still to come: the new task waits for it
     */
    public Vue image(final long maintenant, @Nullable final Consigne c, final boolean libre, final Set<String> pauses)
    {
        final List<Son> sons = new ArrayList<>();
        final String nouvelle = c == null ? null : cle(c);
        if (sequence != null && !payees.isEmpty() && libre && maintenant - debut >= Changement.debutAnnonce(sequence))
        {
            // Another objective paid while the task is announced: its success now, not after the announcement
            if (sequence.nouvelle() == null && avantVisite)
            {
                visiteDepuis = maintenant;
            }
            sequence = null;
            avantVisite = false;
        }
        if (sequence != null)
        {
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
                    sequence = new Changement.Sequence(sequence.reussite(), sequence.recompense(), aAnnoncer(c));
                }
                else if (aAnnoncer(c) == null)
                {
                    sequence = null;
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
                dernierT = t;
                dernierMaintenant = maintenant;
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
            jouees = List.of();
            avantVisite = false;
        }
        if (visiteDepuis >= 0)
        {
            if (attendue != null && pauses.contains(attendue) && maintenant - visiteDepuis < VISITE_MS)
            {
                // The card at its place, quietly: its entry at the centre is kept for after the visit (naif-3, 092: five
                // seconds with no task on screen)
                return new Vue(c, null, 0, sons);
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
        if (change && !libre && aAnnoncer(c) == null)
        {
            return new Vue(null, null, 0, sons);
        }
        if (!payees.isEmpty() || change && !c.attente() && aAnnoncer(c) != null)
        {
            if (!libre)
            {
                return new Vue(null, null, 0, sons);
            }
            if (!payees.isEmpty())
            {
                attendue = payees.stream().map(Payee::id).filter(pauses::contains).findFirst().orElse(null);
                avantVisite = attendue != null;
                final String recompense = additionner(payees.stream().map(Payee::recompense).toList());
                sequence = new Changement.Sequence(payees.get(payees.size() - 1).texte(), recompense.isEmpty() ? null : recompense, avantVisite ? null : aAnnoncer(c));
                jouees = List.copyOf(payees);
                payees.clear();
                annoncee = false;
                sons.add(Son.REUSSITE);
            }
            else
            {
                sequence = new Changement.Sequence(null, null, c);
                jouees = List.of();
                annoncee = true;
                sons.add(Son.NOUVELLE);
            }
            debut = maintenant;
            dernierT = 0;
            dernierMaintenant = maintenant;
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
