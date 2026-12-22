package fr.kodistan.interregne.client.build;

import fr.kodistan.interregne.client.build.PlacementClose.Outcome;
import fr.kodistan.interregne.colony.UniqueHuts;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.junit.jupiter.api.Assertions.assertNull;

class PlacementCloseTest
{
    @Test
    void outsideTheTutorialEveryUniqueBuildingCloses()
    {
        assertEquals(6, UniqueHuts.ids().size(), "la liste des bâtiments uniques a changé : relire ce test");
        for (final String id : UniqueHuts.ids())
        {
            final Outcome expected = PlacementClose.TOWN_HALL.equals(id) ? Outcome.FOUNDING : Outcome.CLOSE;
            assertEquals(expected, PlacementClose.after(id, null, 1, 0), id);
        }
    }

    @Test
    void outsideTheTutorialOtherBuildingsStay()
    {
        for (final String id : new String[] {"residence", "lumberjack", "farmer", "cook", "mine_couronnes"})
        {
            assertTrue(!UniqueHuts.isUnique(id), id + " est devenu unique : relire ce test");
            assertEquals(Outcome.STAY, PlacementClose.after(id, null, 1, 0), id);
            assertEquals(Outcome.STAY, PlacementClose.after(id, null, 1, 3), id);
        }
    }

    @Test
    void theTownHallNeverArmsTheDelay()
    {
        assertEquals(Outcome.FOUNDING, PlacementClose.after("townhall", null, 1, 0));
        assertEquals(Outcome.FOUNDING, PlacementClose.after("townhall", "townhall", 1, 0));
    }

    @Test
    void theStepsBuildingCloses()
    {
        assertEquals(Outcome.CLOSE, PlacementClose.after("lumberjack", "lumberjack", 1, 0));
        assertEquals(Outcome.CLOSE, PlacementClose.after("farmer", "farmer", 1, 0));
        assertEquals(Outcome.CLOSE, PlacementClose.after("warehouse", "warehouse", 1, 0));
    }

    @Test
    void theHabitationsStayOpenUntilTheFifth()
    {
        for (int placed = 0; placed < 4; placed++)
        {
            assertEquals(Outcome.STAY, PlacementClose.after("residence", "residence", 5, placed), "habitation n° " + (placed + 1));
        }
        assertEquals(Outcome.CLOSE, PlacementClose.after("residence", "residence", 5, 4), "5e habitation");
        // Already more than asked (a 6th while the 5 are being built): nothing left to place
        assertEquals(Outcome.CLOSE, PlacementClose.after("residence", "residence", 5, 7));
    }

    @Test
    void anotherBuildingDuringAStepFollowsTheGeneralRule()
    {
        assertEquals(Outcome.STAY, PlacementClose.after("residence", "lumberjack", 1, 0));
        assertEquals(Outcome.CLOSE, PlacementClose.after("depot_regional", "lumberjack", 1, 0));
    }

    @Test
    void noBuildingStays()
    {
        assertEquals(Outcome.STAY, PlacementClose.after(null, "lumberjack", 1, 0));
        assertEquals(Outcome.STAY, PlacementClose.after("", null, 1, 0));
    }

    /** Tuto-interface: the first decoration of the tutorial closes the mode; outside that step they are placed in a row. */
    @Test
    void aPlanWithoutHutClosesOnlyWhileTheTutorialWaitsForTheDecoration()
    {
        assertEquals(Outcome.CLOSE, PlacementClose.after(null, null, 1, 0, true));
        assertEquals(Outcome.CLOSE, PlacementClose.after("", null, 1, 0, true));
        assertEquals(Outcome.STAY, PlacementClose.after(null, null, 1, 0, false));
        // A hut placed meanwhile keeps its own rule
        assertEquals(Outcome.STAY, PlacementClose.after("residence", null, 1, 0, true));
        assertEquals(Outcome.STAY, PlacementClose.after("residence", "residence", 5, 1, true));
        assertEquals(Outcome.FOUNDING, PlacementClose.after(PlacementClose.TOWN_HALL, null, 1, 0, true));
    }

    @Test
    void theHousesSeriesIsCountedInTheBuildMode()
    {
        assertEquals("Habitations : 0 / 5", PlacementClose.serie("residence", "Maison", "residence", 5, 0));
        assertEquals("Habitations : 1 / 5", PlacementClose.serie("residence", "Maison", "residence", 5, 1));
        assertEquals("Habitations : 5 / 5", PlacementClose.serie("residence", "Maison", "residence", 5, 7), "jamais plus que demandé");
        assertNull(PlacementClose.dock("residence", "residence", 5, 0), "la première : « Clique pour poser »");
        assertEquals("Encore 4 : clique pour poser", PlacementClose.dock("residence", "residence", 5, 1));
        assertEquals("Encore une : clique pour poser", PlacementClose.dock("residence", "residence", 5, 4));
        assertNull(PlacementClose.dock("residence", "residence", 5, 5));
        assertNull(PlacementClose.dock("farmer", "residence", 5, 2));
        assertEquals(null, PlacementClose.serie("residence", "Maison", "warehouse", 1, 0), "une autre tâche : pas de compteur");
        assertEquals(null, PlacementClose.serie("warehouse", "Entrepôt", "warehouse", 1, 0), "un seul demandé : pas de série");
        assertEquals(null, PlacementClose.serie(null, "Chemin", "residence", 5, 0));
    }

    @Test
    void loinSeMesureAuBatimentFiniLePlusProche()
    {
        final int[] ghost = {100, 0, 110, 10};
        // Beside the warehouse, 90 blocks from the town hall: no warning (naif-5b, 050)
        assertNull(PlacementClose.loin(ghost, java.util.List.of(new int[] {0, 0}, new int[] {115, 5})));
        // 40 blocks from everything: still fine; 45: the warning, rounded to 5
        assertNull(PlacementClose.loin(ghost, java.util.List.of(new int[] {60, 5})));
        assertEquals("Loin de ta ville : 45 blocs", PlacementClose.loin(ghost, java.util.List.of(new int[] {55, 5})));
        assertNull(PlacementClose.loin(ghost, java.util.List.of()));
    }
}
