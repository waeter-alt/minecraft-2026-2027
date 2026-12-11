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
        final int surge = Cycle.period(120, true);
        int phase = 30;
        for (int t = 0; phase + 1 < Cycle.END; t++)
        {
            final int was = phase;
            phase = Cycle.next(phase, true, 1000 + t, surge, 0);
            assertEquals(was + 1, phase, "la surtension coupe le coup en cours");
        }
        assertEquals(Cycle.END - 1, phase);
        // a press at rest is set back on the common clock at once under the shorter period
        assertEquals(Cycle.phase(1000, surge, 10), Cycle.next(100, false, 1000, surge, 10));
    }

    @Test
    void thePressesStayOffsetDuringAndAfterTheSurge()
    {
        // the six presses of the Piège, a Surge from tick 500 to 800, then 1 200 ticks: never two strikes on the same
        // tick, and at the end every press is back on its offset of the file (the bug: three presses in step for good)
        final int base = Cycle.period(120, false);
        final int[] offsets = new int[6];
        final int[] phases = new int[6];
        final boolean[] armed = new boolean[6];
        for (int k = 0; k < 6; k++)
        {
            offsets[k] = Cycle.offset(k * Cycle.FILE_OFFSET_STEP, 20);
            phases[k] = Cycle.phase(-1, base, offsets[k]);
        }
        final int[] surgeStrikes = new int[6];
        for (int clock = 0; clock < 2000; clock++)
        {
            final boolean surge = clock >= 500 && clock < 800;
            final int period = Cycle.period(120, surge);
            int strikesNow = 0;
            for (int k = 0; k < 6; k++)
            {
                final boolean inBlow = armed[k] && phases[k] + 1 < Cycle.END;
                phases[k] = Cycle.next(phases[k], armed[k], clock, period, Cycle.scaled(offsets[k], period, base));
                if (!inBlow)
                {
                    armed[k] = phases[k] == 0;
                }
                if (armed[k] && phases[k] == Cycle.STRIKE)
                {
                    strikesNow++;
                    if (surge)
                    {
                        surgeStrikes[k]++;
                    }
                }
            }
            assertTrue(strikesNow <= 1, "deux presses frappent ensemble au tick " + clock + (surge ? " (surtension)" : ""));
        }
        final Set<Integer> finalPhases = new HashSet<>();
        for (int k = 0; k < 6; k++)
        {
            assertEquals(Cycle.phase(1999, base, offsets[k]), phases[k], "la presse " + k + " a perdu son décalage après la surtension");
            assertTrue(finalPhases.add(phases[k]), "deux presses en phase après la surtension");
            assertTrue(surgeStrikes[k] >= 4, "la presse " + k + " ne frappe pas en double cadence : " + surgeStrikes[k]);
        }
    }

    private static int blows(final int base, final boolean surge, final int ticks)
    {
        final int period = Cycle.period(base, surge);
        int phase = period - 1;
        boolean armed = false;
        int count = 0;
        for (int t = 0; t < ticks; t++)
        {
            final boolean inBlow = armed && phase + 1 < Cycle.END;
            phase = Cycle.next(phase, armed, t, period, 0);
            if (!inBlow)
            {
                armed = phase == 0;
            }
            if (armed && phase == Cycle.STRIKE)
            {
                count++;
            }
        }
        return count;
    }
}
