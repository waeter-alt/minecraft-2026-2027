package fr.kodistan.interregne.colony;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * The town hall's cap on mines (Duncan, 2026-12-02): one from the start, a second at level 3, a third at level 5, and the
 * level each full card points to.
 */
class HutQuotasTest
{
    private static final String MINE = "mine_couronnes";

    @Test
    void oneThenTwoAtLevelThreeThenThreeAtLevelFive()
    {
        assertEquals(1, HutQuotas.max(MINE, 1));
        assertEquals(1, HutQuotas.max(MINE, 2));
        assertEquals(2, HutQuotas.max(MINE, 3));
        assertEquals(2, HutQuotas.max(MINE, 4));
        assertEquals(3, HutQuotas.max(MINE, 5));
    }

    @Test
    void theNextLevelIsTheOneThatAllowsAnother()
    {
        assertEquals(3, HutQuotas.nextLevel(MINE, 1));
        assertEquals(3, HutQuotas.nextLevel(MINE, 2));
        assertEquals(5, HutQuotas.nextLevel(MINE, 3));
        assertEquals(5, HutQuotas.nextLevel(MINE, 4));
        assertEquals(-1, HutQuotas.nextLevel(MINE, 5));
    }

    @Test
    void fullOnlyOnceEveryAllowedCopyStands()
    {
        assertFalse(HutQuotas.atQuota(MINE, 0, 1));
        assertTrue(HutQuotas.atQuota(MINE, 1, 2));
        assertFalse(HutQuotas.atQuota(MINE, 1, 3));
        assertTrue(HutQuotas.atQuota(MINE, 3, 5));
        assertTrue(HutQuotas.atQuota(MINE, 2, 4));
    }

    @Test
    void otherHutsHaveNoCap()
    {
        assertFalse(HutQuotas.has("warehouse"));
        assertFalse(HutQuotas.atQuota("warehouse", 50, 1));
        assertEquals(-1, HutQuotas.nextLevel("warehouse", 1));
    }

    @Test
    void theCardSaysWhichLevelToReach()
    {
        assertEquals("Améliorer au niveau 3 pour en rajouter", HutQuotas.cardText(MINE, 1, 2));
        assertEquals("3 / 3 (maximum)", HutQuotas.cardText(MINE, 3, 5));
        assertEquals("Hôtel niv. 3", HutQuotas.cardShort(MINE, 1, 2), "a narrow card");
        assertEquals("3 / 3", HutQuotas.cardShort(MINE, 3, 5));
        assertTrue(HutQuotas.message(MINE, 2).contains("niveau 3"), HutQuotas.message(MINE, 2));
        assertTrue(HutQuotas.message(MINE, 5).contains("au plus 3 mines"), HutQuotas.message(MINE, 5));
    }

    @Test
    void everyCappedHutIsInTheUnlockTable()
    {
        assertTrue(BuildingUnlocks.rules().stream().anyMatch(rule -> rule.id().equals(MINE)), "the mine must be in the catalogue");
        assertEquals(1, BuildingUnlocks.levelOf(MINE), "the first mine comes with the first town hall");
    }
}
