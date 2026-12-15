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
}
