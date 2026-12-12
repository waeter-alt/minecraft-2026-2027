package fr.kodistan.interregne.arena;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * The launchpad's arc, never checked against itself: a simulation of its own, written from
 * {@code LivingEntity.travel} (1.21.1) and not from {@link LaunchArc}, follows the speed it gives and must land on the
 * aim; and a few figures worked out by hand.
 */
class LaunchArcTest
{
    /** Packed ice, ice ({@code Blocks}): 0.98F. */
    private static final float ICE = 0.98F;
    /** Blue ice: 0.989F. */
    private static final float BLUE_ICE = 0.989F;

    /**
     * Where the feet first come down to {@code targetY}, going down: {x, y, z, ticks}.
     *
     * @param friction of the block half a block under the start ({@code getBlockPosBelowThatAffectsMyMovement})
     */
    private static double[] simulate(final double x0, final double y0, final double z0, final double vx0, final double vy0, final double vz0,
      final double targetY, final float friction)
    {
        double x = x0;
        double y = y0;
        double z = z0;
        double vx = vx0;
        double vy = vy0;
        double vz = vz0;
        boolean onGround = true;
        for (int tick = 0; tick < 1000; tick++)
        {
            // LivingEntity.travel: the drag is picked from onGround before the move, the move comes first, then
            // vy = (vy - gravity) * 0.98 and vx, vz times (onGround ? friction * 0.91 : 0.91)
            final double horizontal = onGround ? friction * 0.91F : 0.91F;
            final double nx = x + vx;
            final double ny = y + vy;
            final double nz = z + vz;
            if (vy < 0 && ny <= targetY)
            {
                final double t = (y - targetY) / (y - ny);
                return new double[] {x + (nx - x) * t, targetY, z + (nz - z) * t, tick + t};
            }
            x = nx;
            y = ny;
            z = nz;
            onGround = false;
            vy = (vy - 0.08) * 0.98F;
            vx *= horizontal;
            vz *= horizontal;
        }
        throw new AssertionError("never lands");
    }

    private static void landsOnItsAim(final double sx, final double sy, final double sz, final double tx, final double ty, final double tz,
      final double apex)
    {
        landsOnItsAim(sx, sy, sz, tx, ty, tz, apex, 0.6F);
    }

    private static void landsOnItsAim(final double sx, final double sy, final double sz, final double tx, final double ty, final double tz,
      final double apex, final float friction)
    {
        final LaunchArc.Solution arc = LaunchArc.solve(sx, sy, sz, tx, ty, tz, apex, friction);
        assertFalse(arc.capped(), "speed capped");
        final double[] landing = simulate(sx, sy, sz, arc.vx(), arc.vy(), arc.vz(), ty, friction);
        final double miss = Math.hypot(landing[0] - tx, landing[2] - tz);
        assertTrue(miss < 0.25, String.format("lands %.2f blocks off (%.2f %.2f instead of %.2f %.2f)", miss, landing[0], landing[2], tx, tz));
        assertEquals(arc.ticks(), landing[3], 0.5, "time of flight");
        assertEquals(Math.max(sy, ty) + apex, arc.peakY(), 0.01, "peak");
    }

    @Test
    void aBalconyJumpDownLandsOnItsAim()
    {
        // From a safe zone 12 blocks up to the arena's floor, 14 blocks off
        landsOnItsAim(44.5, 99.1875, 0.5, 30.5, 87, 0.5, 4);
    }

    @Test
    void aJumpUpAndAcrossLandsOnItsAim()
    {
        landsOnItsAim(10.5, 87.1875, 30.5, 3.5, 97, 20.5, 3);
        landsOnItsAim(0.5, 64.1875, 0.5, -12.5, 64, 10.5, 6);
    }

    @Test
    void aPadOverIceOrSlimeLandsOnItsAim()
    {
        landsOnItsAim(44.5, 99.1875, 0.5, 30.5, 87, 0.5, 4, ICE);
        landsOnItsAim(44.5, 99.1875, 0.5, 30.5, 87, 0.5, 4, BLUE_ICE);
        landsOnItsAim(10.5, 87.1875, 30.5, 3.5, 97, 20.5, 3, 0.8F);
    }

    @Test
    void theStoneArcOverIceOvershootsByBlocks()
    {
        // What the slip of the first tick costs when it is left out: the balcony jump of 14 blocks lands some 7 blocks past
        final LaunchArc.Solution stone = LaunchArc.solve(44.5, 99.1875, 0.5, 30.5, 87, 0.5, 4, LaunchArc.BLOCK_FRICTION);
        final double[] landing = simulate(44.5, 99.1875, 0.5, stone.vx(), stone.vy(), stone.vz(), 87, ICE);
        assertTrue(30.5 - landing[0] > 5, "lands at " + landing[0] + ", expected well past 30.5");
        final LaunchArc.Solution ice = LaunchArc.solve(44.5, 99.1875, 0.5, 30.5, 87, 0.5, 4, ICE);
        assertEquals(stone.vy(), ice.vy(), 1e-12, "the friction only changes the horizontal speed");
        assertTrue(Math.abs(ice.vx()) < Math.abs(stone.vx()) * 0.75, ice.vx() + " against " + stone.vx());
        assertEquals(ICE, ice.friction(), 1e-9);
    }

