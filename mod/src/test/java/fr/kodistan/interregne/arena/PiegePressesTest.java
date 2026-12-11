package fr.kodistan.interregne.arena;

import fr.kodistan.interregne.arena.gimmick.PiegePresses.Cycle;
import org.junit.jupiter.api.Test;

import java.util.HashSet;
import java.util.Set;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * The cadence of the Piège's presses (retours 1, point 4): a blow's layers, the offsets, the double cadence of the
 * Surge that never cuts a blow short.
 */
class PiegePressesTest
{
    @Test
    void aBlowWarnsThenComesDownInSixTicksAndGoesBackUpInThirty()
    {
        for (int p = 0; p < Cycle.WARN; p++)
        {
            assertEquals(0, Cycle.depth(p), "la tête bouge pendant l'avertissement, phase " + p);
        }
        assertEquals(1, Cycle.depth(20));
        assertEquals(1, Cycle.depth(21));
        assertEquals(2, Cycle.depth(22));
        assertEquals(3, Cycle.depth(24));
        assertEquals(24, Cycle.STRIKE);
        assertTrue(Cycle.STRIKE - Cycle.WARN + Cycle.LAYER_STEP <= 6, "descente plus longue que 6 ticks");
        assertEquals(3, Cycle.depth(33));
        assertEquals(2, Cycle.depth(34));
        assertEquals(1, Cycle.depth(44));
        assertEquals(0, Cycle.depth(54));
        assertEquals(30, Cycle.END - Cycle.STRIKE, "la remontée ne dure pas 30 ticks");
        for (int p = Cycle.END; p < 200; p++)
        {
            assertEquals(0, Cycle.depth(p), "la tête n'est pas au repos phase " + p);
        }
    }

    @Test
    void theLayersGoFromUnderTheHeadToTheFeet()
    {
        // The Piège: underside of the head at rest y 90, belts at 86, feet at 87
        assertEquals(89, Cycle.layerY(90, 0));
        assertEquals(88, Cycle.layerY(90, 1));
        assertEquals(87, Cycle.layerY(90, Cycle.LAYERS - 1));
    }

    @Test
    void theSixPressesStrikeOneAfterTheOther()
    {
        final int period = Cycle.period(120, false);
        assertEquals(120, period);
        final Set<Integer> strikes = new HashSet<>();
        for (int k = 0; k < 6; k++)
        {
            final int offset = Cycle.offset(k * Cycle.FILE_OFFSET_STEP, 20);
            assertEquals(k * 20, offset);
            int strikeAt = -1;
            for (int t = 0; t < period; t++)
            {
                if (Cycle.phase(t, period, offset) == Cycle.STRIKE)
                {
                    strikeAt = t;
                }
            }
            assertTrue(strikeAt >= 0, "la presse " + k + " ne frappe jamais");
            assertTrue(strikes.add(strikeAt), "deux presses frappent au même tick : " + strikeAt);
        }
        // the setting scales the file's offsets
        assertEquals(30, Cycle.offset(20, 30));
        assertEquals(0, Cycle.offset(0, 30));
    }

    @Test
    void theSurgeDoublesTheCadenceButNeverUnderABlow()
    {
        assertEquals(60, Cycle.period(120, true));
        assertEquals(Cycle.MIN_PERIOD, Cycle.period(60, true));
        assertEquals(Cycle.MIN_PERIOD, Cycle.period(20, false));
        assertTrue(Cycle.MIN_PERIOD > Cycle.END);
        // twice the blows over the same time
        assertEquals(2 * blows(120, false, 1200), blows(120, true, 1200));
    }

    @Test
    void aSurgeStartingMidBlowLetsTheBlowEnd()
    {
        // a press 30 ticks into its blow (head down) when the Surge halves the period: the blow goes on to its end
        int phase = 30;
        final int surge = Cycle.period(120, true);
        int laidMax = 0;
        boolean restartedEarly = false;
        for (int t = 0; t < Cycle.END; t++)
        {
            phase = Cycle.next(phase, surge);
            if (phase == 0 && t < Cycle.END - 31)
            {
                restartedEarly = true;
            }
            laidMax = Math.max(laidMax, Cycle.depth(phase));
        }
        assertTrue(!restartedEarly, "la surtension coupe le coup en cours");
        // a press resting at phase 100 wraps at once under the shorter period
        assertEquals(0, Cycle.next(100, surge));
        assertTrue(laidMax > 0);
    }

    private static int blows(final int base, final boolean surge, final int ticks)
    {
        final int period = Cycle.period(base, surge);
        int phase = period - 1;
        int count = 0;
        for (int t = 0; t < ticks; t++)
        {
            phase = Cycle.next(phase, period);
            if (phase == Cycle.STRIKE)
            {
                count++;
            }
        }
        return count;
    }
}
