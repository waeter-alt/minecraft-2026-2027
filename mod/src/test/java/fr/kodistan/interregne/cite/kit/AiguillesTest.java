package fr.kodistan.interregne.cite.kit;

import fr.kodistan.interregne.cite.eglise.Aiguilles;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * The clock hands follow the game time: tick 0 is 6 o'clock, a day is 24 000 ticks, angles clockwise from 12 in [0, 360).
 */
class AiguillesTest
{
    private static final double EPS = 1e-6;

    @Test
    void knownHours()
    {
        assertArrayEquals(new double[] {180, 0}, Aiguilles.angles(0), EPS, "0 -> 6:00");
        assertArrayEquals(new double[] {0, 0}, Aiguilles.angles(6000), EPS, "6000 -> 12:00");
        assertArrayEquals(new double[] {0, 0}, Aiguilles.angles(18000), EPS, "18000 -> 0:00");
        assertArrayEquals(new double[] {225, 180}, Aiguilles.angles(1500), EPS, "1500 -> 7:30");
        assertArrayEquals(new double[] {150, 0}, Aiguilles.angles(-1000), EPS, "-1000 -> 5:00 (floorMod)");
        assertArrayEquals(Aiguilles.angles(1500), Aiguilles.angles(1500 + 24000L * 1000), EPS, "a day later, same hour");
    }

    @Test
    void theTwoCaptureHours()
    {
        // The poses that check the clocks in game (/time set 1000 and 9000): the hour hand must read 7 and 3, not
        // their mirror 5 and 9, which is what a wrong sign in the renderer shows
        assertArrayEquals(new double[] {210, 0}, Aiguilles.angles(1000), EPS, "1000 -> 7:00");
        assertArrayEquals(new double[] {90, 0}, Aiguilles.angles(9000), EPS, "9000 -> 15:00");
    }

    @Test
    void anglesStayInRange()
    {
        for (double t = -48000; t <= 48000; t += 7.25)
        {
            for (final double a : Aiguilles.angles(t))
            {
                assertTrue(a >= 0 && a < 360, "angle " + a + " at " + t);
            }
        }
    }

    @Test
    void continuousOverADayModulo360()
    {
        double[] prev = Aiguilles.angles(0);
        for (int t = 1; t <= Aiguilles.JOUR; t++)
        {
            final double[] cur = Aiguilles.angles(t);
            assertEquals(0.03, gap(prev[0], cur[0]), 0.001, "hour hand step at " + t);
            assertEquals(0.36, gap(prev[1], cur[1]), 0.001, "minute hand step at " + t);
            prev = cur;
        }
    }

    @Test
    void interpolationIsOnTime()
    {
        // at each full hour the minute hand passes 354 -> 0: the half tick must land between, not turn backward
        for (int t = -2000; t <= 26000; t += 1)
        {
            final double[] a = Aiguilles.angles(t);
            final double[] m = Aiguilles.angles(t + 0.5);
            final double[] b = Aiguilles.angles(t + 1);
            for (int i = 0; i < 2; i++)
            {
                assertEquals(gap(a[i], b[i]), gap(a[i], m[i]) + gap(m[i], b[i]), 1e-6, "hand " + i + " between " + t + " and " + (t + 1));
                assertTrue(gap(a[i], m[i]) > 0, "hand " + i + " moves forward at " + t);
            }
        }
    }

    /** Clockwise turn from a to b, in [0, 360). */
    private static double gap(final double a, final double b)
    {
        final double d = (b - a) % 360;
        return d < 0 ? d + 360 : d;
    }
}
