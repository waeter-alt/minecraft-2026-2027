package fr.kodistan.interregne.music;

import net.minecraft.nbt.CompoundTag;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * The city zone survives the world's save, and the square around the walls holds them all, margin included.
 */
class CityZoneTest
{
    private static final String OVERWORLD = "minecraft:overworld";

    @Test
    void theZoneSurvivesTheSave()
    {
        final CityZone zone = new CityZone(OVERWORLD, 3000, -75, 253);
        assertEquals(zone, CityZone.load(zone.save()));
    }

    @Test
    void aWorldSavedWithoutZoneHasNone()
    {
        assertNull(CityZone.load(null));
        assertNull(CityZone.load(new CompoundTag()));
        final CompoundTag broken = new CityZone(OVERWORLD, 0, 0, 10).save();
        broken.putInt("radius", 0);
        assertNull(CityZone.load(broken), "a zero radius would silence the city everywhere");
    }

    @Test
    void theSquareHoldsWallsThatAreNotCentredOnTheFountain()
    {
        // The 80 % city's walls around a fountain in 3000 0: hexagon x -224..224, z -300..150, towers of radius 22
        final double minX = 3000 - 224 - 22;
        final double maxX = 3000 + 224 + 22;
        final double minZ = -300 - 22;
        final double maxZ = 150 + 22;
        final CityZone zone = CityZone.around(OVERWORLD, minX, minZ, maxX, maxZ);
        for (final double[] corner : new double[][] {{minX, minZ}, {maxX, minZ}, {minX, maxZ}, {maxX, maxZ}})
        {
            assertTrue(zone.contains(OVERWORLD, corner[0], corner[1], false), "corner " + corner[0] + " " + corner[1]);
            assertTrue(zone.contains(OVERWORLD, corner[0] + Math.signum(corner[0] - zone.x()) * CityZone.MARGIN,
              corner[1] + Math.signum(corner[1] - zone.z()) * CityZone.MARGIN, false), "the margin before the gate");
        }
        // In front of the south gate, where the test world spawns the player and the shooting stand's music starts
        assertTrue(zone.contains(OVERWORLD, 3000, 138, false));
        assertFalse(zone.contains(OVERWORLD, 3000, maxZ + CityZone.MARGIN + 1, false));
        assertFalse(zone.contains("minecraft:the_nether", 3000, 0, false));
    }
}
