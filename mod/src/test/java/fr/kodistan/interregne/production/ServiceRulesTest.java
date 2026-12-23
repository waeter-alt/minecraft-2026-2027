package fr.kodistan.interregne.production;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * The service huts work on their own by level, and the warehouse's surplus only makes them work better.
 */
class ServiceRulesTest
{
    @Test
    void composterTakesMoreSurplusWithLevel()
    {
        assertEquals(16, ServiceRules.compostIntake(1, 16));
        assertEquals(80, ServiceRules.compostIntake(5, 16));
        assertEquals(0, ServiceRules.compostIntake(0, 16));
    }

    @Test
    void surplusMakesCompostAndKeepsTheRest()
    {
        assertArrayEquals(new int[] {2, 0}, ServiceRules.compostFrom(16, 0));
        assertArrayEquals(new int[] {1, 5}, ServiceRules.compostFrom(10, 3));
        assertArrayEquals(new int[] {0, 7}, ServiceRules.compostFrom(0, 7));
    }

    @Test
    void composterMakesALittleFromNothingByLevel()
    {
        // Level 1: one compost every four cycles
        double carried = 0;
        int made = 0;
        for (int cycle = 0; cycle < 4; cycle++)
        {
            final double[] result = ServiceRules.baseCompost(1, carried);
            made += (int) result[0];
            carried = result[1];
        }
        assertEquals(1, made);
        // Level 4: one every cycle, level 5 a bit more
        assertEquals(1, (int) ServiceRules.baseCompost(4, 0)[0]);
        assertEquals(1, (int) ServiceRules.baseCompost(5, 0)[0]);
        assertEquals(0.25, ServiceRules.baseCompost(5, 0)[1], 1e-9);
        // The surplus always yields more than nothing
        assertTrue(ServiceRules.compostFrom(ServiceRules.compostIntake(1, 16), 0)[0] > ServiceRules.baseCompost(1, 0)[0]);
    }

    @Test
    void compostMakesHarvestsHalfAgainBigger()
    {
        assertEquals(2, ServiceRules.withCompost(1));
        assertEquals(3, ServiceRules.withCompost(2));
        assertEquals(7, ServiceRules.withCompost(5));
        assertEquals(0, ServiceRules.withCompost(0));
    }

    @Test
    void hospitalCuresFasterWithLevel()
    {
        assertEquals(300, ServiceRules.secondsPerCure(1, 30));
        assertEquals(60, ServiceRules.secondsPerCure(5, 30));
        assertTrue(ServiceRules.secondsPerCure(3, 30) < ServiceRules.secondsPerCure(2, 30));
        assertEquals(0, ServiceRules.secondsPerCure(0, 30));
    }

    @Test
    void careCuresOneAfterAnother()
    {
        assertArrayEquals(new int[] {0, 9}, ServiceRules.cures(9, 3));
        assertArrayEquals(new int[] {1, 0}, ServiceRules.cures(10, 3));
        assertArrayEquals(new int[] {2, 5}, ServiceRules.cures(25, 4));
        assertArrayEquals(new int[] {3, 1}, ServiceRules.cures(31, 3));
    }

    @Test
    void quietHospitalBanksOneCureAtMost()
    {
        assertArrayEquals(new int[] {0, 10}, ServiceRules.cures(40, 0));
        assertArrayEquals(new int[] {1, 10}, ServiceRules.cures(40, 1));
    }

    @Test
    void schoolBonusGrowsWithLevelAndSurplus()
    {
        assertEquals(20, ServiceRules.xpPercent(5));
        assertEquals(10, ServiceRules.xpSurplusPercent(5));
        assertEquals(4, ServiceRules.xpPercent(1));
        assertEquals(0, ServiceRules.xpPercent(0));
        assertEquals(1.2, ServiceRules.withBonus(1.0, 20), 1e-9);
        assertEquals(1.0, ServiceRules.withBonus(1.0, 0), 1e-9);
        assertEquals(-1.0, ServiceRules.withBonus(-1.0, 20), 1e-9);
    }
}
