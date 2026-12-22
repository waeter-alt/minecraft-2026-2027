package fr.kodistan.interregne.arena;

/**
 * The arc of a launchpad (mod/docs/arenes-gameplay.md, 3.3): the starting speed that takes a player from where they
 * stand to a landing point, peaking a given height above the higher of the two, with a player's physics in the air as
 * {@code LivingEntity.travel} has it in 1.21.1. Each tick: the move by the current speed first, then
 * {@code vy = (vy - 0.08) * 0.98} and {@code vx, vz *= f}, where {@code f} is 0.91 in the air and
 * {@code friction * 0.91} on the tick the player still stood on the ground (the first one: the {@code onGround} test
 * comes before the move). That friction is not the pad's: {@code LivingEntity.travel} takes the block of
 * {@code getBlockPosBelowThatAffectsMyMovement()}, half a block under the feet, so under a low pad the block beneath
 * it (ice keeps 0.98 of the speed, and the jump lands half as far again). The caller reads it from the level. The push
 * of the keys in the air (0.02 a tick) is left out: it only lengthens the jump a little, and the landing is a zone of
 * about 1.5 blocks.
 * <p>
 * Pure arithmetic on doubles, no game class: tested in JUnit against a simulation of its own.
 */
public final class LaunchArc
{
    /** {@code LivingEntity.getEffectiveGravity} of a player without effects (the gravity attribute's default). */
    public static final double GRAVITY = 0.08;
    /** The vertical drag of {@code LivingEntity.travel}, on the ground or in the air. */
    public static final double DRAG_VERTICAL = 0.98;
    /** The horizontal drag of {@code LivingEntity.travel} in the air (not 0.98: with that, a player would land at ~40 %). */
    public static final double DRAG_AIR = 0.91;
    /** The friction of an ordinary block ({@code BlockBehaviour.Properties} default). */
    public static final double BLOCK_FRICTION = 0.6;
    /** A speed component sent to a client is clamped there ({@code ClientboundSetEntityMotionPacket}). */
    public static final double MAX_SPEED = 3.9;
    /** No arc is followed further than this. */
    public static final int MAX_TICKS = 400;
    /** Lowest apex taken: with none, a jump to a higher point would only graze it. */
    public static final double MIN_APEX = 0.5;

    private LaunchArc()
    {
    }

    /**
     * The launch.
     *
     * @param vx     the starting speed along x, in blocks a tick (vy, vz likewise)
     * @param ticks   how long until the feet come down to the landing's height (fractional)
     * @param peakY    the highest point of the feet
     * @param capped   whether a component had to be cut to {@link #MAX_SPEED}: the arc then falls short
     * @param friction the friction of the block that slows the first tick, as given to {@link #solve}
     */
    public record Solution(double vx, double vy, double vz, double ticks, double peakY, boolean capped, double friction)
    {
    }

    /**
     * The speed to give a player standing at (sx, sy, sz) for their feet to come down at (tx, ty, tz).
     *
     * @param apex     height of the peak above the higher of the two ends, at least {@link #MIN_APEX}
     * @param friction friction of the block under the start that affects the movement ({@link #BLOCK_FRICTION} for an
     *                 ordinary one)
     */
    public static Solution solve(final double sx, final double sy, final double sz, final double tx, final double ty, final double tz,
      final double apex, final double friction)
    {
        final double peak = Math.max(sy, ty) + Math.max(MIN_APEX, apex);
        // The rise only depends on vy: the peak grows with it, so a bisection finds it
        double low = 0;
        double high = MAX_SPEED;
        for (int i = 0; i < 60; i++)
        {
            final double mid = (low + high) / 2;
            if (sy + rise(mid) < peak)
            {
                low = mid;
            }
            else
            {
                high = mid;
            }
        }
        double vy = high;
        boolean capped = sy + rise(vy) < peak - 1e-6;
        final double ticks = descentTicks(vy, ty - sy);
        final double dx = tx - sx;
        final double dz = tz - sz;
        final double distance = Math.sqrt(dx * dx + dz * dz);
        double speed = distance < 1e-9 ? 0 : distance / horizontalFactor(ticks, firstDrag(friction));
        double vx = distance < 1e-9 ? 0 : dx / distance * speed;
        double vz = distance < 1e-9 ? 0 : dz / distance * speed;
        if (Math.abs(vx) > MAX_SPEED || Math.abs(vz) > MAX_SPEED)
        {
            final double cut = MAX_SPEED / Math.max(Math.abs(vx), Math.abs(vz));
            vx *= cut;
            vz *= cut;
            capped = true;
        }
        return new Solution(vx, vy, vz, ticks, sy + rise(vy), capped, friction);
    }

