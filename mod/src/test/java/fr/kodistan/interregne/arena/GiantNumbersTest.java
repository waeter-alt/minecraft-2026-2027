package fr.kodistan.interregne.arena;

import fr.kodistan.interregne.arena.giant.GiantNumbers;
import fr.kodistan.interregne.arena.giant.GiantNumbers.Tier;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** The giant's hammer and sweep numbers (arenes-geant, section 6 of the design). */
class GiantNumbersTest
{
    /** Direction of a yaw (Minecraft: 0 looks along +z) at a distance, rotated by an offset angle. */
    private static double[] at(final double yawDeg, final double offsetDeg, final double distance)
    {
        final double a = Math.toRadians(yawDeg + offsetDeg);
        return new double[] {-Math.sin(a) * distance, Math.cos(a) * distance};
    }

    @Test
    void tierBounds()
    {
        assertEquals(Tier.WHITE, GiantNumbers.tier(0.0));
        assertEquals(Tier.WHITE, GiantNumbers.tier(0.49));
        assertEquals(Tier.YELLOW, GiantNumbers.tier(0.5));
        assertEquals(Tier.YELLOW, GiantNumbers.tier(0.999));
        assertEquals(Tier.RED, GiantNumbers.tier(1.0));
    }

    @Test
    void damageInterpolates()
    {
        assertEquals(2f, GiantNumbers.slamDamage(0.1), 1e-6);
        assertEquals(2f, GiantNumbers.slamDamage(0.49), 1e-6);
        assertEquals(2f, GiantNumbers.slamDamage(0.5), 1e-6);
        assertEquals(3f, GiantNumbers.slamDamage(0.75), 1e-6);
        assertEquals(4f, GiantNumbers.slamDamage(0.999), 0.01);
        assertEquals(6f, GiantNumbers.slamDamage(1.0), 1e-6);
    }

    @Test
    void stunInterpolates()
    {
        assertEquals(20, GiantNumbers.stunTicks(0.3));
        assertEquals(30, GiantNumbers.stunTicks(0.5));
        assertEquals(35, GiantNumbers.stunTicks(0.75));
        assertEquals(40, GiantNumbers.stunTicks(0.999));
        assertEquals(60, GiantNumbers.stunTicks(1.0));
    }

    @Test
    void slowAndLying()
    {
        assertEquals(0.3, GiantNumbers.slowFactor(Tier.WHITE));
        assertEquals(0.3, GiantNumbers.slowFactor(Tier.YELLOW));
        assertEquals(0.0, GiantNumbers.slowFactor(Tier.RED));
        assertFalse(GiantNumbers.lying(Tier.WHITE));
        assertFalse(GiantNumbers.lying(Tier.YELLOW));
        assertTrue(GiantNumbers.lying(Tier.RED));
    }

    @Test
    void chargeTakesFiveSecondsEvenly()
    {
        final int full = (int) (GiantNumbers.CHARGE_SECONDS * 20);
        assertEquals(100, full);
        assertEquals(0, GiantNumbers.charge(0, full), 1e-9);
        assertTrue(GiantNumbers.charge(9, full) < GiantNumbers.MIN_CHARGE, "under half a second: no blow");
        assertTrue(GiantNumbers.charge(10, full) >= GiantNumbers.MIN_CHARGE);
        assertEquals(Tier.WHITE, GiantNumbers.tier(GiantNumbers.charge(49, full)), "white until 2.5 s");
        assertEquals(Tier.YELLOW, GiantNumbers.tier(GiantNumbers.charge(50, full)), "yellow from 2.5 s");
        assertEquals(Tier.YELLOW, GiantNumbers.tier(GiantNumbers.charge(99, full)), "still yellow just before 5 s");
        assertEquals(Tier.RED, GiantNumbers.tier(GiantNumbers.charge(100, full)), "red at 5 s");
        assertEquals(1, GiantNumbers.charge(10_000, full), 1e-9);
        assertTrue(GiantNumbers.CHARGE_SPEED_FACTOR <= 0.15, "very very slow while charging");
    }

