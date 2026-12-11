package fr.kodistan.interregne.region;

/**
 * Every figure of La récolte, the Dépôt régional's collecting mini-game, in one place.
 * NON VALIDÉ par Duncan (2026-12-04): proposals taken from the playable mock-up (mod/docs/maquette-caisses.html) and
 * from the mine's Les filons, to be balanced later.
 */
public final class DepotTuning
{
    /**
     * Length of a game, seconds (the mock-up's).
     */
    public static final int GAME_SECONDS = 10;

    /**
     * Countdown before the first resource falls, seconds (the mock-up's).
     */
    public static final double READY_SECONDS = 0.9;

    /**
     * NOT VALIDATED. Bonus percent per resource caught.
     */
    public static final int BONUS_PER_CATCH = 1;

    /**
     * NOT VALIDATED. Most bonus percent a game gives, however many resources are caught.
     */
    public static final int BONUS_MAX = 40;

    /**
     * Resources falling per second at the start and at the end of a game (the mock-up's); the client game reads them here.
     */
    public static final int RATE0 = 4;
    public static final int RATE1 = 8;

    /**
     * Falling speed in pixels per second at the start and at the end of a game (the mock-up's).
     */
    public static final int FALL0 = 70;
    public static final int FALL1 = 140;

    /**
     * Most catches the server believes in for one game: every resource that can fall (the rate grows linearly from
     * {@link #RATE0} to {@link #RATE1}, so its integral over the game), plus the one spawned at t = 0. Computed, so that it
     * follows the rate if the rate changes. A higher report is brought down to this.
     */
    public static final int MAX_PLAUSIBLE_CATCHES = (int) Math.ceil((RATE0 + RATE1) / 2.0 * GAME_SECONDS) + 1;

    /**
     * Shortest time (ms) between a game's start and cashing with its bonus: the game itself; the countdown is the
     * network's slack, as in the mine.
     */
    public static final long GAME_MIN_MS = GAME_SECONDS * 1000L;

    /**
     * NOT VALIDATED. Longest time (ms) a game's score stays good for cashing: past it, play again.
     */
    public static final long GAME_MAX_MS = 120_000L;

    /**
     * Blocks from the Dépôt within which one may cash: 0 = from anywhere (in the colony's dimension), as for the mine.
     */
    public static final int COLLECT_REACH = 0;

    /**
     * NOT VALIDATED. Whether members may cash while an assault runs on their colony. Off, as for the mine: otherwise
     * they would empty the reserve the moment the assault is announced.
     */
    public static final boolean CASH_DURING_ASSAULT = false;

    /**
     * NOT VALIDATED. Share of the reserve the attacker takes when the Dépôt falls.
     */
    public static final int PILLAGE_PERCENT = 100;

    /**
     * Fractions of a crate are carried over in thousandths, like the mine's stock.
     */
    public static final int MILLI = 1000;

    private DepotTuning()
    {
    }

    /**
     * The bonus percent of a game with this many catches: {@link #BONUS_PER_CATCH} each, at most {@link #BONUS_MAX}.
     */
    public static int bonusPercent(final int catches)
    {
        return Math.max(0, Math.min(BONUS_MAX, catches * BONUS_PER_CATCH));
    }
}