    /** The horizontal drag of the first tick, taken while the player still stands on a block of this friction. */
    public static double firstDrag(final double friction)
    {
        return friction * DRAG_AIR;
    }

    /** How high the feet go above the start with this vertical speed. */
    public static double rise(final double vy)
    {
        double y = 0;
        double speed = vy;
        double best = 0;
        for (int tick = 0; tick < MAX_TICKS && speed > 0; tick++)
        {
            y += speed;
            speed = (speed - GRAVITY) * DRAG_VERTICAL;
            best = Math.max(best, y);
        }
        return best;
    }

    /** Height of the feet above the start after {@code ticks} whole ticks. */
    public static double heightAfter(final double vy, final int ticks)
    {
        double y = 0;
        double speed = vy;
        for (int tick = 0; tick < ticks; tick++)
        {
            y += speed;
            speed = (speed - GRAVITY) * DRAG_VERTICAL;
        }
        return y;
    }

    /**
     * When the feet, going up then down, come back to {@code drop} below (negative) or above the start, as a fraction
     * of ticks between the two ticks around the crossing; {@link #MAX_TICKS} if never.
     */
    public static double descentTicks(final double vy, final double drop)
    {
        double y = 0;
        double speed = vy;
        boolean peaked = vy <= 0;
        for (int tick = 0; tick < MAX_TICKS; tick++)
        {
            final double next = y + speed;
            if (speed <= 0)
            {
                peaked = true;
            }
            if (peaked && next <= drop)
            {
                final double fall = y - next;
                return tick + (fall <= 0 ? 1 : Math.min(1, Math.max(0, (y - drop) / fall)));
            }
            y = next;
            speed = (speed - GRAVITY) * DRAG_VERTICAL;
        }
        return MAX_TICKS;
    }

    /**
     * The distance a horizontal speed of 1 covers in {@code ticks} (fractional: straight between two ticks).
     *
     * @param firstDrag the drag of the first tick: {@link #firstDrag} on the ground, {@link #DRAG_AIR} already in the air
     */
    public static double horizontalFactor(final double ticks, final double firstDrag)
    {
        final int whole = (int) Math.floor(Math.min(ticks, MAX_TICKS));
        double distance = 0;
        double speed = 1;
        for (int tick = 0; tick < whole; tick++)
        {
            distance += speed;
            speed *= tick == 0 ? firstDrag : DRAG_AIR;
        }
        return distance + speed * (Math.min(ticks, MAX_TICKS) - whole);
    }

    /** The farthest a horizontal speed {@code v} goes, never landing: v (1 + firstDrag / (1 - 0.91)), v / (1 - 0.91) in the air. */
    public static double distanceLimit(final double v, final double firstDrag)
    {
        return v * (1 + firstDrag / (1 - DRAG_AIR));
    }

    /**
     * The feet's positions tick by tick, from the start (index 0) to the landing tick, for the verifier's check of a
     * free sky along the arc.
     */
    public static double[][] path(final double sx, final double sy, final double sz, final Solution solution)
    {
        final int ticks = (int) Math.ceil(Math.min(solution.ticks(), MAX_TICKS));
        final double[][] points = new double[ticks + 1][];
        double x = sx;
        double y = sy;
        double z = sz;
        double vx = solution.vx();
        double vy = solution.vy();
        double vz = solution.vz();
        points[0] = new double[] {x, y, z};
        for (int tick = 0; tick < ticks; tick++)
        {
            x += vx;
            y += vy;
            z += vz;
            points[tick + 1] = new double[] {x, y, z};
            vy = (vy - GRAVITY) * DRAG_VERTICAL;
            final double drag = tick == 0 ? firstDrag(solution.friction()) : DRAG_AIR;
            vx *= drag;
            vz *= drag;
        }
        return points;
    }
}
