package fr.kodistan.interregne.routes;

import fr.kodistan.interregne.music.CityZone;
import fr.kodistan.interregne.routes.plan.HeightField;
import fr.kodistan.interregne.routes.plan.RoutePlan;
import fr.kodistan.interregne.routes.plan.RoutePlanner;
import org.junit.jupiter.api.Test;

import java.util.List;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * FIN-02: no road touches the imperial city's lands, and two towns on either side of the city still get one, round them.
 * The zone is the one saved in the pretest world (Couronne_vacante), the ends the two towns of the final game.
 */
class RouteCiteTest
{
    private static final String OW = "minecraft:overworld";
    private static final int MARGE = 120;
    private static final int GROUND = 70;
    /** Brumeval's and Valombre's sides of the city in the final game. */
    private static final int AX = 1063;
    private static final int AZ = 1959;
    private static final int BX = -944;
    private static final int BZ = 1968;

    private static CityZone couronneVacante()
    {
        return new CityZone(OW,
          List.of(new CityZone.Point(56, 1668), new CityZone.Point(280, 1793), new CityZone.Point(196, 2083), new CityZone.Point(56, 2118),
            new CityZone.Point(-84, 2083), new CityZone.Point(-168, 1793)),
          List.of(new CityZone.Circle(-168, 1793, 28), new CityZone.Circle(280, 1793, 28), new CityZone.Circle(-84, 2083, 28),
            new CityZone.Circle(196, 2083, 28)),
          List.of(new CityZone.Box(36, 2106, 76, 2214), new CityZone.Box(48, 2214, 64, 2235)));
    }

    /** Flat dry land over the given box, as the survey would hand it over. */
    private static HeightField flat(final int minX, final int minZ, final int maxX, final int maxZ)
    {
        final HeightField field = new HeightField(minX, minZ, maxX - minX + 1, maxZ - minZ + 1);
        for (int z = minZ; z <= maxZ; z++)
        {
            for (int x = minX; x <= maxX; x++)
            {
                field.set(x, z, GROUND, GROUND, 0);
            }
        }
        return field;
    }

    /** The field the survey covers between the two towns: the band only, or the band and the way round the city. */
    private static HeightField survey(final CityZone zone, final boolean detour)
    {
        final int half = RouteSurvey.halfWidth(Math.hypot(AX - BX, AZ - BZ));
        final int[] box = detour ? RouteCite.detour(zone, MARGE, AX, AZ, BX, BZ, half) : null;
        final HeightField field = flat(Math.min(Math.min(AX, BX) - half, box == null ? Integer.MAX_VALUE : box[0]),
          Math.min(Math.min(AZ, BZ) - half, box == null ? Integer.MAX_VALUE : box[1]),
          Math.max(Math.max(AX, BX) + half, box == null ? Integer.MIN_VALUE : box[2]),
          Math.max(Math.max(AZ, BZ) + half, box == null ? Integer.MIN_VALUE : box[3]));
        RouteCite.exclude(field, zone, MARGE);
        return field;
    }

    /** Every column of the road's footprint (centre line give or take 4) lies out of the lands. */
    private static void outOfTheLands(final CityZone zone, final RoutePlan plan)
    {
        for (int i = 0; i < plan.length(); i++)
        {
            for (int dz = -4; dz <= 4; dz++)
            {
                for (int dx = -4; dx <= 4; dx++)
                {
                    final int x = plan.x[i] + dx;
                    final int z = plan.z[i] + dz;
                    assertTrue(zone.distance(x + 0.5, z + 0.5) > MARGE, "road column " + x + ", " + z + " in the city's lands");
                }
            }
        }
    }

    @Test
    void theStraightLineCrossesTheLands()
    {
        final CityZone zone = couronneVacante();
        assertTrue(RouteCite.interdit(zone, MARGE, 56, 1960), "the city's centre");
        assertTrue(RouteCite.interdit(zone, MARGE, 56, 2235 + MARGE), "the end of the lands south of the bridge");
        assertFalse(RouteCite.interdit(zone, MARGE, AX, AZ), "Brumeval");
        assertFalse(RouteCite.interdit(zone, MARGE, BX, BZ), "Valombre");
    }

    @Test
    void withoutTheDetourTheBandHasNoWayRound()
    {
        // The band the survey used to cover (half 256) is narrower than the lands (some 800 blocks north to south)
        final CityZone zone = couronneVacante();
        assertNull(RoutePlanner.plan(survey(zone, false), AX, AZ, BX, BZ, 20_000), "no way round inside the band alone");
    }

    @Test
    void twoTownsOnEitherSideGetARoadRoundTheLands()
    {
        final CityZone zone = couronneVacante();
        final RoutePlan plan = RoutePlanner.plan(survey(zone, true), AX, AZ, BX, BZ, 20_000);
        assertNotNull(plan, "a road round the city's lands");
        outOfTheLands(zone, plan);
    }

    @Test
    void withoutTheExclusionTheRoadWouldCrossTheLands()
    {
        // Witness: the same flat country without RouteCite.exclude, the road goes straight through the city
        final CityZone zone = couronneVacante();
        final RoutePlan plan = RoutePlanner.plan(flat(-1100, 1600, 1200, 2300), AX, AZ, BX, BZ, 20_000);
        assertNotNull(plan);
        boolean crosses = false;
        for (int i = 0; i < plan.length(); i++)
        {
            crosses |= zone.distance(plan.x[i] + 0.5, plan.z[i] + 0.5) <= MARGE;
        }
        assertTrue(crosses, "without the exclusion, a flat country lets the road through the city");
    }

    @Test
    void aRoadBoundForTheCityStopsSouthOfTheBridgeOutOfTheLands()
    {
        final CityZone zone = couronneVacante();
        final int[] end = RouteCite.bridgeEnd(zone, MARGE);
        assertTrue(end[0] == 56, "on the bridge's axis, got x " + end[0]);
        assertFalse(RouteCite.interdit(zone, MARGE, end[0] + 0.5, end[1] + 0.5), "out of the lands and their shoulders");
        assertTrue(RouteCite.interdit(zone, MARGE, end[0] + 0.5, end[1] - 1.5), "right at their edge");
        assertTrue(end[1] > 2235 + MARGE, "south of the lands, got z " + end[1]);
    }

    @Test
    void aCityFarFromTheBandAsksNoDetour()
    {
        assertNull(RouteCite.detour(couronneVacante(), MARGE, 3000, -3000, 4000, -3000, 256));
        assertNull(RouteCite.detour(null, MARGE, AX, AZ, BX, BZ, 256));
    }
}
