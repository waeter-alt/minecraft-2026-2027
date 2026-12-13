package fr.kodistan.interregne.music;

import net.minecraft.nbt.CompoundTag;
import org.junit.jupiter.api.Test;

import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * The city zone survives the world's save; walls, towers and boxes each count, with the margin on the walls and the
 * hysteresis everywhere.
 */
class CityZoneTest
{
    private static final String OVERWORLD = "minecraft:overworld";
    /** A diamond of walls around 0 0, a tower on its east corner, a box reaching south. */
    private static final CityZone ZONE = new CityZone(OVERWORLD,
      List.of(new CityZone.Point(0, -100), new CityZone.Point(100, 0), new CityZone.Point(0, 100), new CityZone.Point(-100, 0)),
      List.of(new CityZone.Circle(100, 0, 20)),
      List.of(new CityZone.Box(-5, 90, 5, 200)));

    @Test
    void theZoneSurvivesTheSave()
    {
        assertEquals(ZONE, CityZone.load(ZONE.save()));
        final CityZone square = CityZone.square(OVERWORLD, 3000, -75, 253);
        assertEquals(square, CityZone.load(square.save()));
    }

    @Test
    void aWorldSavedWithoutZoneHasNone()
    {
        assertNull(CityZone.load(null));
        assertNull(CityZone.load(new CompoundTag()));
        final CompoundTag empty = new CityZone(OVERWORLD, List.of(), List.of(), List.of()).save();
        assertNull(CityZone.load(empty), "a zone with nothing in it");
        final CompoundTag oldSquare = new CompoundTag();
        oldSquare.putString("dimension", OVERWORLD);
        oldSquare.putInt("radius", 200);
        assertNull(CityZone.load(oldSquare), "the old square zone: generating the city sets the new one");
    }

    @Test
    void wallsCountWithTheirMargin()
    {
        assertTrue(ZONE.contains(OVERWORLD, 0, 0, false), "the middle");
        assertTrue(ZONE.contains(OVERWORLD, -50, -50, false), "on the west-north wall");
        // Outward normal of the north-west wall: (-1, -1) / sqrt 2
        final double n = Math.sqrt(0.5);
        assertTrue(ZONE.contains(OVERWORLD, -50 - n * (CityZone.MARGIN - 0.5), -50 - n * (CityZone.MARGIN - 0.5), false), "inside the margin");
        assertFalse(ZONE.contains(OVERWORLD, -50 - n * (CityZone.MARGIN + 0.5), -50 - n * (CityZone.MARGIN + 0.5), false), "past the margin");
        assertTrue(ZONE.contains(OVERWORLD, -50 - n * (CityZone.MARGIN + 0.5), -50 - n * (CityZone.MARGIN + 0.5), true), "past it, but leaving");
        assertFalse(ZONE.contains(OVERWORLD, -50 - n * (CityZone.MARGIN + CityZone.HYSTERESIS + 0.5), -50 - n * (CityZone.MARGIN + CityZone.HYSTERESIS + 0.5), true),
          "out for good");
        assertFalse(ZONE.contains(OVERWORLD, -95, -95, false), "the countryside beside the walls, which a square around them would take in");
        assertFalse(ZONE.contains("minecraft:the_nether", 0, 0, false));
    }

    @Test
    void towersAndBoxesCountWhole()
    {
        assertTrue(ZONE.contains(OVERWORLD, 119, 0, false), "the tower's far edge");
        assertFalse(ZONE.contains(OVERWORLD, 121, 0, false));
        assertTrue(ZONE.contains(OVERWORLD, 0, 200, false), "the box's far end");
        assertFalse(ZONE.contains(OVERWORLD, 0, 200.5, false), "no margin on a box");
        assertTrue(ZONE.contains(OVERWORLD, 0, 200 + CityZone.HYSTERESIS, true), "leaving along the box");
        assertFalse(ZONE.contains(OVERWORLD, 0, 200 + CityZone.HYSTERESIS + 0.5, true));
        assertFalse(ZONE.contains(OVERWORLD, 20, 150, false), "beside the box");
    }

    @Test
    void theDistanceIsZeroInsideAndGrowsOutside()
    {
        assertEquals(0, ZONE.distance(0, 0));
        assertEquals(10, ZONE.distance(0, 210), 1e-9);
        assertEquals(10, ZONE.distance(130, 0), 1e-9, "from the tower");
    }
}
