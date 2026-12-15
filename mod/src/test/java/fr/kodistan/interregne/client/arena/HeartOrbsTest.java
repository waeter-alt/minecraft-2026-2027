package fr.kodistan.interregne.client.arena;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** The flight of a heart's orbs (retours 3, critères 7 and 10): where they leave, where they land, when the bars swell. */
class HeartOrbsTest
{
    /** The three UiShot screens, in GUI pixels. */
    private static final int[][] SCREENS = {{389, 253}, {777, 506}, {427, 240}};

    @Test
    void everyOrbLeavesTheSocleAndLandsInItsBar()
    {
        for (final int[] screen : SCREENS)
        {
            final int w = screen[0];
            final int h = screen[1];
            final float sx = w * 0.7F;
            final float sy = h * 0.55F;
            for (int orb = 0; orb < HeartOrbs.ORBS; orb++)
            {
                assertArrayEquals(new float[] {sx, sy}, HeartOrbs.at(orb, 0F, sx, sy, w, h), 0.01F);
                final float[] landed = HeartOrbs.at(orb, 1F, sx, sy, w, h);
                assertArrayEquals(HeartOrbs.end(orb, w, h), landed, 0.01F);
                // The health hearts span width/2 - 91 to width/2 - 10, the food width/2 + 10 to width/2 + 91
                final float fromCentre = (landed[0] - w / 2F) * HeartOrbs.side(orb);
                assertTrue(fromCentre > 10 && fromCentre < 91, "orbe " + orb + " hors de sa barre : " + landed[0]);
                assertTrue(landed[1] > h - 39 && landed[1] < h - 30, "orbe " + orb + " hors de la rangée : " + landed[1]);
            }
        }
    }

    @Test
    void halfGoToHealthAndHalfToFood()
    {
        int health = 0;
        for (int orb = 0; orb < HeartOrbs.ORBS; orb++)
        {
            health += HeartOrbs.side(orb) < 0 ? 1 : 0;
        }
        assertEquals(HeartOrbs.ORBS / 2, health);
    }

    @Test
    void thePathNeverJumps()
    {
        final int w = 427;
        final int h = 240;
        for (int orb = 0; orb < HeartOrbs.ORBS; orb++)
        {
            float[] last = HeartOrbs.at(orb, HeartOrbs.progress(orb, 0F), 90, 50, w, h);
            for (float ticks = 0.25F; ticks <= HeartOrbs.END; ticks += 0.25F)
            {
                final float[] at = HeartOrbs.at(orb, HeartOrbs.progress(orb, ticks), 90, 50, w, h);
                assertTrue(Math.hypot(at[0] - last[0], at[1] - last[1]) < 15, "saut de l'orbe " + orb + " au tick " + ticks);
                last = at;
            }
        }
    }

    @Test
    void theOrbsLeaveOneAfterTheOtherAndAllLandBeforeTheBarsSettle()
    {
        assertEquals(0F, HeartOrbs.progress(10, HeartOrbs.delay(10)));
        assertTrue(HeartOrbs.progress(0, 3F) > HeartOrbs.progress(10, 3F));
        for (int orb = 0; orb < HeartOrbs.ORBS; orb++)
        {
            assertTrue(HeartOrbs.delay(orb) + HeartOrbs.FLIGHT < HeartOrbs.END);
            assertEquals(1F, HeartOrbs.progress(orb, HeartOrbs.END));
        }
    }

    @Test
    void theBarsSwellEightTicksFromTheFirstLanding()
    {
        assertEquals(1F, HeartOrbs.pulse(0F));
        assertEquals(1F, HeartOrbs.pulse(HeartOrbs.FLIGHT));
        assertEquals(1F + HeartOrbs.GROWTH, HeartOrbs.pulse(HeartOrbs.FLIGHT + 4), 0.001F);
        assertTrue(HeartOrbs.pulse(HeartOrbs.FLIGHT + 7.5F) > 1F);
        assertEquals(1F, HeartOrbs.pulse(HeartOrbs.FLIGHT + 8));
        assertEquals(8, HeartOrbs.PULSE);
    }

    @Test
    void theStartStaysWhereTheFlightShows()
    {
        final double tan = Math.tan(Math.toRadians(70) / 2);
        assertArrayEquals(new float[] {0.5F, 0.5F}, HeartOrbs.project(5, 0, 0, tan, 1.6), 0.001F);
        // To the right and a little low
        final float[] right = HeartOrbs.project(5, 2, -0.5, tan, 1.6);
        assertTrue(right[0] > 0.6F && right[1] > 0.5F && right[1] < HeartOrbs.LOWEST_START);
        // At one's own feet, in front or behind the eyes: under the middle, never at the bars
        assertEquals(HeartOrbs.LOWEST_START, HeartOrbs.project(0.3, 0, -1.6, tan, 1.6)[1]);
        assertEquals(HeartOrbs.LOWEST_START, HeartOrbs.project(-0.2, 0, -1.6, tan, 1.6)[1]);
        assertTrue(HeartOrbs.project(-3, -5, 0, tan, 1.6)[0] < 0.5F);
    }

    @Test
    void theFlashAndThePlateAreGoneInTime()
    {
        assertTrue(PickupFlashHud.flashAlpha(0) > 0.5F);
        assertEquals(0F, PickupFlashHud.flashAlpha(PickupFlashHud.FLASH_MS));
        assertEquals(1F, PickupFlashHud.popSize(200), 0.001F);
        assertTrue(PickupFlashHud.popSize(90) > 1.3F);
        assertEquals(1F, PickupFlashHud.fade(500));
        assertEquals(0F, PickupFlashHud.fade(PickupFlashHud.SHOWN_MS));
    }
}
