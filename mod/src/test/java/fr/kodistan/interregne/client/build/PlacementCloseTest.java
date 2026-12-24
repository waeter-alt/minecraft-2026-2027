package fr.kodistan.interregne.client.build;

import fr.kodistan.interregne.client.build.PlacementClose.Suite;
import fr.kodistan.interregne.colony.UniqueHuts;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.junit.jupiter.api.Assertions.assertNull;

class PlacementCloseTest
{
    /** R7 : plus rien ne ferme la vue à la place du joueur ; il n'y a que « le fantôme revient » ou « on regarde ». */
    @Test
    void aucuneSuiteNeFermeLaVue()
    {
        assertEquals(java.util.List.of(Suite.REGARDER, Suite.ENCORE), java.util.List.of(Suite.values()), "une suite qui ferme la vue a été ajoutée : Duncan n'en veut pas (R7)");
    }

    @Test
    void unBatimentUniqueSeRegardeSansFantome()
    {
        assertEquals(7, UniqueHuts.ids().size(), "la liste des bâtiments uniques a changé : relire ce test");
        for (final String id : UniqueHuts.ids())
        {
            assertEquals(Suite.REGARDER, PlacementClose.apres(id, null, 1, 0), id);
        }
        assertEquals(Suite.REGARDER, PlacementClose.apres("townhall", "townhall", 1, 0), "la fondation");
        assertEquals(Suite.REGARDER, PlacementClose.apres("depot_regional", "lumberjack", 1, 0), "pendant une autre étape");
    }

    @Test
    void lesAutresBatimentsSEnchainent()
    {
        for (final String id : new String[] {"residence", "lumberjack", "farmer", "cook", "mine_couronnes"})
        {
            assertTrue(!UniqueHuts.isUnique(id), id + " est devenu unique : relire ce test");
            assertEquals(Suite.ENCORE, PlacementClose.apres(id, null, 1, 0), id);
            assertEquals(Suite.ENCORE, PlacementClose.apres(id, null, 1, 3), id);
        }
        assertEquals(Suite.ENCORE, PlacementClose.apres("residence", "lumberjack", 1, 0), "pendant une autre étape");
    }

    @Test
    void leBatimentDeLEtapeSeRegarde()
    {
        for (final String id : new String[] {"lumberjack", "farmer", "warehouse"})
        {
            assertEquals(Suite.REGARDER, PlacementClose.apres(id, id, 1, 0), id);
        }
    }

    @Test
    void lesHabitationsSEnchainentJusquALaCinquieme()
    {
        for (int placed = 0; placed < 4; placed++)
        {
            assertEquals(Suite.ENCORE, PlacementClose.apres("residence", "residence", 5, placed), "habitation n° " + (placed + 1));
        }
        assertEquals(Suite.REGARDER, PlacementClose.apres("residence", "residence", 5, 4), "5e habitation");
        // Already more than asked (a 6th while the 5 are being built): nothing left to place
        assertEquals(Suite.REGARDER, PlacementClose.apres("residence", "residence", 5, 7));
    }

    @Test
    void lesDecorationsSEnchainentSaufLaPremiereDuTuto()
    {
        assertEquals(Suite.ENCORE, PlacementClose.apres(null, "lumberjack", 1, 0));
        assertEquals(Suite.ENCORE, PlacementClose.apres("", null, 1, 0, false));
        assertEquals(Suite.REGARDER, PlacementClose.apres(null, null, 1, 0, true));
        assertEquals(Suite.REGARDER, PlacementClose.apres("", null, 1, 0, true));
        // A hut placed meanwhile keeps its own rule
        assertEquals(Suite.ENCORE, PlacementClose.apres("residence", null, 1, 0, true));
        assertEquals(Suite.ENCORE, PlacementClose.apres("residence", "residence", 5, 1, true));
    }

    @Test
    void theHousesSeriesIsCountedInTheBuildMode()
    {
        assertEquals("Habitations : 0 / 5", PlacementClose.serie("residence", "Maison", "residence", 5, 0));
        assertEquals("Habitations : 1 / 5", PlacementClose.serie("residence", "Maison", "residence", 5, 1));
        assertEquals("Habitations : 5 / 5", PlacementClose.serie("residence", "Maison", "residence", 5, 7), "jamais plus que demandé");
        assertNull(PlacementClose.dock("residence", "residence", 5, 0), "la première : aucune consigne");
        assertEquals("Encore 4", PlacementClose.dock("residence", "residence", 5, 1));
        assertEquals("Encore une", PlacementClose.dock("residence", "residence", 5, 4));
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
        // 40 blocks from everything: still fine; 45: the warning
        assertNull(PlacementClose.loin(ghost, java.util.List.of(new int[] {60, 5})));
        assertEquals("Loin de ta ville", PlacementClose.loin(ghost, java.util.List.of(new int[] {55, 5})));
        assertNull(PlacementClose.loin(ghost, java.util.List.of()));
    }
}
