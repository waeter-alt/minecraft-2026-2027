package fr.kodistan.interregne.client.colony;

import org.junit.jupiter.api.Test;

import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

class MursRegleTest
{
    @Test
    void theWandOpensAnyFinishedBuildingButNotTheGround()
    {
        assertTrue(MursRegle.ouvre(true, false, false, true, true, false, false), "la banque, sceptre en main (naif-3, 102)");
        assertFalse(MursRegle.ouvre(true, false, false, true, true, false, true), "viser le sol : le catalogue");
        assertTrue(MursRegle.ouvre(true, false, false, true, true, true, true), "le sol du bâtiment que le tuto demande");
    }

    /** « la feature qui permet d'ouvrir les bâtiments de loin ne doivent être dispo qu'avec le sceptre en main » (Duncan). */
    @Test
    void withoutTheWandNoWallOpensAnythingTutorialIncluded()
    {
        for (int cas = 0; cas < 64; cas++)
        {
            assertFalse(MursRegle.ouvre((cas & 1) != 0, (cas & 2) != 0, (cas & 4) != 0, false, (cas & 8) != 0, (cas & 16) != 0, (cas & 32) != 0),
              "cas " + cas);
        }
    }

    @Test
    void neverSneakingNeverOnABlockWithItsOwnUseNeverOnASite()
    {
        assertFalse(MursRegle.ouvre(true, true, false, true, true, true, false), "accroupi : le catalogue");
        assertFalse(MursRegle.ouvre(true, false, true, true, true, true, false), "porte, coffre, établi, bloc de hutte…");
        assertFalse(MursRegle.ouvre(true, false, false, true, false, true, false), "chantier pas terminé");
        assertFalse(MursRegle.ouvre(false, false, false, true, true, true, false), "coupé par la config");
    }

    @Test
    void theBlockBelongsToTheBuildingWhoseBoxHoldsIt()
    {
        final List<int[]> boites = List.of(new int[] {0, 60, 0, 20, 80, 20}, new int[] {30, 60, 30, 25, 70, 25});
        assertEquals(0, MursRegle.batiment(boites, 5, 64, 5));
        assertEquals(1, MursRegle.batiment(boites, 27, 65, 28), "coins dans n'importe quel ordre");
        assertEquals(0, MursRegle.batiment(boites, 20, 80, 20), "bords compris");
        assertEquals(-1, MursRegle.batiment(boites, 21, 64, 5));
        assertEquals(-1, MursRegle.batiment(boites, 5, 81, 5));
    }

    @Test
    void theSmallestBoxWinsWhenTheyOverlap()
    {
        final List<int[]> boites = List.of(new int[] {0, 60, 0, 40, 80, 40}, new int[] {10, 60, 10, 15, 66, 15});
        assertEquals(1, MursRegle.batiment(boites, 12, 62, 12));
        assertEquals(0, MursRegle.batiment(boites, 30, 62, 30));
    }
}
