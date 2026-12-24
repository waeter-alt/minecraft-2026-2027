package fr.kodistan.interregne.client.build;

import net.minecraft.core.BlockPos;
import net.minecraft.world.level.levelgen.structure.BoundingBox;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

class PlacementCheckTest
{
    @Test
    void theFootprintIsTakenAroundTheHutBlock()
    {
        final BoundingBox box = PlacementCheck.footprint(new BlockPos(1000, 64, -2000), new BlockPos(-5, -1, -4), new BlockPos(6, 9, 7));
        assertEquals(new BoundingBox(995, 63, -2004, 1006, 73, -1993), box);
    }

    @Test
    void aSpotNextToAFarHutIsTouchedAndTheOriginIsNot()
    {
        final BoundingBox hut = PlacementCheck.footprint(new BlockPos(1000, 64, -2000), new BlockPos(-5, -1, -4), new BlockPos(6, 9, 7));
        assertTrue(new BoundingBox(1004, 64, -1995, 1014, 70, -1985).intersects(hut), "la maison posée contre l'hôtel de ville le touche");
        assertFalse(new BoundingBox(-3, 60, -3, 4, 70, 4).intersects(hut), "un chantier près de l'origine du monde ne touche pas une hutte lointaine");
    }

    /** Tour 1, E3: the points MineColonies tests for « inside the colony », so the build mode says the same. */
    @Test
    void theServersPointsAreSampledFromTheSecondBlock()
    {
        final java.util.List<int[]> points = PlacementCheck.pointsServeur(0, 20, 100, 110);
        assertEquals(2, points.size());
        assertEquals(1, points.get(0)[0]);
        assertEquals(101, points.get(0)[1]);
        assertEquals(17, points.get(1)[0]);
        assertTrue(PlacementCheck.pointsServeur(5, 6, 5, 6).isEmpty());
    }

    @Test
    void theFirstRedLineIsTheReason()
    {
        final java.util.List<PlacementCheck.Row> rows = java.util.List.of(
          new PlacementCheck.Row(fr.kodistan.interregne.client.ui.Ui.State.OK, "Dans ta ville"),
          new PlacementCheck.Row(fr.kodistan.interregne.client.ui.Ui.State.WAIT, "Terres pas encore chargées"),
          new PlacementCheck.Row(fr.kodistan.interregne.client.ui.Ui.State.BAD, "Touche : Banque régionale"),
          new PlacementCheck.Row(fr.kodistan.interregne.client.ui.Ui.State.BAD, "Un seul par ville : déjà construit"));
        assertEquals("Touche : Banque régionale", PlacementCheck.refus(rows));
        assertEquals(null, PlacementCheck.refus(rows.subList(0, 2)));
    }

    /** « Touche : Entrepôt » over free grass: the room kept for its last level, which nothing showed. */
    @Test
    void leRefusDitQuandCEstLaPlaceGardee()
    {
        assertEquals("Entrepôt", PlacementCheck.touche("Entrepôt", true, true));
        assertEquals("Entrepôt (place gardée pour l'agrandir)", PlacementCheck.touche("Entrepôt", false, true));
        assertEquals("Entrepôt, une fois agrandi", PlacementCheck.touche("Entrepôt", false, false));
    }

    @Test
    void theLevelPlateSaysOneBlockInTheSingular()
    {
        assertEquals("Le sol sera aplani : 1 bloc", PlacementCheck.aplani(1));
        assertEquals("Le sol sera aplani : 37 blocs", PlacementCheck.aplani(37));
    }

    @Test
    void theTutorialsFirstLookTakesInTheWholeTown()
    {
        final BlockPos centre = new BlockPos(0, 64, 0);
        assertEquals(60.0, BuildMode.vueVille(centre, java.util.List.of(centre)));
        assertEquals(60 + 30 * 1.3, BuildMode.vueVille(centre, java.util.List.of(centre, new BlockPos(30, 64, 0), new BlockPos(-10, 64, 10))), 1e-9);
        assertEquals(110.0, BuildMode.vueVille(centre, java.util.List.of(new BlockPos(200, 64, 0))));
    }
}
