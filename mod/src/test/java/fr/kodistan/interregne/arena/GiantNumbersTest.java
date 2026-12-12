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
    void slamCone()
    {
        for (final float yaw : new float[] {0f, 90f, -135f, 37f})
        {
            double[] p = at(yaw, 14, 3);
            assertTrue(GiantNumbers.inSlamCone(p[0], p[1], yaw), "14 degrees inside, yaw " + yaw);
            p = at(yaw, -14, 3);
            assertTrue(GiantNumbers.inSlamCone(p[0], p[1], yaw));
            p = at(yaw, 16, 3);
            assertFalse(GiantNumbers.inSlamCone(p[0], p[1], yaw), "16 degrees outside, yaw " + yaw);
            p = at(yaw, 0, 6.5);
            assertFalse(GiantNumbers.inSlamCone(p[0], p[1], yaw), "beyond 6 blocks");
            p = at(yaw, 0, 5.9);
            assertTrue(GiantNumbers.inSlamCone(p[0], p[1], yaw));
            p = at(yaw, 180, 2);
            assertFalse(GiantNumbers.inSlamCone(p[0], p[1], yaw), "behind");
        }
    }

    @Test
    void sweepZoneReachesALyingVictim()
    {
        // giant at feet 0, top 3; a lying victim's box is 0 to 0.6 high, on the ground, 2 blocks ahead
        double[] p = at(0, 0, 2);
        assertTrue(GiantNumbers.inSweep(p[0], 0, p[1], 0f, 0, 0.6, 0, 3));
        // standing victim also
        assertTrue(GiantNumbers.inSweep(p[0], 0, p[1], 0f, 0, 1.8, 0, 3));
        // 60 degrees to the side is in, 80 is out
        p = at(0, 60, 2);
        assertTrue(GiantNumbers.inSweep(p[0], 0, p[1], 0f, 0, 1.8, 0, 3));
        p = at(0, 80, 2);
        assertFalse(GiantNumbers.inSweep(p[0], 0, p[1], 0f, 0, 1.8, 0, 3));
        // behind and out of reach
        p = at(0, 180, 2);
        assertFalse(GiantNumbers.inSweep(p[0], 0, p[1], 0f, 0, 1.8, 0, 3));
        p = at(0, 0, 4.5);
        assertFalse(GiantNumbers.inSweep(p[0], 0, p[1], 0f, 0, 1.8, 0, 3));
        // far above the head or far under the ground
        p = at(0, 0, 2);
        assertFalse(GiantNumbers.inSweep(p[0], 0, p[1], 0f, 3.5, 5.3, 0, 3));
        assertFalse(GiantNumbers.inSweep(p[0], 0, p[1], 0f, -3, -1, 0, 3));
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
