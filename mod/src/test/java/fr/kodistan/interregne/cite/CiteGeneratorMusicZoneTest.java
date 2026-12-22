package fr.kodistan.interregne.cite;

import fr.kodistan.interregne.music.CityZone;
import org.junit.jupiter.api.Test;

import java.util.ArrayList;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * The zone the generation sets for the city's theme, on the real plan. Duncan's rule (2026-12-12): the theme starts three
 * quarters of the way across the south gate's bridge, coming from the countryside, and stops when the player leaves the
 * city. At every other gate of the enclosure (side gates, posterns) it starts at the gate, never in the fields beside it.
 */
class CiteGeneratorMusicZoneTest
{
    private static final String DIM = "minecraft:overworld";
    private static final int X = 1000;
    private static final int Z = -2000;

    private final CitePlan plan = CitePlan.load();
    private final CityZone zone = CiteGenerator.musicZone(plan, DIM, X, Z);

    @Test
    void theBridgeIsMeasuredInThePlan()
    {
        final CitePlan.Element bridge = plan.element(CiteGenerator.BRIDGE);
        assertNotNull(bridge, "the plan's south gate bridge");
        final double[] b = bridge.shape().bounds();
        assertEquals(246, b[1], "the bridge starts at the barbican's front gate");
        assertEquals(330, b[3], "and comes down on the south bank");
        final double[] start = CiteGenerator.bridgeStart(plan);
        assertNotNull(start);
        assertEquals(330 - 0.75 * 84, start[3], 1e-9, "three quarters of 84 blocks from the bank: z 267");
        assertEquals(246, start[1], 1e-9);
    }

    @Test
    void comingFromTheCountrysideTheThemeStartsThreeQuartersAcross()
    {
        final double start = Z + CiteGenerator.bridgeStart(plan)[3];
        // Walking north along the bridge's middle, from the bank: outside until three quarters, then inside
        for (double z = Z + 335; z > start + 0.05; z -= 0.25)
        {
            assertFalse(zone.contains(DIM, X + 0.5, z, false), "before three quarters, z " + (z - Z));
        }
        assertTrue(zone.contains(DIM, X + 0.5, start, false), "at three quarters");
        boolean inside = false;
        for (double z = start; z > Z; z -= 0.5)
        {
            inside = zone.contains(DIM, X + 0.5, z, inside);
            assertTrue(inside, "never out again on the way to the fountain, z " + (z - Z));
        }
        // Each side of the deck, between the rails
        assertTrue(zone.contains(DIM, X - 6.5, start - 1, false));
        assertTrue(zone.contains(DIM, X + 7.5, start - 1, false));
        assertFalse(zone.contains(DIM, X + 0.5, start + 1, false), "one block short");
    }

    @Test
    void leavingTheCityTheThemeStopsPastTheSameLine()
    {
        final double start = Z + CiteGenerator.bridgeStart(plan)[3];
        boolean inside = true;
        double out = Double.NaN;
        for (double z = Z; z < Z + 400; z += 0.25)
        {
            inside = zone.contains(DIM, X + 0.5, z, inside);
            if (!inside)
            {
                out = z;
                break;
            }
        }
        assertEquals(start + CityZone.HYSTERESIS + 0.25, out, 0.26, "out once past the line by the hysteresis, still on the bridge");
        assertTrue(out < Z + 330, "on the bridge, before the bank");
    }

