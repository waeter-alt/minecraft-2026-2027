package fr.kodistan.interregne.client.arena;

import fr.kodistan.interregne.client.arena.InfluenceSpotlight.Rect;
import net.minecraft.world.phys.Vec3;
import org.junit.jupiter.api.Test;

import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** What the kill feed's lines step under, and who stands in a circle. */
class InfluenceSpotlightTest
{
    @Test
    void aHillIsAsTallAsTheServerSays()
    {
        final Vec3 centre = new Vec3(0, 80, 0);
        final Vec3 high = new Vec3(1, 85.5, 1);
        assertFalse(InfluenceGauge.inHill(centre, 5, 4, high), "4 blocks high");
        assertTrue(InfluenceGauge.inHill(centre, 5, 6, high), "the Abysses' hill");
    }

    @Test
    void aLineStepsUnderEveryBoxInItsWay()
    {
        final List<Rect> boxes = List.of(new Rect(100, 50, 300, 77), new Rect(200, 78, 260, 90));
        assertEquals(91, InfluenceSpotlight.dodge(new Rect(220, 54, 420, 66), boxes), "under both");
        assertEquals(40, InfluenceSpotlight.dodge(new Rect(220, 40, 420, 49), boxes), "above: stays");
        assertEquals(54, InfluenceSpotlight.dodge(new Rect(310, 54, 420, 66), boxes), "beside: stays");
    }
}
