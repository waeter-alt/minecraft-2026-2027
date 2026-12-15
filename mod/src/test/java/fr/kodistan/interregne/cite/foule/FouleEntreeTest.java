package fr.kodistan.interregne.cite.foule;

import fr.kodistan.interregne.music.CityZone;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * Who gets the crowd once the generation has set the music's zone: the zone only adds to the ways' bounds plus their
 * margin of 16, so the crowd still arrives as early at the south gate and still reaches a player on a way that runs past
 * the zone.
 */
class FouleEntreeTest
{
    private static final String DIM = "minecraft:overworld";
    private static final int MARGE = 16;
    /** Ways reaching well south of the zone, as the south gate's road does. */
    private static final int[] BORNES = {-80, -120, 80, 150};
    private static final CityZone ZONE = CityZone.square(DIM, 0, -20, 100);

    @Test
    void alwaysInsideTheWaysBoundsPlusMargin()
    {
        for (final boolean avant : new boolean[] {false, true})
        {
            for (final CityZone zone : new CityZone[] {null, ZONE})
            {
                for (int x = BORNES[0] - MARGE; x <= BORNES[2] + 1 + MARGE; x += 4)
                {
                    for (int z = BORNES[1] - MARGE; z <= BORNES[3] + 1 + MARGE; z += 4)
                    {
                        assertTrue(FouleEntree.dedans(DIM, x, z, zone, BORNES, avant), x + " " + z + " zone " + zone + " avant " + avant);
                    }
                }
                assertTrue(FouleEntree.dedans(DIM, BORNES[2] + 1 + MARGE, BORNES[3] + 1 + MARGE, zone, BORNES, avant), "the far corner");
            }
        }
    }

    @Test
    void theZoneAdds()
    {
        assertTrue(FouleEntree.dedans(DIM, -99, 0, ZONE, BORNES, false), "inside the zone, outside the ways");
        assertFalse(FouleEntree.dedans(DIM, -99, 0, null, BORNES, false), "the same spot without the zone");
        assertFalse(FouleEntree.dedans(DIM, 0, 400, ZONE, BORNES, false), "outside both");
        assertTrue(FouleEntree.dedans(DIM, 0, BORNES[3] + 1 + MARGE + CityZone.HYSTERESIS, ZONE, BORNES, true), "hysteresis kept");
        assertFalse(FouleEntree.dedans(DIM, 0, BORNES[3] + 1 + MARGE + CityZone.HYSTERESIS + 1, ZONE, BORNES, true));
    }
}
