package fr.kodistan.interregne.arena.gimmick;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** The calendar of the Feu's rising lava ({@link FeuGimmick.Calendar}). */
class FeuCrueTest
{
    /** The real flood: y 65 to 78. */
    private static final int LAYERS = 14;
    private static final int LAYER_TICKS = 40;

    private static int at(final int elapsed, final int duration)
    {
        return FeuGimmick.Calendar.level(elapsed, duration - elapsed, duration, LAYERS, LAYER_TICKS);
    }

    @Test
    void aLayerEveryLayerTicksThenHeldThenDownBeforeTheEnd()
    {
        final int duration = 1800;
        assertEquals(LAYER_TICKS, FeuGimmick.Calendar.pace(duration, LAYERS, LAYER_TICKS));
        assertEquals(1, at(0, duration));
        assertEquals(1, at(39, duration));
        assertEquals(2, at(40, duration));
        assertEquals(LAYERS, at(13 * 40, duration));
        assertEquals(LAYERS, at(900, duration));
        assertEquals(LAYERS, at(duration - LAYERS * 40, duration));
        assertEquals(LAYERS - 1, at(duration - LAYERS * 40 + 1, duration));
        assertEquals(1, at(duration - 40, duration));
        assertEquals(0, at(duration - 39, duration));
        assertEquals(0, at(duration, duration));
    }

    @Test
    void aShortEruptionStillRisesToTheTopAndComesDown()
    {
        for (final int duration : new int[] {20 * 15, 20 * 30, 20 * 600})
        {
            int previous = 0;
            int top = 0;
            boolean falling = false;
            for (int elapsed = 0; elapsed <= duration; elapsed++)
            {
                final int level = at(elapsed, duration);
                assertTrue(level >= 0 && level <= LAYERS, "palier " + level);
                assertTrue(Math.abs(level - previous) <= 1, "durée " + duration + " : deux couches d'un coup à " + elapsed);
                assertTrue(!falling || level <= previous, "durée " + duration + " : la lave remonte à " + elapsed);
                falling |= level < previous;
                top = Math.max(top, level);
                previous = level;
            }
            assertEquals(LAYERS, top, "durée " + duration);
            assertEquals(0, previous, "durée " + duration);
        }
    }

    @Test
    void thePaceNeverDropsUnderOneTickAndNothingGoesNegative()
    {
        assertEquals(1, FeuGimmick.Calendar.pace(10, LAYERS, LAYER_TICKS));
        assertEquals(0, FeuGimmick.Calendar.level(5, -3, 10, LAYERS, LAYER_TICKS));
        assertEquals(0, FeuGimmick.Calendar.level(0, 1800, 1800, 0, LAYER_TICKS));
    }
}
