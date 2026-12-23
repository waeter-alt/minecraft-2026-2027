package fr.kodistan.interregne.colony;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;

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
}
