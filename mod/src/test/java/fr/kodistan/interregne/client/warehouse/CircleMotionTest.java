package fr.kodistan.interregne.client.warehouse;

import fr.kodistan.interregne.warehouse.CircleTurns;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

class CircleMotionTest
{
    @Test
    void goodsGoFromOneEndToTheOtherWithoutAJolt()
    {
        for (final boolean up : new boolean[] {true, false})
        {
            assertEquals(up ? 0 : 1, CircleMotion.height(0, up), 1e-4);
            assertEquals(up ? 1 : 0, CircleMotion.height(1, up), 1e-4);
            assertEquals(0, CircleMotion.spread(0, up), 1e-4);
            assertEquals(0, CircleMotion.spread(1, up), 1e-4);
            assertEquals(0, CircleMotion.scale(0, up), 1e-4);
            assertEquals(0, CircleMotion.scale(1, up), 1e-4);
            final int ticks = up ? CircleMotion.UP_TICKS : CircleMotion.DOWN_TICKS;
            for (int i = 1; i <= ticks; i++)
            {
                final float step = CircleMotion.height((float) i / ticks, up) - CircleMotion.height((i - 1f) / ticks, up);
                assertTrue(up ? step >= 0 : step <= 0, "wrong way at tick " + i);
                assertTrue(Math.abs(step) < 0.09, "jolt of " + step + " at tick " + i);
            }
        }
    }

    @Test
    void aCircleOpensFromNothingToItsSize()
    {
        assertEquals(0, CircleMotion.size(0), 1e-4);
        assertEquals(1, CircleMotion.size(1), 1e-4);
        for (float t = 0; t <= 1; t += 0.01f)
        {
            assertTrue(CircleMotion.size(t) <= 1.12f);
        }
    }

    @Test
    void theServerKnowsWhenACircleCloses()
    {
        final int around = CircleMotion.LEAD_TICKS + (MagicCircles.MAX_ITEMS - 1) * CircleMotion.GAP_TICKS + CircleMotion.LINGER_TICKS + CircleMotion.CLOSE_TICKS;
        assertEquals(CircleTurns.LEAVE_TICKS, around + CircleMotion.UP_TICKS);
        assertEquals(CircleTurns.REACH_TICKS, around + CircleMotion.ARRIVAL_DELAY_TICKS + CircleMotion.DOWN_TICKS);
    }
}
