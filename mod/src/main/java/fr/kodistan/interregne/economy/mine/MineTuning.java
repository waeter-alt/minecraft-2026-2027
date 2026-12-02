package fr.kodistan.interregne.economy.mine;

/**
 * Every figure of the Mine à couronnes in one place.
 * <p>
 * NOT VALIDATED by Duncan (2026-12-02): the production and stock cap per level, who may collect, from how far, what
 * a colony without a bank gets, and how much an assault takes. They are first guesses to playtest, grouped here to be changed in one go.
 */
public final class MineTuning
{
    public static final int MAX_LEVEL = 5;

    /**
     * NOT VALIDATED. Couronnes produced per hour by a staffed mine at each level (index 0 = level 1), before the workers'
     * hunger and sickness slow it down.
     */
    static final int[] RATE_PER_HOUR = {100, 200, 350, 550, 800};

    /**
     * NOT VALIDATED. Most Couronnes a mine holds at each level: once full it stops until someone collects
     * (8 to 15 hours of production).
     */
    static final long[] STOCK_CAP = {800, 2_000, 4_000, 7_000, 12_000};

    /**
     * NOT VALIDATED. With no Banque régionale built, the treasury takes nothing from the mine (the gold stays in it), rather
     * than the level 1 capacity the treasury reports for a colony without a bank.
     */
    static final boolean NEEDS_BANK = true;

    /**
     * NOT VALIDATED. How far (blocks) a player may stand from the mine to collect; 0 = anywhere, e.g. from the colony hub:
     * the gold goes to the treasury, nobody carries it.
     */
    static final int COLLECT_REACH = 0;

    /**
     * NOT VALIDATED. Share (percent) of the uncollected gold an assault takes when the mine falls, paid to the attacker's
     * treasury on top of the building's flat loot and outside the per-assault loot cap (Config.WAR_LOOT_PER_ASSAULT): the
     * player who never collects is the one who loses. Only when the mine falls, not blow by blow.
     */
    public static final int PILLAGE_PERCENT = 100;

    /**
     * NOT VALIDATED. Whether members may collect while an assault runs on their colony. Off: since they collect from anywhere
     * ({@link #COLLECT_REACH}), they would otherwise empty the mine the moment the assault is announced and nothing would be
     * left to pillage.
     */
    public static final boolean COLLECT_DURING_ASSAULT = false;

    // --- Les filons (the collecting mini-game). It never takes gold away: it only adds a bonus on top of what is collected ---

    /**
     * NOT VALIDATED (the prototype's proposal). Bonus percent per nugget broken in a game of Les filons.
     */
    public static final int BONUS_PER_HIT = 1;

    /**
     * NOT VALIDATED (the prototype's proposal). Most bonus percent a game gives, however many nuggets.
     */
    public static final int BONUS_MAX = 40;

    /**
     * Length of a game, seconds (Gridshot style, decided).
     */
    public static final int GAME_SECONDS = 10;

    /**
     * NOT VALIDATED. Most nuggets the server believes a player can break in one game (6 a second): the client reports its
     * score, so a higher one is brought down to this. With the cap above it changes nothing today; it bounds a cheat if the
     * bonus formula changes.
     */
    public static final int MAX_PLAUSIBLE_HITS = 60;

    /**
     * Shortest time (ms) the server accepts between a game's start and collecting with its bonus: the game lasts
     * {@link #GAME_SECONDS} after a 0.9 s countdown, minus some slack for the network.
     */
    public static final long GAME_MIN_MS = GAME_SECONDS * 1000L;

    /**
     * NOT VALIDATED. Longest time (ms) a game's score stays good for collecting: past it, play again.
     */
    public static final long GAME_MAX_MS = 120_000L;

    /**
     * The bonus percent of a game with this many nuggets: {@link #BONUS_PER_HIT} each, at most {@link #BONUS_MAX}.
     */
    public static int bonusPercent(final int hits)
    {
        return Math.max(0, Math.min(BONUS_MAX, hits * BONUS_PER_HIT));
    }

    /**
     * How often the mine adds its production, in server ticks (5 s): often enough for the gauge to move while one looks.
     */
    static final int TICK_INTERVAL = 100;

    /**
     * The stock is kept in thousandths of a Couronne, so that a slowed-down mine still adds its fractions.
     */
    public static final long MILLI = 1000;

    private MineTuning()
    {
    }

    public static int ratePerHour(final int level)
    {
        return level < 1 ? 0 : RATE_PER_HOUR[Math.min(level, MAX_LEVEL) - 1];
    }

    public static long stockCap(final int level)
    {
        return level < 1 ? 0 : STOCK_CAP[Math.min(level, MAX_LEVEL) - 1];
    }
}