    @Test
    void slamZoneGoesTwentyBlocksAhead()
    {
        final double range = GiantNumbers.SLAM_RANGE;
        assertTrue(range >= 20);
        for (final float yaw : new float[] {0f, 90f, -135f, 37f})
        {
            double[] p = at(yaw, 0, 19.9);
            assertTrue(GiantNumbers.inSlamZone(p[0], p[1], yaw, range), "19.9 blocks ahead, yaw " + yaw);
            p = at(yaw, 0, 20.5);
            assertFalse(GiantNumbers.inSlamZone(p[0], p[1], yaw, range), "beyond 20 blocks, yaw " + yaw);
            p = at(yaw, 0, 1);
            assertTrue(GiantNumbers.inSlamZone(p[0], p[1], yaw, range), "at the giant's feet");
            p = at(yaw, 180, 2);
            assertFalse(GiantNumbers.inSlamZone(p[0], p[1], yaw, range), "behind");
            // The wedge: 1.5 to each side at the feet, a little more than 4 at 20 blocks
            final double rad = Math.toRadians(yaw);
            final double[] ahead = {-Math.sin(rad), Math.cos(rad)};
            final double[] right = {-Math.cos(rad), -Math.sin(rad)};
            assertTrue(GiantNumbers.inSlamZone(ahead[0] * 0.5 + right[0] * 1.4, ahead[1] * 0.5 + right[1] * 1.4, yaw, range));
            assertFalse(GiantNumbers.inSlamZone(ahead[0] * 0.5 + right[0] * 1.8, ahead[1] * 0.5 + right[1] * 1.8, yaw, range));
            assertTrue(GiantNumbers.inSlamZone(ahead[0] * 19 - right[0] * 4, ahead[1] * 19 - right[1] * 4, yaw, range));
            assertFalse(GiantNumbers.inSlamZone(ahead[0] * 19 - right[0] * 5, ahead[1] * 19 - right[1] * 5, yaw, range));
            assertEquals(12, GiantNumbers.forward(ahead[0] * 12 + right[0] * 3, ahead[1] * 12 + right[1] * 3, yaw), 1e-9);
        }
    }

    @Test
    void sweepZoneReachesALyingVictim()
    {
        // giant at feet 0, top 3; a lying victim's box is 0 to 0.6 high, on the ground, 2 blocks ahead
        double[] p = at(0, 0, 2);
        assertTrue(GiantNumbers.inSweep(p[0], 0, p[1], 0f, 0, 0.6, 0, 3, GiantNumbers.SWEEP_REACH));
        // standing victim also
        assertTrue(GiantNumbers.inSweep(p[0], 0, p[1], 0f, 0, 1.8, 0, 3, GiantNumbers.SWEEP_REACH));
        // 60 degrees to the side is in, 80 is out
        p = at(0, 60, 2);
        assertTrue(GiantNumbers.inSweep(p[0], 0, p[1], 0f, 0, 1.8, 0, 3, GiantNumbers.SWEEP_REACH));
        p = at(0, 80, 2);
        assertFalse(GiantNumbers.inSweep(p[0], 0, p[1], 0f, 0, 1.8, 0, 3, GiantNumbers.SWEEP_REACH));
        // behind and out of reach
        p = at(0, 180, 2);
        assertFalse(GiantNumbers.inSweep(p[0], 0, p[1], 0f, 0, 1.8, 0, 3, GiantNumbers.SWEEP_REACH));
        p = at(0, 0, 7.5);
        assertFalse(GiantNumbers.inSweep(p[0], 0, p[1], 0f, 0, 1.8, 0, 3, GiantNumbers.SWEEP_REACH));
        p = at(0, 0, 6.9);
        assertTrue(GiantNumbers.inSweep(p[0], 0, p[1], 0f, 0, 1.8, 0, 3, GiantNumbers.SWEEP_REACH), "the stretched arm goes 7 blocks");
        // far above the head or far under the ground
        p = at(0, 0, 2);
        assertFalse(GiantNumbers.inSweep(p[0], 0, p[1], 0f, 3.5, 5.3, 0, 3, GiantNumbers.SWEEP_REACH));
        assertFalse(GiantNumbers.inSweep(p[0], 0, p[1], 0f, -3, -1, 0, 3, GiantNumbers.SWEEP_REACH));
    }

    @Test
    void sidesAlternate()
    {
        int side = GiantNumbers.nextSide(-1);
        assertEquals(GiantNumbers.SIDE_RIGHT, side);
        side = GiantNumbers.nextSide(side);
        assertEquals(GiantNumbers.SIDE_LEFT, side);
        side = GiantNumbers.nextSide(side);
        assertEquals(GiantNumbers.SIDE_RIGHT, side);
    }

    @Test
    void pushFollowsTheYaw()
    {
        double[] push = GiantNumbers.sweepPush(0f);
        assertEquals(0, push[0], 1e-9);
        assertEquals(GiantNumbers.SWEEP_PUSH_LIFT, push[1], 1e-9);
        assertEquals(GiantNumbers.SWEEP_PUSH_SPEED, push[2], 1e-9);
        push = GiantNumbers.sweepPush(90f);
        assertEquals(-GiantNumbers.SWEEP_PUSH_SPEED, push[0], 1e-9);
        assertEquals(0, push[2], 1e-9);
    }
}
