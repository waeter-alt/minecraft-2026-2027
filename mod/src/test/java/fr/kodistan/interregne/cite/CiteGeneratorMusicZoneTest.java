package fr.kodistan.interregne.cite;

import fr.kodistan.interregne.music.CityZone;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * The zone the generation sets for the city's theme, on the real plan: it holds the walls and every tower with the
 * margin before the gate, it is centred on the walls rather than on the fountain, and it leaves the countryside out.
 */
class CiteGeneratorMusicZoneTest
{
    private static final String DIM = "minecraft:overworld";
    private static final int X = 1000;
    private static final int Z = -2000;

    private final CitePlan plan = CitePlan.load();
    private final CityZone zone = CiteGenerator.musicZone(plan, DIM, X, Z);

    @Test
    void holdsTheWallsAndTowers()
    {
        assertEquals(DIM, zone.dimension());
        for (final double[] p : plan.hexagon)
        {
            assertTrue(zone.contains(DIM, X + p[0], Z + p[1], false), "wall corner " + p[0] + " " + p[1]);
        }
        for (final CitePlan.Tower t : plan.towers)
        {
            for (final double[] d : new double[][] {{1, 0}, {-1, 0}, {0, 1}, {0, -1}})
            {
                final double px = X + t.x() + d[0] * t.r();
                final double pz = Z + t.z() + d[1] * t.r();
                assertTrue(zone.contains(DIM, px, pz, false), "tower " + t);
                assertTrue(zone.contains(DIM, px + d[0] * (CityZone.MARGIN - 1), pz + d[1] * (CityZone.MARGIN - 1), false),
                  "the margin outside tower " + t);
            }
        }
        assertTrue(zone.contains(DIM, X, Z, false), "the fountain");
        assertFalse(zone.contains("minecraft:the_nether", X, Z, false));
    }

    @Test
    void centredOnTheWallsAndCountrysideOut()
    {
        final double[] box = plan.hexagonBounds();
        assertTrue(zone.z() < Z, "the north bastion reaches farther than the south gate: the centre is north of the fountain");
        assertTrue(zone.radius() <= Math.ceil(Math.max(box[2] - box[0], box[3] - box[1])) + CityZone.MARGIN + 50,
          "about the walls' size, not the generator's: " + zone.radius());
        assertFalse(zone.contains(DIM, X + CiteBounds.MIN_X, Z + CiteBounds.MIN_Z, false), "the countryside's corner");
        assertFalse(zone.contains(DIM, X + CiteBounds.MAX_X, Z + CiteBounds.MAX_Z, false), "the countryside's corner");
    }
}
