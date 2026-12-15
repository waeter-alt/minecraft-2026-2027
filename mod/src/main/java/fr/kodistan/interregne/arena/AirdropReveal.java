package fr.kodistan.interregne.arena;

/**
 * The airdrop reveal's timeline (mod/docs/arenes-retours-3/roue.md), pure: one second and a half in all, in ticks. The
 * band starts at {@link #START_SPEED} items a second and slows to a stop on the reward at {@link #LOCK_TICKS} (a
 * quadratic ease-out: the speed falls in a straight line to zero) while the tension rises, then the reward bursts in its
 * rarity's colour until {@link #TOTAL_TICKS}, when the screen closes and the player has the game back.
 */
public final class AirdropReveal
{
    /** The whole reveal: one second and a half. */
    public static final int TOTAL_TICKS = 30;
    /** The band stops on the reward here. */
    public static final int LOCK_TICKS = 20;
    /** Items that pass before the reward. */
    public static final int SPIN_ITEMS = 12;
    /** The band's speed at the start, in items a second: twice the mean of an ease-out. */
    public static final double START_SPEED = 2.0 * SPIN_ITEMS / LOCK_TICKS * 20;
    /** How long the lock shakes the band. */
    public static final int SHAKE_TICKS = 3;
    /** The reward's size at the top of its pop and once settled, against the others'. */
    public static final double PEAK_SCALE = 2.4;
    public static final double REST_SCALE = 2.0;
    private static final double SHAKE_AMPLITUDE = 3.5;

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

    /** The item under the marker at this time: each change of it is one tick of the wheel. */
    public static int centred(final double ticks)
    {
        return (int) Math.floor(offset(ticks) + 0.5);
    }

    public static boolean locked(final double ticks)
    {
        return ticks >= LOCK_TICKS;
    }

    /** From 0 to 1 until the lock, rising faster and faster: what the screen adds to make the wait felt. */
    public static double tension(final double ticks)
    {
        final double done = Math.max(0, Math.min(1, ticks / LOCK_TICKS));
        return done * done;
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

    /** The reward's size: a pop up to {@link #PEAK_SCALE} after the lock, back down to {@link #REST_SCALE}. */
    public static double rewardScale(final double ticks)
    {
        final double burst = burst(ticks);
        if (burst < 0.25)
        {
            return 1 + (PEAK_SCALE - 1) * burst / 0.25;
        }
        return burst < 0.5 ? PEAK_SCALE - (PEAK_SCALE - REST_SCALE) * (burst - 0.25) / 0.25 : REST_SCALE;
    }

    /** The band's sideways jolt at the lock, in GUI units, dying out over {@link #SHAKE_TICKS}. */
    public static double shake(final double ticks)
    {
        final double since = ticks - LOCK_TICKS;
        if (since < 0 || since >= SHAKE_TICKS)
        {
            return 0;
        }
        return SHAKE_AMPLITUDE * (1 - since / SHAKE_TICKS) * Math.cos(since * 4.5);
    }

    public static boolean over(final double ticks)
    {
        return ticks >= TOTAL_TICKS;
    }
}
