package fr.kodistan.interregne.walls;

/**
 * The rules of the gates' portcullises, without the world: how tall they are, what a war changes, when one lifts for a
 * passer-by, on which side somebody under it is pushed, how the panel falls and rises. {@link Herses} applies them.
 */
public final class HerseRegles
{
    /** MineColonies' own limits: a taller gate would not be one gate for it. */
    static final int HAUTEUR_BOIS = 5;
    static final int HAUTEUR_FER = 8;

    /** Ticks of the fall, until the blocks turn solid, and of the way up. */
    public static final int CHUTE = 7;
    public static final int REMONTEE = 26;

    /** How far a member opens and shuts a gate he aims at, in blocks from his eyes. */
    public static final double PORTEE = 8;

    /** Half the thickness of MineColonies' gate shape, and a hair more. */
    private static final double DEMI_EPAISSEUR = 0.2;
    private static final double MARGE = 0.02;

    /** What a change in the town's wars does to its gates. */
    enum Bascule
    {
        RIEN, FERMER, ROUVRIR
    }

    private HerseRegles()
    {
    }

    /** Rows of portcullis over a passage: up to the lintel, within what MineColonies allows. */
    static int hauteur(final int floor, final int crest, final boolean bois)
    {
        return Math.min(crest - 1 - floor, bois ? HAUTEUR_BOIS : HAUTEUR_FER);
    }

    /** Only the first war closes and only the last peace opens: in between, the members' own choice stands. */
    static Bascule bascule(final boolean avant, final boolean maintenant)
    {
        return avant == maintenant ? Bascule.RIEN : maintenant ? Bascule.FERMER : Bascule.ROUVRIR;
    }

    /**
     * Whether the portcullis should be up now.
     *
     * @param fermee  the state its members (or the war) want
     * @param passant somebody of the town is about to walk through
     * @param ennemi  a raider or an assault troop is close
     */
    static boolean levee(final boolean fermee, final boolean guerre, final boolean passant, final boolean ennemi)
    {
        return !fermee || passant && !guerre && !ennemi;
    }

    /**
     * Where somebody caught in the plane goes, along the passage: to the side he is on already.
     *
     * @param centre    his centre, along the passage
     * @param demi      half his width
     * @param plan      the middle of the portcullis
     * @param interieur +1 or -1: which way the town lies
     * @param deLaVille one of the town goes inside when he stands right in the middle, anybody else outside
     */
    static double pousse(final double centre, final double demi, final double plan, final int interieur, final boolean deLaVille)
    {
        final double ecart = centre - plan;
        final double cote = Math.abs(ecart) > 0.01 ? Math.signum(ecart) : deLaVille ? interieur : -interieur;
        return plan + cote * (DEMI_EPAISSEUR + demi + MARGE);
    }

    /** Whether somebody this wide, there along the passage, stands in the portcullis. */
    static boolean dansLePlan(final double centre, final double demi, final double plan)
    {
        return Math.abs(centre - plan) < DEMI_EPAISSEUR + demi;
    }

    /** How high the panel still hangs, in blocks, this long after it was let go: it falls faster and faster. */
    public static double chute(final double ticks, final int hauteur)
    {
        final double t = Math.clamp(ticks / CHUTE, 0, 1);
        return hauteur * (1 - t * t);
    }

    /** How high it has been wound up: evenly, easing off at the top. */
    public static double remontee(final double ticks, final int hauteur)
    {
        final double t = Math.clamp(ticks / REMONTEE, 0, 1);
        return hauteur * (1 - (1 - t) * (1 - t));
    }
}
