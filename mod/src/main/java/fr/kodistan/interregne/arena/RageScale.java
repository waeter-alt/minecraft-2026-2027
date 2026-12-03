package fr.kodistan.interregne.arena;

/**
 * How tall a raging player may grow (mod/docs/mode-pvp.md, 5.4), pure: up to the Rage's size, never taller than the
 * free height above them, never below their normal size (where they stand, they fit). Corridors of 2 to 3 blocks in
 * the closed arenas would otherwise choke a 2.7-block player or keep them stuck.
 */
public final class RageScale
{
    /** Kept between the head and the ceiling, so that a bob of the step never touches it. */
    public static final double MARGIN = 0.05;
    /** Growth per tick: the full size is reached in one second. */
    public static final int GROWTH_TICKS = 20;

    private RageScale()
    {
    }

    /**
     * @param desired    the Rage's size (1.5)
     * @param freeHeight blocks free above the feet
     * @param baseHeight the player's height at size 1
     * @return the size to aim for
     */
    public static double target(final double desired, final double freeHeight, final double baseHeight)
    {
        if (desired <= 1 || baseHeight <= 0)
        {
            return 1;
        }
        final double fits = (freeHeight - MARGIN) / baseHeight;
        return Math.max(1, Math.min(desired, fits));
    }

    /**
     * One tick's step from the current size towards the target: up by a twentieth of the way to the full size, down at
     * once (a ceiling lower than the head must not wait).
     */
    public static double step(final double current, final double target, final double desired)
    {
        if (target <= current)
        {
            return target;
        }
        final double perTick = Math.max(0.01, (desired - 1) / GROWTH_TICKS);
        final double next = current + perTick;
        return next >= target - 1e-9 ? target : next;
    }
}
