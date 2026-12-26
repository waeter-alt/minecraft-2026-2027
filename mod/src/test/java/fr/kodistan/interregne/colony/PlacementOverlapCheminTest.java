package fr.kodistan.interregne.colony;

import net.minecraft.world.level.levelgen.structure.BoundingBox;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * The plan of another level, shared by the server's overlap refusal and the build mode's check (tour 1, E3).
 */
class PlacementOverlapCheminTest
{
    @Test
    void theLevelDigitIsSwapped()
    {
        assertEquals("fundamentals/townhall5.blueprint", PlacementOverlap.cheminNiveau("fundamentals/townhall1.blueprint", 5));
        assertEquals("fundamentals/townhall5.blueprint", PlacementOverlap.cheminNiveau("fundamentals/townhall1", 5));
        assertEquals(1, PlacementOverlap.niveauDuChemin("fundamentals/townhall1.blueprint"));
    }

    @Test
    void aPlanWithoutLevelHasNone()
    {
        assertNull(PlacementOverlap.cheminNiveau("decorations/fountain.blueprint", 5));
        assertEquals(0, PlacementOverlap.niveauDuChemin("decorations/fountain.blueprint"));
        assertNull(PlacementOverlap.cheminNiveau("", 5));
    }

    /** A tavern 18 blocks under the yard of a bank: no shared block, but the yard would hang over a cave. */
    @Test
    void aBuildingUnderAnotherOverlapsIt()
    {
        final BoundingBox banque = new BoundingBox(0, 76, 0, 20, 95, 20);
        assertTrue(PlacementOverlap.memesColonnes(new BoundingBox(10, 40, 10, 30, 58, 30), banque));
        assertFalse(PlacementOverlap.memesColonnes(new BoundingBox(21, 76, 0, 40, 95, 20), banque));
    }
}