    @Test
    void everyOtherGateStartsAtTheGate()
    {
        final CiteWalls walls = new CiteWalls(plan, (x, z) -> 70);
        double cx = 0;
        double cz = 0;
        for (final double[] p : plan.hexagon)
        {
            cx += p[0] / plan.hexagon.length;
            cz += p[1] / plan.hexagon.length;
        }
        final List<String> seen = new ArrayList<>();
        for (final CiteWalls.Segment seg : walls.segments())
        {
            if (!seg.outer)
            {
                continue;
            }
            // Outward normal of this stretch
            double nx = seg.b[1] - seg.a[1];
            double nz = -(seg.b[0] - seg.a[0]);
            final double len = Math.hypot(nx, nz);
            nx /= len;
            nz /= len;
            final double[] mid = seg.at(seg.length / 2);
            if ((mid[0] - cx) * nx + (mid[1] - cz) * nz < 0)
            {
                nx = -nx;
                nz = -nz;
            }
            for (final CiteWalls.Opening o : seg.openings)
            {
                final double[] p = seg.at(o.s());
                final boolean south = Math.abs(p[0]) < 1 && p[1] > 140;
                seen.add(o.road() + (south ? " (porte sud)" : ""));
                assertTrue(zone.contains(DIM, X + p[0], Z + p[1], false), "in the gate of " + o.road());
                assertTrue(zone.contains(DIM, X + p[0] + nx * (CityZone.MARGIN - 1), Z + p[1] + nz * (CityZone.MARGIN - 1), false),
                  "just outside the gate of " + o.road());
                final boolean farther = zone.contains(DIM, X + p[0] + nx * (CityZone.MARGIN + 1), Z + p[1] + nz * (CityZone.MARGIN + 1), false);
                if (south)
                {
                    assertTrue(farther, "the barbican, beyond the south gate");
                }
                else
                {
                    assertFalse(farther, "the fields outside the gate of " + o.road());
                    assertFalse(zone.contains(DIM, X + p[0] + nx * 20, Z + p[1] + nz * 20, false), "20 blocks outside the gate of " + o.road());
                }
            }
        }
        // The south gate is drawn by PorteSud, not as an opening of the walls: the bridge tests cover it
        for (final String road : List.of("Route vers le hameau ouest", "Route vers le hameau est", "Route SO", "Route SE"))
        {
            assertTrue(seen.contains(road), "the gate of " + road + " is checked: " + seen);
        }
        System.out.println("Portes de l'enceinte : " + seen);
    }

    @Test
    void holdsTheWallsAndTowersAndLeavesTheCountrysideOut()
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
                assertTrue(zone.contains(DIM, X + t.x() + d[0] * (t.r() + CityZone.MARGIN - 1), Z + t.z() + d[1] * (t.r() + CityZone.MARGIN - 1), false),
                  "the margin outside tower " + t);
            }
        }
        assertTrue(zone.contains(DIM, X, Z, false), "the fountain");
        assertFalse(zone.contains("minecraft:the_nether", X, Z, false));
        assertFalse(zone.contains(DIM, X + CiteBounds.MIN_X, Z + CiteBounds.MIN_Z, false), "the countryside's corner");
        assertFalse(zone.contains(DIM, X + CiteBounds.MAX_X, Z + CiteBounds.MAX_Z, false), "the countryside's corner");
        assertFalse(zone.contains(DIM, X + 60, Z + 200, false), "the river beside the barbican");
    }

    @Test
    void thePalaceStartsAtTheTopOfTheSteps()
    {
        assertTrue(zone.palace().size() >= 8, "the platform's outline with the stair grafted on");
        // The stair: x -15..15, z -130 (top) to -24 (foot); its top terrace z -130..-121, flight A's last step at z -120
        assertFalse(zone.inPalace(DIM, X, Z - 78, false), "the middle of the stair is no longer the palace");
        assertFalse(zone.inPalace(DIM, X + 0.5, Z - 119.5, false), "on the last step, still outside");
        assertTrue(zone.inPalace(DIM, X + 0.5, Z - 120.5, false), "on the top terrace");
        assertTrue(zone.inPalace(DIM, X, Z - 125, false), "top of the stair");
        assertTrue(zone.inPalace(DIM, X, Z - 190, false), "the palace's front, on the platform");
        assertTrue(zone.inPalace(DIM, X + 100, Z - 160, false), "the platform, away from the avenue");
        assertFalse(zone.inPalace(DIM, X + 25, Z - 100, false), "beside the stair, below the platform: not the palace");
        assertFalse(zone.inPalace(DIM, X, Z, false), "the fountain");
        assertEquals(zone.palace(), CityZone.load(zone.save()).palace(), "the palace survives the world's saved data");
    }
}
