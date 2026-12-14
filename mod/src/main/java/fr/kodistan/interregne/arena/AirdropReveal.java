package fr.kodistan.interregne.arena;

/**
 * The airdrop reveal's timeline (mod/docs/mode-pvp.md, 5.7), pure: one second in all, in ticks. The wheel starts at
 * {@link #START_SPEED} items a second and slows to a stop on the reward at {@link #LOCK_TICKS} (a quadratic ease-out:
 * the speed falls in a straight line to zero), then the reward bursts in its rarity's colour until {@link #TOTAL_TICKS},
 * when the screen closes and the player has the game back.
 */
public final class AirdropReveal
{
    /** The whole reveal: one second. */
    public static final int TOTAL_TICKS = 20;
    /** The wheel stops on the reward here. */
    public static final int LOCK_TICKS = 12;
    /** Items that pass before the reward. */
    public static final int SPIN_ITEMS = 8;
    /** The wheel's speed at the start, in items a second: twice the mean of an ease-out. */
    public static final double START_SPEED = 2.0 * SPIN_ITEMS / LOCK_TICKS * 20;

    private AirdropReveal()
    {
    }

    /** How many items have passed at this time, from 0 to {@link #SPIN_ITEMS}, still at the reward after the lock. */
    public static double offset(final double ticks)
    {
        if (ticks <= 0)
        {
            return 0;
        }
        if (ticks >= LOCK_TICKS)
        {
            return SPIN_ITEMS;
        }
        final double left = 1 - ticks / LOCK_TICKS;
        return SPIN_ITEMS * (1 - left * left);
    }

    public static boolean locked(final double ticks)
    {
        return ticks >= LOCK_TICKS;
    }

    /** The burst after the lock, 0 before it, then 0 to 1 until the end. */
    public static double burst(final double ticks)
    {
        if (ticks < LOCK_TICKS)
        {
            return 0;
        }
        return Math.min(1, (ticks - LOCK_TICKS) / (TOTAL_TICKS - LOCK_TICKS));
    }

    /** The reward's size: a pop over 1 at the lock, back to a little bigger than the others. */
    public static double rewardScale(final double ticks)
    {
        final double burst = burst(ticks);
        if (burst <= 0)
        {
            return 1;
        }
        // Up to 1.8 in the first quarter of the burst, then down to 1.4
        return burst < 0.25 ? 1 + 0.8 * burst / 0.25 : 1.8 - 0.4 * (burst - 0.25) / 0.75;
    }

    public static boolean over(final double ticks)
    {
        return ticks >= TOTAL_TICKS;
    }
}
