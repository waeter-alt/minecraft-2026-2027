package fr.kodistan.interregne.client.walls;

import org.junit.jupiter.api.Test;

import static fr.kodistan.interregne.client.walls.CameraHeight.NONE;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * The aerial camera's height on the terrains that used to make it fall: flat, ravine, cliff, lone pillar, edge of the
 * loaded world. Each scenario walks the view across the ground at frame rate and checks what a player would see.
 */
class CameraHeightTest
{
    private static final double FRAME = 1 / 60.0;

    private static CameraHeight.Ground flat(final int y)
    {
        return (x, z) -> y;
    }

    /**
     * Ground at 64, except a ravine 5 wide (x from 20 to 24) sunk to 40.
     */
    private static final CameraHeight.Ground RAVINE = (x, z) -> x >= 20 && x <= 24 ? 40 : 64;

    /**
     * Ground at 64 up to x = 30, then a cliff up to 90.
     */
    private static final CameraHeight.Ground CLIFF = (x, z) -> x < 30 ? 64 : 90;

    /**
     * Walks the focus along x at the given speed (blocks per second), as the screen does, and returns the heights seen.
     */
    private static double[] walk(final CameraHeight.Ground ground, final double fromX, final double speed, final double seconds, final double startY)
    {
        final int frames = (int) Math.round(seconds / FRAME);
        final double[] heights = new double[frames];
        double y = startY;
        for (int i = 0; i < frames; i++)
        {
            final double x = fromX + speed * i * FRAME;
            y = CameraHeight.follow(y, CameraHeight.focusTarget(ground, x, 0), FRAME);
            heights[i] = y;
        }
        return heights;
    }

    private static double lowest(final double[] heights)
    {
        double low = Double.MAX_VALUE;
        for (final double h : heights)
        {
            low = Math.min(low, h);
        }
        return low;
    }

    private static double biggestDrop(final double[] heights)
    {
        double drop = 0;
        for (int i = 1; i < heights.length; i++)
        {
            drop = Math.max(drop, heights[i - 1] - heights[i]);
        }
        return drop;
    }

    @Test
    void flatGroundKeepsTheViewStill()
    {
        final double[] heights = walk(flat(64), 0, 20, 4, 65);
        for (final double h : heights)
        {
            assertEquals(65, h, 1e-9);
        }
        assertEquals(64 + CameraHeight.CAMERA_CLEARANCE, CameraHeight.cameraFloorTarget(flat(64), 0, 0), 1e-9);
    }

    @Test
    void ravineCrossedAtWalkingSpeedBarelyMovesTheView()
    {
        // 25 blocks per second: the focus is over the 5 wide ravine for a fifth of a second
        final double[] heights = walk(RAVINE, 0, 25, 3, 65);
        assertTrue(lowest(heights) > 64.5, "the view dropped into the ravine: " + lowest(heights));
    }

    @Test
    void focusCentredOnARavineStaysOnItsRim()
    {
        // the 13 wide sample square around x = 22 still reaches ground at 64 on both sides
        assertEquals(65, CameraHeight.focusTarget(RAVINE, 22, 0), 1e-9);
    }

    @Test
    void wideValleyIsFollowedDownSlowly()
    {
        final CameraHeight.Ground valley = (x, z) -> 40;
        final double[] heights = walk(valley, 0, 0, 6, 65);
        assertTrue(biggestDrop(heights) < 0.11, "a drop in one frame: " + biggestDrop(heights));
        assertTrue(heights[heights.length - 1] < 45, "never settled into the valley");
        assertEquals(41, CameraHeight.focusTarget(valley, 0, 0), 1e-9);
    }

    @Test
    void cliffIsClimbedAheadOfTheFocus()
    {
        // 6 blocks before the cliff the highest ground around is already the top: the view rises before the slope
        assertEquals(91, CameraHeight.focusTarget(CLIFF, 24, 0), 1e-9);
        assertEquals(65, CameraHeight.focusTarget(CLIFF, 23, 0), 1e-9);
        final double[] heights = walk(CLIFF, 0, 10, 6, 65);
        assertTrue(heights[heights.length - 1] > 88, "the view stayed under the cliff top");
    }

