package fr.kodistan.interregne.music;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * Duncan's rule (2026-12-12): the city's theme always comes in and goes out with a fade, never a cut. The volume climbs and
 * falls by small steps over the whole fade, never by a jump.
 */
class FadeTest
{
    @Test
    void theFadeInClimbsOverTwoSecondsWithoutAJump()
    {
        float level = Fade.FLOOR;
        int ticks = 0;
        while (level < 1F)
        {
            final float next = Fade.step(level, false);
            assertTrue(next > level, "always up");
            assertTrue(next - level <= 1F / Fade.IN_TICKS + 1e-6, "no jump, tick " + ticks + " : " + level + " → " + next);
            level = next;
            ticks++;
            if (ticks == Fade.IN_TICKS / 2)
            {
                assertEquals(0.5F, level, 0.05F, "half way at half the fade");
            }
        }
        assertTrue(ticks >= Fade.IN_TICKS - 1 && ticks <= Fade.IN_TICKS, "the fade in lasts " + ticks + " ticks");
        assertEquals(40, Fade.IN_TICKS, "2 s");
    }

    @Test
    void theFadeOutFallsOverThreeSecondsWithoutAJump()
    {
        float level = 1F;
        int ticks = 0;
        while (level > 0F)
        {
            final float next = Fade.step(level, true);
            assertTrue(next < level, "always down");
            assertTrue(level - next <= 1F / Fade.OUT_TICKS + 1e-6, "no jump, tick " + ticks + " : " + level + " → " + next);
            level = next;
            ticks++;
        }
        assertTrue(ticks >= Fade.OUT_TICKS - 1 && ticks <= Fade.OUT_TICKS + 1, "the fade out lasts " + ticks + " ticks");
        assertEquals(60, Fade.OUT_TICKS, "3 s");
    }

    @Test
    void leavingInTheMiddleOfTheFadeInFallsFromWhereItWas()
    {
        float level = Fade.FLOOR;
        for (int i = 0; i < 10; i++)
        {
            level = Fade.step(level, false);
        }
        final float reached = level;
        final float next = Fade.step(level, true);
        assertTrue(reached - next > 0 && reached - next <= 1F / Fade.OUT_TICKS + 1e-6, "no jump to silence nor to full volume");
    }
}
