package fr.kodistan.interregne.arena;

/**
 * How the arena adapts to the number of players (mod/docs/arenes-gameplay.md, 6), pure logic: alive with 3, readable
 * with 15, sized for 10. The events keep their period whatever the number: it is the arena's identity.
 */
public final class ArenaPace
{
    /** At this many players or fewer, an objective only moves between its 2 most central places. */
    public static final int FEW_PLAYERS = 4;
    /** From this many players on, a hill has 2 places active at once. */
    public static final int MANY_PLAYERS = 12;
    public static final double PEDESTAL_FACTOR_MIN = 0.7;
    public static final double PEDESTAL_FACTOR_MAX = 1.5;
    /** The reference number of players, at which the pedestals come back at their configured pace. */
    public static final int REFERENCE_PLAYERS = 10;

    private ArenaPace()
    {
    }

    /** Seconds to capture a hill with {@code players} in the arena: 4 + n, within {@code min} and {@code max}. */
    public static int captureSeconds(final int players, final int min, final int max)
    {
        final int low = Math.min(min, max);
        final int high = Math.max(min, max);
        return clamp(4 + Math.max(0, players), low, high);
    }

    /**
     * Factor on the pedestals' coming back: 10 / n within 0.7 and 1.5 (more players, more items). Nobody: the slowest.
     */
    public static double pedestalFactor(final int players)
    {
        if (players <= 0)
        {
            return PEDESTAL_FACTOR_MAX;
        }
        return Math.max(PEDESTAL_FACTOR_MIN, Math.min(PEDESTAL_FACTOR_MAX, (double) REFERENCE_PLAYERS / players));
    }

    /** A respawn delay in ticks once scaled by {@link #pedestalFactor}, never under one tick. */
    public static int pedestalTicks(final int baseTicks, final int players)
    {
        return Math.max(1, (int) Math.round(baseTicks * pedestalFactor(players)));
    }

    /** Whether the objective only moves between its 2 most central places (few players: the arena closes in). */
    public static boolean centralOnly(final int players)
    {
        return players <= FEW_PLAYERS;
    }

    /** How many places of a hill are active at once. */
    public static int activeHills(final int players)
    {
        return players >= MANY_PLAYERS ? 2 : 1;
    }

    private static int clamp(final int value, final int min, final int max)
    {
        return Math.max(min, Math.min(max, value));
    }
}