    @Test
    void walkingOffACliffDoesNotMakeTheViewFall()
    {
        final CameraHeight.Ground off = (x, z) -> x < 30 ? 90 : 64;
        final double[] heights = walk(off, 20, 10, 4, 91);
        assertTrue(biggestDrop(heights) < 0.11, "a drop in one frame: " + biggestDrop(heights));
    }

    @Test
    void loneTowerRaisesTheViewAroundItAndTheViewSinksBackSlowly()
    {
        final CameraHeight.Ground tower = (x, z) -> x == 10 && z == 0 ? 80 : 64;
        assertEquals(81, CameraHeight.focusTarget(tower, 10, 0), 1e-9);
        assertEquals(81, CameraHeight.focusTarget(tower, 4, 0), 1e-9);
        assertEquals(65, CameraHeight.focusTarget(tower, 0, 0), 1e-9);
        final double[] heights = walk(tower, 0, 20, 3, 65);
        assertTrue(biggestDrop(heights) < 0.11, "a drop in one frame: " + biggestDrop(heights));
    }

    @Test
    void unloadedColumnsAreNotLowGround()
    {
        // loaded west of x = 0 only, at 70: the east half does not drag the highest ground down
        final CameraHeight.Ground edge = (x, z) -> x < 0 ? 70 : NONE;
        assertEquals(71, CameraHeight.focusTarget(edge, 2, 0), 1e-9);
        assertEquals(71, CameraHeight.focusTarget(edge, -1, 0), 1e-9);
    }

    @Test
    void nothingLoadedKeepsTheLastHeight()
    {
        final CameraHeight.Ground none = (x, z) -> NONE;
        assertEquals(NONE, CameraHeight.focusTarget(none, 0, 0), 0);
        assertEquals(72.5, CameraHeight.follow(72.5, CameraHeight.focusTarget(none, 0, 0), FRAME), 1e-9);
        assertEquals(NONE, CameraHeight.cameraFloorTarget(none, 0, 0), 0);
    }

    @Test
    void firstReadingIsTakenAtOnce()
    {
        assertEquals(65, CameraHeight.follow(Double.NaN, 65, FRAME), 1e-9);
        assertEquals(Double.NaN, CameraHeight.follow(Double.NaN, NONE, FRAME), 0);
    }

    @Test
    void easingRisesFasterThanItFalls()
    {
        final double up = CameraHeight.follow(60, 70, 0.1) - 60;
        final double down = 70 - CameraHeight.follow(70, 60, 0.1);
        assertTrue(up > 3 * down, "up " + up + " down " + down);
        assertTrue(CameraHeight.follow(60, 70, 10) <= 70);
    }

    @Test
    void cameraStaysAboveTheHighestGroundNearIt()
    {
        // low angle, close in: the view alone would put the camera 7 blocks above the focus, inside a hill behind it
        final CameraHeight.Ground hill = (x, z) -> x < 0 ? 75 : 64;
        final double floor = CameraHeight.cameraFloorTarget(hill, -2, 0);
        assertEquals(75 + CameraHeight.CAMERA_CLEARANCE, floor, 1e-9);
        final double wanted = 65 + 12 * Math.sin(Math.toRadians(35));
        assertTrue(wanted < 75, "scenario no longer starts under the hill");
        assertEquals(floor, CameraHeight.cameraY(wanted, floor), 1e-9);
    }

    @Test
    void cameraKeepsItsViewHeightWhenHighEnoughOrFloorUnknown()
    {
        assertEquals(120, CameraHeight.cameraY(120, 72), 1e-9);
        assertEquals(50, CameraHeight.cameraY(50, Double.NaN), 1e-9);
    }
}
