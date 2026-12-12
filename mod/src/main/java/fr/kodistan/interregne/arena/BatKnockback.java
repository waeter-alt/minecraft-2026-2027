package fr.kodistan.interregne.arena;

/**
 * The bat's numbers (mod/docs/mode-pvp.md, 5.5), with no game class so JUnit can check them: how charged a swing is,
 * how hard it throws, which way, and whether a target stands in front of the batter.
 */
public final class BatKnockback
{
    /** Freeze frame at the impact: 0.2 s. The server throws the victim once it is over. */
    public static final int FREEZE_TICKS = 4;
    /** Below this, a release is a twitch of the hand: nothing happens and the bat stays. */
    public static final double MIN_CHARGE = 0.1;
    /** How far the bat reaches, in blocks from the batter's eyes to the nearest point of the target. */
    public static final double REACH = 3.5;
    /** Half the opening of the cone in front of the batter: 60°, playable with the shoulder camera. */
    public static final double CONE_COS = 0.5;
    /** Upward part of the throw, as a share of its strength, plus a floor so even a weak hit lifts the victim. */
    public static final double LIFT_SHARE = 0.4;
    public static final double LIFT_MIN = 0.35;
    /** No throw faster than this (blocks per tick): a victim must not tunnel through the arena. */
    public static final double MAX_SPEED = 6.0;

    private BatKnockback()
    {
    }

    /** The charge of a swing held {@code useTicks}, from 0 to 1: the bow's curve, full after one second. */
    public static double charge(final int useTicks)
    {
        if (useTicks <= 0)
        {
            return 0;
        }
        final double seconds = useTicks / 20.0;
        return Math.min(1.0, (seconds * seconds + seconds * 2) / 3);
    }

    /** Share of the victim's life already lost, from 0 to 1. */
    public static double missing(final float health, final float maxHealth)
    {
        if (maxHealth <= 0)
        {
            return 0;
        }
        return clamp(1 - health / maxHealth, 0, 1);
    }

    /** The strength of the throw: {@code (base + factor × missing) × charge}, both shares held between 0 and 1. */
    public static double of(final double base, final double factor, final double missing, final double charge)
    {
        return Math.max(0, (base + factor * clamp(missing, 0, 1)) * clamp(charge, 0, 1));
    }

    /**
     * The victim's speed, in blocks per tick: along the batter's yaw, lifted, never above {@link #MAX_SPEED}.
     *
     * @return x, y, z
     */
    public static double[] launch(final float yawDegrees, final double strength)
    {
        final double yaw = Math.toRadians(yawDegrees);
        double x = -Math.sin(yaw) * strength;
        double y = LIFT_MIN + strength * LIFT_SHARE;
        double z = Math.cos(yaw) * strength;
        final double length = Math.sqrt(x * x + y * y + z * z);
        if (length > MAX_SPEED)
        {
            final double scale = MAX_SPEED / length;
            x *= scale;
            y *= scale;
            z *= scale;
        }
        return new double[] {x, y, z};
    }

    /**
     * Whether a target is in reach, in the cone in front of the batter. A target closer than half a block is always in
     * (pressed against the batter, its direction means nothing).
     *
     * @param dx   from the batter's eyes to the nearest point of the target
     * @param look the batter's look, a unit vector
     */
    public static boolean inCone(final double dx, final double dy, final double dz, final double lookX, final double lookY, final double lookZ)
    {
        final double distance = Math.sqrt(dx * dx + dy * dy + dz * dz);
        if (distance > REACH)
        {
            return false;
        }
        if (distance < 0.5)
        {
            return true;
        }
        return (dx * lookX + dy * lookY + dz * lookZ) / distance >= CONE_COS;
    }

    private static double clamp(final double value, final double min, final double max)
    {
        return Math.max(min, Math.min(max, value));
    }
}
