package fr.kodistan.interregne.arena.match;

/**
 * The keys the match screen adds to {@code ArenaGimmickPayload.extra}, shared by the server that writes them and the
 * client that reads them (docs/oneshot/arenes-combat-conception.md, 8.1).
 * <p>
 * Every time is a game time ({@code level.getGameTime()}), never what is left: the state is sent again as soon as it
 * differs, a countdown would send one packet a second to each player.
 */
public final class MatchKeys
{
    /**
     * Compound: the next event, {@link #ID} and {@link #A} (when it starts, notice over). The one announced during a notice,
     * absent while one is active.
     */
    public static final String PROCHAIN = "prochain";
    /** Int: length of the notice, in ticks. */
    public static final String PREAVIS = "preavis";
    /**
     * List of compounds: {@link #X}, {@link #Y}, {@link #Z}, {@link #A} (when it lands), {@link #ETAT}. Two at most, one just opened
     * included: it is told for {@code ArenaAirdrops.OPENED_TICKS}, {@link #A} being when it was.
     */
    public static final String COFFRES = "coffres";
    /** Int: Influence for an objective taken now, 0 when it would pay nothing. */
    public static final String GAIN_OBJECTIF = "gainObjectif";
    /** Int: Influence for an elimination. */
    public static final String GAIN_KILL = "gainKill";
    /**
     * Compound: objective id to a compound {@link #CAMPS} and {@link #MOI}, for the objectives with a circle. With two hills,
     * the one the player stands in, else the nearest.
     */
    public static final String DEDANS = "dedans";

    /** String. */
    public static final String ID = "id";
    /** Long, a game time. */
    public static final String A = "a";
    public static final String X = "x";
    public static final String Y = "y";
    public static final String Z = "z";
    /** String: {@link #ANNONCE}, {@link #AU_SOL} or {@link #OUVERT}. */
    public static final String ETAT = "etat";
    /** Int: how many sides stand in the circle. */
    public static final String CAMPS = "camps";
    /** Boolean: the player's own side is one of them. */
    public static final String MOI = "moi";

    public static final String ANNONCE = "ANNONCE";
    public static final String AU_SOL = "AU_SOL";
    public static final String OUVERT = "OUVERT";

    private MatchKeys()
    {
    }
}
