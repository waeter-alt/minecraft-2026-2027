package fr.kodistan.interregne.walls;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

class HerseReglesTest
{
    @Test
    void itFillsThePassageWithinWhatMineColoniesAllows()
    {
        final int[] attendu = {3, 4, 6, 8, 8};
        for (int level = 1; level <= 5; level++)
        {
            assertEquals(attendu[level - 1], HerseRegles.hauteur(63, 63 + WallLevels.of(level).height(), Herses.bois(level)), "niveau " + level);
        }
        assertEquals(5, HerseRegles.hauteur(63, 75, true), "a wooden gate on a slope stops at MineColonies' five rows");
    }

    @Test
    void onlyTheFirstWarShutsAndOnlyTheLastPeaceOpens()
    {
        assertEquals(HerseRegles.Bascule.FERMER, HerseRegles.bascule(false, true));
        assertEquals(HerseRegles.Bascule.ROUVRIR, HerseRegles.bascule(true, false));
        assertEquals(HerseRegles.Bascule.RIEN, HerseRegles.bascule(true, true), "a member's own opening stands");
        assertEquals(HerseRegles.Bascule.RIEN, HerseRegles.bascule(false, false), "a member's own closing stands");
    }

    @Test
    void itLiftsForTheTownsPeopleInPeaceOnlyAndNeverNearAnEnemy()
    {
        assertTrue(HerseRegles.levee(false, true, false, true), "wanted open: open, war or not");
        assertTrue(HerseRegles.levee(true, false, true, false));
        assertFalse(HerseRegles.levee(true, false, false, false));
        assertFalse(HerseRegles.levee(true, true, true, false), "at war they walk through it shut");
        assertFalse(HerseRegles.levee(true, false, true, true));
    }

    @Test
    void whoeverIsUnderItEndsUpClearOnHisOwnSide()
    {
        for (final double demi : new double[] {0.3, 0.45, 0.7})
        {
            for (final double x : new double[] {9.7, 10.3, 10.49, 10.5, 10.51, 10.9, 11.2})
            {
                final double la = HerseRegles.pousse(x, demi, 10.5, 1, true);
                assertFalse(HerseRegles.dansLePlan(la, demi, 10.5), "still in it from " + x);
                if (Math.abs(x - 10.5) > 0.02)
                {
                    assertEquals(Math.signum(x - 10.5), Math.signum(la - 10.5), "sent to the other side from " + x);
                }
            }
        }
        assertTrue(HerseRegles.pousse(10.5, 0.3, 10.5, -1, true) < 10.5, "one of the town, right in the middle, goes inside");
        assertTrue(HerseRegles.pousse(10.5, 0.3, 10.5, -1, false) > 10.5, "anybody else goes outside");
    }

    @Test
    void theFallSpeedsUpAndTheWayUpEndsAtTheTop()
    {
        assertEquals(6, HerseRegles.chute(0, 6));
        assertEquals(0, HerseRegles.chute(HerseRegles.CHUTE, 6));
        assertEquals(0, HerseRegles.chute(HerseRegles.CHUTE + 3, 6), "it waits at the bottom for the blocks");
        assertEquals(0, HerseRegles.remontee(0, 6));
        assertEquals(6, HerseRegles.remontee(HerseRegles.REMONTEE, 6));
        double pas = 0;
        for (int t = 1; t <= HerseRegles.CHUTE; t++)
        {
            final double tombe = HerseRegles.chute(t - 1, 6) - HerseRegles.chute(t, 6);
            assertTrue(tombe > pas);
            pas = tombe;
        }
    }
}
