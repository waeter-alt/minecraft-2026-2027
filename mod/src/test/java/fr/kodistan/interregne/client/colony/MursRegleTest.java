package fr.kodistan.interregne.client.colony;

import fr.kodistan.interregne.client.colony.MursRegle.Main;
import org.junit.jupiter.api.Test;

import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

class MursRegleTest
{
    @Test
    void anEmptyHandOpensAFinishedBuilding()
    {
        assertTrue(MursRegle.ouvre(true, false, false, Main.VIDE, true, false, false));
    }

    @Test
    void theWandOpensAnyBuildingButNotTheGround()
    {
        assertTrue(MursRegle.ouvre(true, false, false, Main.BAGUETTE, true, false, false), "la banque, baguette en main (naif-3, 102)");
        assertFalse(MursRegle.ouvre(true, false, false, Main.BAGUETTE, true, false, true), "viser le sol : le catalogue");
        assertFalse(MursRegle.ouvre(true, true, false, Main.BAGUETTE, true, false, false), "accroupi : le catalogue");
        assertTrue(MursRegle.ouvre(true, false, false, Main.VIDE, true, false, true), "main nue : le sol de la cour ouvre aussi");
    }

    @Test
    void anythingElseHeldOpensOnlyTheBuildingTheTutorialAsks()
    {
        assertFalse(MursRegle.ouvre(true, false, false, Main.AUTRE, true, false, false), "poser un bloc contre un mur reste possible");
        assertTrue(MursRegle.ouvre(true, false, false, Main.BAGUETTE, true, true, false));
        assertTrue(MursRegle.ouvre(true, false, false, Main.AUTRE, true, true, false));
    }

    @Test
    void neverSneakingNeverOnABlockWithItsOwnUseNeverOnASite()
    {
        assertFalse(MursRegle.ouvre(true, true, false, Main.VIDE, true, true, false), "accroupi");
        assertFalse(MursRegle.ouvre(true, false, true, Main.VIDE, true, true, false), "porte, coffre, établi, bloc de hutte…");
        assertFalse(MursRegle.ouvre(true, false, false, Main.VIDE, false, true, false), "chantier pas terminé");
        assertFalse(MursRegle.ouvre(false, false, false, Main.VIDE, true, true, false), "coupé par la config");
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