    @Test
    void aShortHopStraightUpHasNoSidewaysSpeed()
    {
        final LaunchArc.Solution arc = LaunchArc.solve(0.5, 70, 0.5, 0.5, 70, 0.5, 2, LaunchArc.BLOCK_FRICTION);
        assertEquals(0, arc.vx(), 1e-9);
        assertEquals(0, arc.vz(), 1e-9);
        assertEquals(72, arc.peakY(), 0.01);
    }

    @Test
    void tooFarIsCappedAndSaysSo()
    {
        final LaunchArc.Solution arc = LaunchArc.solve(0, 64, 0, 400, 64, 0, 0.5, LaunchArc.BLOCK_FRICTION);
        assertTrue(arc.capped());
        assertTrue(Math.abs(arc.vx()) <= LaunchArc.MAX_SPEED + 1e-9);
    }

    @Test
    void figuresWorkedOutByHand()
    {
        // In the air, a horizontal speed of 1 never goes beyond 1 / (1 - 0.91) = 11.11 blocks
        assertEquals(11.111, LaunchArc.distanceLimit(1.0, LaunchArc.DRAG_AIR), 0.001);
        // From the ground, the first tick keeps 0.6 * 0.91 = 0.546: 1 + 0.546 / 0.09 = 7.067
        assertEquals(7.067, LaunchArc.distanceLimit(1.0, LaunchArc.firstDrag(0.6)), 0.001);
        // Over ice the first tick keeps 0.98 * 0.91 = 0.8918: 1 + 0.8918 / 0.09 = 10.909
        assertEquals(0.8918, LaunchArc.firstDrag(0.98), 1e-9);
        assertEquals(10.909, LaunchArc.distanceLimit(1.0, LaunchArc.firstDrag(0.98)), 0.001);
        assertEquals(1.8918, LaunchArc.horizontalFactor(2, LaunchArc.firstDrag(0.98)), 1e-6);
        // Then + 0.8918 * 0.91 = 0.811538
        assertEquals(2.703338, LaunchArc.horizontalFactor(3, LaunchArc.firstDrag(0.98)), 1e-6);
        // Horizontal, from the ground, speed 1: 1, then 1 + 0.546, then + 0.546 * 0.91 = 0.49686
        assertEquals(1.0, LaunchArc.horizontalFactor(1, LaunchArc.firstDrag(0.6)), 1e-9);
        assertEquals(1.546, LaunchArc.horizontalFactor(2, LaunchArc.firstDrag(0.6)), 1e-6);
        assertEquals(2.04286, LaunchArc.horizontalFactor(3, LaunchArc.firstDrag(0.6)), 1e-5);
        // Vertical, vy 0.5: y1 = 0.5; vy1 = 0.42 * 0.98 = 0.4116; y2 = 0.9116; vy2 = 0.3316 * 0.98 = 0.324968; y3 = 1.236568
        assertEquals(0.5, LaunchArc.heightAfter(0.5, 1), 1e-9);
        assertEquals(0.9116, LaunchArc.heightAfter(0.5, 2), 1e-9);
        assertEquals(1.236568, LaunchArc.heightAfter(0.5, 3), 1e-9);
        // Dropping from rest: 0, then -0.0784, then -0.0784 - 0.155232 = -0.233632
        assertEquals(-0.0784, LaunchArc.heightAfter(0, 2), 1e-9);
        assertEquals(-0.233632, LaunchArc.heightAfter(0, 3), 1e-9);
    }

    @Test
    void thePathStartsAtTheStartAndEndsNearTheAim()
    {
        final LaunchArc.Solution arc = LaunchArc.solve(44.5, 99.1875, 0.5, 30.5, 87, 0.5, 4, LaunchArc.BLOCK_FRICTION);
        final double[][] path = LaunchArc.path(44.5, 99.1875, 0.5, arc);
        assertEquals(44.5, path[0][0], 1e-9);
        assertEquals(99.1875, path[0][1], 1e-9);
        final double[] last = path[path.length - 1];
        assertTrue(last[1] <= 87 + 1e-6, "the path goes down to the landing: " + last[1]);
        assertTrue(Math.abs(last[0] - 30.5) < 1.5, "ends near the aim: " + last[0]);
    }
}
