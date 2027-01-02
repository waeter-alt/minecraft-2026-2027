package fr.kodistan.interregne.client.tutorial;

import fr.kodistan.interregne.client.hud.InterregneHud.Compteur;

import java.util.List;
import java.util.Locale;

/**
 * The visit of the counters top right (Duncan, 2026-12-20): what Influence is for, how to earn it, and what may happen to the
 * gold of each reserve. Here its texts and its pure rules: when it may start, and where it stands. {@link VisiteScreen} draws it.
 * <p>
 * It opens by itself once per player, after the town's first gold (objective « or »), at a quiet moment; the war overtaking it,
 * it is given up, as the other pauses ({@link Explication#abandonnee}). It holds no objective and pays nothing: the course goes
 * on whatever becomes of it.
 */
public final class Visite
{
    /** The tip id the server remembers ({@code TutorialData}): seen to the end, or passed. */
    public static final String ID = "visite.compteurs";

    /** Quiet ticks in a row before it opens, so it never lands on the end of something. */
    static final int CALME = 60;
    /** Ticks after a blow, given or taken, or an enemy seen close, that still count as a fight. */
    static final int COMBAT = 200;

    /**
     * One bubble.
     *
     * @param titre what the arrow points at
     */
    public record Etape(Compteur compteur, String titre, String texte)
    {
    }

    /**
     * What the opening depends on, read each tick.
     *
     * @param tuto       the tutorial shows (not passed, not off)
     * @param vue        this player saw the visit, or passed it
     * @param or         the town's « or » objective is paid: its first gold is in the regional bank
     * @param compteurs  the counters are on screen
     * @param ecran      a screen is open
     * @param bandeau    a banner is on screen or waiting
     * @param arene      the player is in an arena
     * @param assaut     an assault of his town runs
     * @param combat     he gave or took a blow lately, or an enemy is on him
     * @param occupe     dead, falling, gliding, or a mouse button held
     * @param etape      {@link #attend}: the visit waits for a pause (a site rising, between two tasks)
     */
    public record Moment(boolean tuto, boolean vue, boolean or, boolean compteurs, boolean ecran, boolean bandeau, boolean arene, boolean assaut,
                         boolean combat, boolean occupe, boolean etape)
    {
        /** It is due for this player, now or later. */
        public boolean due()
        {
            return tuto && !vue && or;
        }

        /** Nothing in the way. */
        public boolean calme()
        {
            return compteurs && !ecran && !bandeau && !danger() && !occupe && !etape;
        }

        /** What closes a visit under way: the server does not pause behind it. */
        public boolean danger()
        {
            return arene || assaut || combat;
        }
    }

    /** The card holds a task to do now, or the war act is followed: its messenger comes in the pauses of the card (G8). */
    static boolean attend(final boolean aFaire, @org.jetbrains.annotations.Nullable final fr.kodistan.interregne.tutorial.Parcours.Objectif suivi)
    {
        return aFaire || guerre(suivi);
    }

    /** The war act is followed. */
    static boolean guerre(@org.jetbrains.annotations.Nullable final fr.kodistan.interregne.tutorial.Parcours.Objectif suivi)
    {
        return suivi != null && suivi.acte() == fr.kodistan.interregne.tutorial.Parcours.Acte.GUERRE;
    }

    /** The clock's bar of an assault ({@code WarAssaults.updateClock}). */
    static boolean assaut(final String barre)
    {
        return barre.startsWith(ASSAUT);
    }

    /** That of the assault on this town. */
    static boolean assautSur(final String barre, final String ville)
    {
        return !ville.isEmpty() && barre.startsWith(ASSAUT + ville + " — ");
    }

    private static final String ASSAUT = "⚔ Bataille à ";

    private final int nombre;
    private int calme;
    private int etape;

    public Visite()
    {
        this(NOMBRE);
    }

    /** The same rules for another pause of the tutorial ({@link Explication}), with its own count of bubbles. */
    Visite(final int nombre)
    {
        this.nombre = nombre;
    }

    /**
     * One tick: whether the visit opens now.
     */
    public boolean tick(final Moment moment)
    {
        calme = moment.due() && moment.calme() ? calme + 1 : 0;
        if (calme < CALME)
        {
            return false;
        }
        // Counted again from nothing, should something close it: it must not come back the next tick
        calme = 0;
        return true;
    }

    /** Another pause opened: the quiet is counted again from its end. */
    void deranger()
    {
        calme = 0;
    }

    /** The bubble it stands at: kept when a blow closes it, so it comes back where it was. */
    public int etape()
    {
        return etape;
    }

    /**
     * « Suivant »: to the next bubble, or false at the last one, the visit being over.
     */
    public boolean suivant()
    {
        if (etape >= nombre - 1)
        {
            return false;
        }
        etape++;
        return true;
    }

    public void recommencer()
    {
        etape = 0;
        calme = 0;
    }

    static final int NOMBRE = 4;

    /**
     * The bubbles, in order.
     *
     * @param frais the Imperial Bank's share on a withdrawal (0.02 for 2 %)
     */
    public static List<Etape> etapes(final double frais)
    {
        return List.of(
          new Etape(Compteur.INFLUENCE, "L'Influence",
            "Le trône ira à la ville qui en a le plus. Alliances et guerres gagnées en rapportent."),
          new Etape(Compteur.REGIONALE, "La banque régionale",
            "Le Trésor, qui paie tes chantiers. Pendant une bataille, l'ennemi peut en piller une partie."),
          new Etape(Compteur.BOURSE, "Les couronnes sur toi", "Elles tombent au sol si tu meurs. N'importe qui peut les ramasser."),
          new Etape(Compteur.IMPERIALE, "La banque impériale",
            frais > 0 ? "Les couronnes que tu y déposes sont en sécurité, et elles paient tes achats dans la cité. Chaque retrait coûte " + pourcent(frais) + " de frais."
              : "Les couronnes que tu y déposes sont en sécurité, et elles paient tes achats dans la cité. Les retraits sont sans frais."));
    }

    /** « 2 % », « 2,5 % ». */
    static String pourcent(final double part)
    {
        final double p = Math.round(part * 1000) / 10.0;
        return (p == Math.rint(p) ? Long.toString((long) p) : String.format(Locale.FRANCE, "%.1f", p)) + "\u00a0%";
    }
}
