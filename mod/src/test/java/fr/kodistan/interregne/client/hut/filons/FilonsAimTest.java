package fr.kodistan.interregne.client.hut.filons;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * Aiming like Valorant: the same mouse travel turns the same angle, the projection matches the 103° field of view, and the
 * crosshair stays in the scene.
 */
class FilonsAimTest
{
    private static final double EPS = 1e-6;

    @Test
    void aCountTurnsValorantsAngle()
    {
        // Sensitivity 0.5: 1000 counts = 35°, as in Valorant
        final double[] aim = FilonsAim.turn(0, 0, 1000, 0, 0.5);
        assertEquals(35, aim[0], EPS);
        assertEquals(0, aim[1], EPS);
        assertEquals(0.035, FilonsAim.degreesPerCount(0.5), EPS);
    }

    @Test
    void theDpiOnlyShowsInTheFiguresPlayersCompare()
    {
        assertEquals(400, FilonsAim.edpi(0.5, 800), EPS);
        // 360° / (0.07 × 0.5) = 10 286 counts; at 800 DPI that is 12.86 inches
        assertEquals(360 / 0.035 / 800 * 2.54, FilonsAim.cmPer360(0.5, 800), EPS);
        assertEquals(0, FilonsAim.cmPer360(0.5, 0), EPS);
    }

    @Test
    void theEdgesOfTheSceneAreHalfTheFieldOfView()
    {
        assertEquals(FilonsAim.WIDTH, FilonsAim.project(FilonsAim.FOV / 2, 0)[0], 1e-9);
        assertEquals(0, FilonsAim.project(-FilonsAim.FOV / 2, 0)[0], 1e-9);
        final double[] centre = FilonsAim.project(0, 0);
        assertEquals(FilonsAim.WIDTH / 2, centre[0], EPS);
        assertEquals(FilonsAim.HEIGHT / 2, centre[1], EPS);
    }

    @Test
    void projectingAndBackIsTheSameDirection()
    {
        for (double yaw = -50; yaw <= 50; yaw += 12.5)
        {
            for (double pitch = -30; pitch <= 30; pitch += 10)
            {
                final double[] at = FilonsAim.project(yaw, pitch);
                final double[] back = FilonsAim.unproject(at[0], at[1]);
                assertEquals(yaw, back[0], 1e-9);
                assertEquals(pitch, back[1], 1e-9);
            }
        }
    }

    @Test
    void theCrosshairStaysInTheScene()
    {
        final double[] far = FilonsAim.turn(0, 0, 1e6, 1e6, 1);
        final double[] at = FilonsAim.project(far[0], far[1]);
        assertEquals(FilonsAim.WIDTH, at[0], 1e-6);
        assertEquals(FilonsAim.HEIGHT, at[1], 1e-6);
        final double[] back = FilonsAim.turn(far[0], far[1], -1e6, -1e6, 1);
        final double[] corner = FilonsAim.project(back[0], back[1]);
        assertEquals(0, corner[0], 1e-6);
        assertEquals(0, corner[1], 1e-6);
    }

    @Test
    void anglesAndTargetSizes()
    {
        assertEquals(10, FilonsAim.angle(0, 0, 10, 0), EPS);
        assertEquals(10, FilonsAim.angle(0, 0, 0, -10), EPS);
        // The prototype's nugget: 9 px across 320 at the centre is about 4°, a click counts within about 4.9°
        assertEquals(4.0, FilonsAim.TARGET_DEGREES, 0.1);
        assertEquals(4.9, FilonsAim.HIT_DEGREES, 0.1);
        assertEquals(9, FilonsAim.radius(0, 0), 0.2);
        assertTrue(FilonsAim.radius(45, 0) > FilonsAim.radius(0, 0), "a wide field of view stretches the edges");
    }
}
