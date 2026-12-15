package fr.kodistan.interregne.arena.giant;

/**
 * The giant's numbers (Rage turned into a playable giant, docs/oneshot/arenes-geant-conception.md section 6), with no
 * game class so JUnit can check them. Values marked "default" are not in the brief; each is reported to Duncan as a
 * question. Four of them are server settings ({@code Config}, read through {@code ArenaGiant}): the sweep's reach, the
 * hammer's range, its charge time and the giant's speed while charging; the constants here are their defaults.
 */
public final class GiantNumbers
{
    /** How hard the hammer was charged, which sets its damage and what it does to the victim. */
    public enum Tier
    {
        WHITE, YELLOW, RED
    }

    /** From this charge the hammer is yellow (same as the bat gauge); at 1 it is red. */
    public static final double YELLOW_FROM = 0.5;
    public static final double FULL = 1.0;

    /** Hammer damage in health points (2 = one heart), before armour like every weapon of the mod. */
    public static final float SLAM_DAMAGE_WHITE = 2;
    public static final float SLAM_DAMAGE_YELLOW_MIN = 2;
    public static final float SLAM_DAMAGE_YELLOW_MAX = 4;
    public static final float SLAM_DAMAGE_RED = 6;

    public static final int STUN_TICKS_WHITE = 20;
    public static final int STUN_TICKS_YELLOW_MIN = 30;
    public static final int STUN_TICKS_YELLOW_MAX = 40;
    public static final int STUN_TICKS_RED = 60;

    /** Speed factors of the stun. Yellow = white is a default (the brief only says "slowed"). Red lies down: no move. */
    public static final double SLOW_WHITE = 0.3;
    public static final double SLOW_YELLOW = 0.3;
    public static final double SLOW_RED = 0;

    /**
     * How long the hammer takes to reach a full charge, by default (config {@code giantSlamChargeSeconds}): 5 s, Duncan
     * 2026-12-14 ("le chargement doit prendre 5 secondes pour arriver au maximum"). The charge grows evenly over it,
     * so white until 2.5 s, yellow from 2.5 s, red at 5 s.
     */
    public static final double CHARGE_SECONDS = 5.0;
    /** Under this charge (0.5 s of the 5) the hammer does nothing: a twitch of the hand is not a blow. */
    public static final double MIN_CHARGE = 0.1;
    /** The giant's speed while charging, by default (config {@code giantChargeSpeed}): "très très ralenti", a tenth. */
    public static final double CHARGE_SPEED_FACTOR = 0.1;

    /**
     * The hammer's reach in front of the giant, by default (config {@code giantSlamRange}): "au moins 20 blocs" (Duncan,
     * 2026-12-14). The zone is a wedge: {@link #SLAM_START_HALF_WIDTH} each side at the giant's feet (its own width at the
     * Rage's size, and a little), widening by {@link #SLAM_HALF_ANGLE_DEG} each side, so about 8.6 blocks wide at 20.
     */
    public static final double SLAM_RANGE = 20;
    public static final double SLAM_START_HALF_WIDTH = 1.5;
    public static final double SLAM_HALF_ANGLE_DEG = 8;
    /** Default: a target whose feet are higher than this above the giant's feet jumped over the wave. */
    public static final double SLAM_HEIGHT = 1.5;
    /** The wave follows the ground down slopes and steps this far under the giant's feet (as its blocks do, GiantWaveFx). */
    public static final double SLAM_BELOW = 2.5;

    /** The giant's breath after the hammer: nothing else for 1 s, and slow. The speed factor is a default. */
    public static final int BREATH_TICKS = 20;
    public static final double BREATH_SPEED_FACTOR = 0.4;

    /** Default: the brief gives no damage for a bare-handed giant; 5 x the Rage's 1.2 = 6 points. */
    public static final float SWEEP_BASE_DAMAGE = 5;
    /**
     * The sweep's reach, by default (config {@code giantSweepReach}): 7 blocks, where the fist of the stretched arm ends
     * in the animation at the Rage's size (Duncan 2026-12-14: "plus de distance"; it was 4).
     */
    public static final double SWEEP_REACH = 7.0;
    public static final double SWEEP_HALF_ANGLE_DEG = 70;
    /** The sweep zone goes down to this far under the giant's feet, so a victim lying on the ground is hit. */
    public static final double SWEEP_BELOW = 0.5;
    /** Stronger than the bat's tap (0.6 / 0.4). */
    public static final double SWEEP_PUSH_SPEED = 0.9;
    public static final double SWEEP_PUSH_LIFT = 0.45;
    /** The length of the animation, 0.7 s: a slow, heavy swing (it was 0.6 s). */
    public static final int SWEEP_COOLDOWN_TICKS = 14;

    /**
     * The block wave moves at this speed (blocks per tick): 20 blocks in under a second. The server hurts each target when
     * the wave reaches it, so what is seen and what hits go together. It rises to a height set by the tier. Under about
     * half a block a lifted copy of a floor block reads as the floor itself, seen from above: the wave did not show.
     */
    public static final double WAVE_SPEED = 1.2;
    public static final double WAVE_HEIGHT_WHITE = 0.5;
    public static final double WAVE_HEIGHT_YELLOW = 0.8;
    public static final double WAVE_HEIGHT_RED = 1.2;

    public static final int SIDE_RIGHT = 0;
    public static final int SIDE_LEFT = 1;

    private GiantNumbers()
    {
    }

    /**
     * The charge of a hammer held {@code ticks}, from 0 to 1, even over {@code fullTicks}. Not the bat's curve (full in
     * one second, quick at the start): a 5 s charge on it would be yellow after one second.
     */
    public static double charge(final int ticks, final int fullTicks)
    {
        if (ticks <= 0)
        {
            return 0;
        }
        return Math.min(1.0, ticks / (double) Math.max(1, fullTicks));
    }

