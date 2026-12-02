package fr.kodistan.interregne.routes;

import fr.kodistan.interregne.Defaults;
import fr.kodistan.interregne.colony.BuildCosts;
import fr.kodistan.interregne.walls.Terrain;
import org.junit.jupiter.api.Test;

import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * The path traced by hand: the line under its points, what the analysis says of each cell and the price of its length. The
 * client previews with this code and the server judges with it, so these cases are what both will say.
 */
class HandPathTest
{
    private static final HandPath.Ground FLAT = (x, z) -> new Terrain.Probe(64, false, false, true);
    private static final HandPath.Claim EVERYWHERE = (x, z) -> true;

    private static List<int[]> points(final int... xz)
    {
        final List<int[]> out = new java.util.ArrayList<>();
        for (int i = 0; i < xz.length; i += 2)
        {
            out.add(new int[] {xz[i], xz[i + 1]});
        }
        return out;
    }

    @Test
    void straightRunHasOneCellPerBlock()
    {
        final List<int[]> line = HandPath.line(points(0, 0, 4, 0));
        assertEquals(5, line.size());
        for (int i = 0; i < 5; i++)
        {
            assertEquals(i, line.get(i)[0]);
            assertEquals(0, line.get(i)[1]);
        }
    }

    @Test
    void diagonalRunStepsDiagonally()
    {
        assertEquals(4, HandPath.line(points(0, 0, 3, 3)).size());
    }

    @Test
    void jointBetweenTwoRunsIsCountedOnce()
    {
        // (0,0) -> (3,0) -> (3,3): 4 + 3 more cells
        assertEquals(7, HandPath.line(points(0, 0, 3, 0, 3, 3)).size());
    }

    @Test
    void sameStepNeverBreaksTheLine()
    {
        final List<int[]> line = HandPath.line(points(5, 5, 0, 0, 7, 2));
        for (int i = 1; i < line.size(); i++)
        {
            assertTrue(Math.abs(line.get(i)[0] - line.get(i - 1)[0]) <= 1 && Math.abs(line.get(i)[1] - line.get(i - 1)[1]) <= 1, "gap at " + i);
        }
    }

    @Test
    void flatOpenGroundIsValid()
    {
        final HandPath.Plan plan = HandPath.analyse(points(0, 0, 10, 0), FLAT, EVERYWHERE);
        assertEquals(11, plan.length());
        assertTrue(plan.valid());
        assertNull(HandPath.refusal(plan));
    }

    @Test
    void oneStepIsFineButTwoIsTooSteep()
    {
        final HandPath.Plan step = HandPath.analyse(points(0, 0, 4, 0), (x, z) -> new Terrain.Probe(x >= 2 ? 65 : 64, false, false, true), EVERYWHERE);
        assertTrue(step.valid());
        final HandPath.Plan cliff = HandPath.analyse(points(0, 0, 4, 0), (x, z) -> new Terrain.Probe(x >= 2 ? 66 : 64, false, false, true), EVERYWHERE);
        assertFalse(cliff.valid());
        assertEquals(1, cliff.bad());
        assertEquals(HandPath.Status.STEEP, cliff.cells().get(2).status());
        assertNotNull(HandPath.refusal(cliff));
    }

    @Test
    void buildingsWaterAndOutsideAreRefused()
    {
        final HandPath.Plan blocked = HandPath.analyse(points(0, 0, 4, 0), (x, z) -> new Terrain.Probe(64, x == 2, false, true), EVERYWHERE);
        assertEquals(HandPath.Status.BLOCKED, blocked.cells().get(2).status());
        final HandPath.Plan water = HandPath.analyse(points(0, 0, 4, 0), (x, z) -> new Terrain.Probe(62, false, x == 3, true), EVERYWHERE);
        assertEquals(HandPath.Status.WATER, water.cells().get(3).status());
        final HandPath.Plan outside = HandPath.analyse(points(0, 0, 4, 0), FLAT, (x, z) -> x < 3);
        assertEquals(HandPath.Status.OUTSIDE, outside.cells().get(3).status());
        assertFalse(outside.valid());
    }

    @Test
    void groundThatIsNotLoadedIsNeverAnswered()
    {
        final HandPath.Plan plan = HandPath.analyse(points(0, 0, 4, 0), (x, z) -> x == 4 ? Terrain.Probe.UNKNOWN : new Terrain.Probe(64, false, false, true), EVERYWHERE);
        assertFalse(plan.valid());
        assertTrue(HandPath.refusal(plan).contains("chargé"));
    }

    @Test
    void aSinglePointIsNotAPath()
    {
        assertNotNull(HandPath.refusal(HandPath.analyse(points(3, 3), FLAT, EVERYWHERE)));
    }

    @Test
    void tooLongIsRefused()
    {
        final HandPath.Plan plan = HandPath.analyse(points(0, 0, HandPath.MAX_LENGTH + 10, 0), FLAT, EVERYWHERE);
        assertTrue(plan.length() > HandPath.MAX_LENGTH);
        assertTrue(HandPath.refusal(plan).contains("trop long"));
    }

    @Test
    void priceFollowsTheLength()
    {
        Defaults.load();
        assertEquals(0, BuildCosts.forPath(0));
        assertEquals(BuildCosts.forPath(10) * 2, BuildCosts.forPath(20));
    }

    @Test
    void worksTakeLongerForLongerPathsUpToAMinute()
    {
        assertTrue(HandPath.seconds(10) < HandPath.seconds(200));
        assertEquals(60, HandPath.seconds(100_000));
    }
}
