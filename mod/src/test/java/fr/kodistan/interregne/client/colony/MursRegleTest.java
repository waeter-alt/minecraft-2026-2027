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
        assertTrue(MursRegle.ouvre(true, false, false, Main.VIDE, true, false));
    }

    @Test
    void anythingHeldOpensOnlyTheBuildingTheTutorialAsks()
    {
        assertFalse(MursRegle.ouvre(true, false, false, Main.BAGUETTE, true, false), "la baguette garde son usage ailleurs");
        assertFalse(MursRegle.ouvre(true, false, false, Main.AUTRE, true, false), "poser un bloc contre un mur reste possible");
        assertTrue(MursRegle.ouvre(true, false, false, Main.BAGUETTE, true, true));
        assertTrue(MursRegle.ouvre(true, false, false, Main.AUTRE, true, true));
    }

    @Test
    void neverSneakingNeverOnABlockWithItsOwnUseNeverOnASite()
    {
        assertFalse(MursRegle.ouvre(true, true, false, Main.VIDE, true, true), "accroupi");
        assertFalse(MursRegle.ouvre(true, false, true, Main.VIDE, true, true), "porte, coffre, établi, bloc de hutte…");
        assertFalse(MursRegle.ouvre(true, false, false, Main.VIDE, false, true), "chantier pas terminé");
        assertFalse(MursRegle.ouvre(false, false, false, Main.VIDE, true, true), "coupé par la config");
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