    /** White under {@link #YELLOW_FROM}, yellow from it up to but not including a full charge, red at full charge. */
    public static Tier tier(final double charge)
    {
        if (charge >= FULL)
        {
            return Tier.RED;
        }
        return charge >= YELLOW_FROM ? Tier.YELLOW : Tier.WHITE;
    }

    /** Share of the yellow band covered by this charge, from 0 (at 0.5) to 1 (at a full charge). */
    private static double yellowShare(final double charge)
    {
        return Math.max(0, Math.min(1, (charge - YELLOW_FROM) / (FULL - YELLOW_FROM)));
    }

    /** Hammer damage: 2 white, 2 to 4 across the yellow band, 6 red. */
    public static float slamDamage(final double charge)
    {
        return switch (tier(charge))
        {
            case WHITE -> SLAM_DAMAGE_WHITE;
            case YELLOW -> (float) (SLAM_DAMAGE_YELLOW_MIN + (SLAM_DAMAGE_YELLOW_MAX - SLAM_DAMAGE_YELLOW_MIN) * yellowShare(charge));
            case RED -> SLAM_DAMAGE_RED;
        };
    }

    /** Stun length in ticks: 20 white, 30 to 40 across the yellow band, 60 red. */
    public static int stunTicks(final double charge)
    {
        return switch (tier(charge))
        {
            case WHITE -> STUN_TICKS_WHITE;
            case YELLOW -> (int) Math.round(STUN_TICKS_YELLOW_MIN + (STUN_TICKS_YELLOW_MAX - STUN_TICKS_YELLOW_MIN) * yellowShare(charge));
            case RED -> STUN_TICKS_RED;
        };
    }

    public static double slowFactor(final Tier tier)
    {
        return switch (tier)
        {
            case WHITE -> SLOW_WHITE;
            case YELLOW -> SLOW_YELLOW;
            case RED -> SLOW_RED;
        };
    }

    /** Only a red hammer knocks the victim to the ground. */
    public static boolean lying(final Tier tier)
    {
        return tier == Tier.RED;
    }

    public static double waveHeight(final Tier tier)
    {
        return switch (tier)
        {
            case WHITE -> WAVE_HEIGHT_WHITE;
            case YELLOW -> WAVE_HEIGHT_YELLOW;
            case RED -> WAVE_HEIGHT_RED;
        };
    }

    /**
     * How far ahead of the giant a point is, along its yaw (negative behind).
     *
     * @param dx     from the giant's feet to the point
     * @param yawDeg the giant's yaw (Minecraft: 0 looks along +z)
     */
    public static double forward(final double dx, final double dz, final float yawDeg)
    {
        final double yaw = Math.toRadians(yawDeg);
        return dx * -Math.sin(yaw) + dz * Math.cos(yaw);
    }

    /**
     * Whether a point is in the hammer's wedge, seen from above: ahead of the giant, no further than {@code range}, and
     * no further to the side than the wedge's half width there.
     *
     * @param dx     from the giant's feet to the nearest point of the target's box
     * @param yawDeg the giant's yaw (Minecraft: 0 looks along +z)
     */
    public static boolean inSlamZone(final double dx, final double dz, final float yawDeg, final double range)
    {
        final double ahead = forward(dx, dz, yawDeg);
        if (ahead < 0 || ahead > range)
        {
            return false;
        }
        final double yaw = Math.toRadians(yawDeg);
        final double side = Math.abs(dx * Math.cos(yaw) + dz * Math.sin(yaw));
        return side <= SLAM_START_HALF_WIDTH + ahead * Math.tan(Math.toRadians(SLAM_HALF_ANGLE_DEG));
    }

    /**
     * Whether a target is in the sweep: an arc in front of the giant (yaw only, pitch does not matter), reaching from
     * {@link #SWEEP_BELOW} under the giant's feet to the top of its head. {@code dy} is kept for callers but unused: the
     * height test reads the boxes' own bounds.
     *
     * @param dx,dz  from the giant's feet to the nearest point of the target's box
     */
    public static boolean inSweep(final double dx, final double dy, final double dz, final float yawDeg,
                                  final double victimMinY, final double victimMaxY, final double giantFeetY, final double giantTopY,
                                  final double reach)
    {
        if (victimMaxY < giantFeetY - SWEEP_BELOW || victimMinY > giantTopY)
        {
            return false;
        }
        return inArc(dx, dz, yawDeg, reach, SWEEP_HALF_ANGLE_DEG);
    }

    private static boolean inArc(final double dx, final double dz, final float yawDeg, final double range, final double halfAngleDeg)
    {
        final double distance = Math.sqrt(dx * dx + dz * dz);
        if (distance > range)
        {
            return false;
        }
        if (distance < 1.0e-6)
        {
            return true;
        }
        final double yaw = Math.toRadians(yawDeg);
        final double dot = (dx * -Math.sin(yaw) + dz * Math.cos(yaw)) / distance;
        return dot >= Math.cos(Math.toRadians(halfAngleDeg));
    }

    /** The victim's speed after a sweep, along the giant's yaw: x, y, z. */
    public static double[] sweepPush(final float yawDeg)
    {
        final double yaw = Math.toRadians(yawDeg);
        return new double[] {-Math.sin(yaw) * SWEEP_PUSH_SPEED, SWEEP_PUSH_LIFT, Math.cos(yaw) * SWEEP_PUSH_SPEED};
    }

    /** The side of the next sweep: right first (from -1, or anything unknown), then they alternate. */
    public static int nextSide(final int previous)
    {
        return previous == SIDE_RIGHT ? SIDE_LEFT : SIDE_RIGHT;
    }
}
