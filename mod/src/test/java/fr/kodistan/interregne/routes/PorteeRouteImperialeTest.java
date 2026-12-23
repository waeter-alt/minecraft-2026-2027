package fr.kodistan.interregne.routes;

import fr.kodistan.interregne.cite.CiteGenerator;
import fr.kodistan.interregne.cite.CitePlan;
import fr.kodistan.interregne.colony.FondationLimites;
import fr.kodistan.interregne.music.CityZone;
import fr.kodistan.interregne.routes.plan.HeightField;
import fr.kodistan.interregne.routes.plan.RoutePlan;
import fr.kodistan.interregne.routes.plan.RoutePlanner;
import fr.kodistan.interregne.walls.Walls;
import net.minecraft.core.BlockPos;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.condition.EnabledIfEnvironmentVariable;

import java.lang.management.ManagementFactory;
import java.lang.management.MemoryMXBean;
import java.lang.reflect.Field;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.concurrent.atomic.AtomicLong;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * Every town the founding rules allow reaches the imperial city by road (routes-citadelle, conception 1.2): a town hall at the
 * kingdom's radius, its wall gate pushed to the farthest a wall may reach, still stands within the imperial reach of where the
 * routes end, past the south bridge. The city is the real plan's zone, set at the origin.
 */
class PorteeRouteImperialeTest
{
    private static final String OW = "minecraft:overworld";
    private static final int GROUND = 70;
    /** {@code cite.marge}: its default and its greatest value. */
    private static final int[] MARGES = {120, 512};
    /** N, E, W, S-E, N-E, as unit steps. */
    private static final double[][] DIRECTIONS = {{0, -1}, {1, 0}, {-1, 0}, {Math.sqrt(0.5), Math.sqrt(0.5)}, {Math.sqrt(0.5), -Math.sqrt(0.5)}};

    private static CityZone cite()
    {
        return CiteGenerator.musicZone(CitePlan.load(), OW, 0, 0);
    }

    private static int distCentreArrivee(final CityZone zone, final int marge)
    {
        final int[] end = RouteCite.bridgeEnd(zone, marge);
        final double[] c = FondationLimites.centre(zone);
        return (int) Math.ceil(Math.hypot(end[0] - c[0], end[1] - c[1]));
    }

    @Test
    void theWallReachIsTheWallsOne() throws ReflectiveOperationException
    {
        final Field reach = Walls.class.getDeclaredField("MAX_REACH");
        reach.setAccessible(true);
        assertEquals(reach.getInt(null), RoutePlanning.WALL_REACH, "Walls.MAX_REACH a changé : RoutePlanning.WALL_REACH doit suivre");
    }

    @Test
    void aTownAtTheKingdomsEdgeReachesTheSouthGate()
    {
        final CityZone zone = cite();
        final double[] c = FondationLimites.centre(zone);
        for (final int marge : MARGES)
        {
            final int[] end = RouteCite.bridgeEnd(zone, marge);
            final BlockPos arrivee = new BlockPos(end[0], GROUND, end[1]);
            final int portee = RoutePlanning.porteeImperiale(FondationLimites.RAYON_ROYAUME_DEFAUT, marge, distCentreArrivee(zone, marge));
            for (final double[] d : DIRECTIONS)
            {
                final double hx = c[0] + d[0] * FondationLimites.RAYON_ROYAUME_DEFAUT;
                final double hz = c[1] + d[1] * FondationLimites.RAYON_ROYAUME_DEFAUT;
                // The gate up to MAX_REACH away on each axis: every corner, the worst one included
                for (final int sx : new int[] {-1, 1})
                {
                    for (final int sz : new int[] {-1, 1})
                    {
                        final BlockPos porte = new BlockPos((int) Math.round(hx + sx * RoutePlanning.WALL_REACH), GROUND,
                          (int) Math.round(hz + sz * RoutePlanning.WALL_REACH));
                        final double vol = Math.sqrt(porte.distSqr(arrivee));
                        assertTrue(vol <= portee, "marge " + marge + ", porte " + porte.toShortString() + " : " + (int) vol + " > portée " + portee);
                        assertFalse(RoutePlanning.depasse(porte, arrivee, portee), "marge " + marge + ", porte " + porte.toShortString());
                    }
                }
            }
        }
    }

    @Test
    void theImperialReachIsLongerThanATownToTownRoute()
    {
        final CityZone zone = cite();
        final int marge = MARGES[0];
        final int portee = RoutePlanning.porteeImperiale(FondationLimites.RAYON_ROYAUME_DEFAUT, marge, distCentreArrivee(zone, marge));
        assertTrue(portee > RoutePlanning.MAX_DISTANCE, "portée impériale " + portee + " ≤ " + RoutePlanning.MAX_DISTANCE);
        // 3000 + ⌈160 √2⌉ + arrival + 200
        assertEquals(FondationLimites.RAYON_ROYAUME_DEFAUT + 227 + distCentreArrivee(zone, marge) + RoutePlanning.IMPERIAL_SLACK, portee);
    }

    @Test
    void theArrivalLegIsNeverShorterThanTheLands()
    {
        assertEquals(RoutePlanning.porteeImperiale(3000, 512, 512 + RouteCite.BUFFER), RoutePlanning.porteeImperiale(3000, 512, 0));
        assertTrue(RoutePlanning.porteeImperiale(3000, 120, 600) > RoutePlanning.porteeImperiale(3000, 120, 400));
    }

    @Test
    void depasseIsStrict()
    {
        final BlockPos a = new BlockPos(0, GROUND, 0);
        assertFalse(RoutePlanning.depasse(a, new BlockPos(3000, GROUND, 0), 3000));
        assertTrue(RoutePlanning.depasse(a, new BlockPos(3001, GROUND, 0), 3000));
    }

    /**
     * R1: time and memory of the planner over a 3400 × 3000 field with the city in it, from a far corner to the arrival.
     * Off by default (12 s budget, a few hundred MB): ROUTE_BENCH=1 ./gradlew test --tests '*PorteeRouteImperialeTest'.
     * Writes build/route-bench/portee.txt.
     */
    @Test
    @EnabledIfEnvironmentVariable(named = "ROUTE_BENCH", matches = "1")
    void bench3400x3000() throws Exception
    {
        final CityZone zone = cite();
        final int marge = MARGES[0];
        final int[] end = RouteCite.bridgeEnd(zone, marge);
        final int x0 = -1700;
        final int z0 = end[1] + 88 - 3000;
        final int w = 3400;
        final int h = 3000;
        final int ax = x0 + 100;
        final int az = z0 + 100;
        final MemoryMXBean mem = ManagementFactory.getMemoryMXBean();
        System.gc();
        final long before = mem.getHeapMemoryUsage().getUsed();
        final HeightField field = new HeightField(x0, z0, w, h);
        for (int z = z0; z < z0 + h; z++)
        {
            for (int x = x0; x < x0 + w; x++)
            {
                final int y = (int) Math.round(GROUND + 6 * Math.sin(x / 97.0) * Math.cos(z / 113.0));
                field.set(x, z, y, y, 0);
            }
        }
        RouteCite.exclude(field, zone, marge);
        final long withField = mem.getHeapMemoryUsage().getUsed();
        final AtomicLong peak = new AtomicLong(withField);
        final Thread sampler = new Thread(() -> {
            while (!Thread.currentThread().isInterrupted())
            {
                peak.accumulateAndGet(mem.getHeapMemoryUsage().getUsed(), Math::max);
                try
                {
                    Thread.sleep(5);
                }
                catch (final InterruptedException e)
                {
                    return;
                }
            }
        });
        sampler.setDaemon(true);
        sampler.start();
        final long t0 = System.nanoTime();
        final RoutePlan plan = RoutePlanner.plan(field, ax, az, end[0], end[1], RoutePlanning.IMPERIAL_BUDGET_MILLIS);
        final double ms = (System.nanoTime() - t0) / 1e6;
        sampler.interrupt();
        sampler.join();
        final double crow = Math.hypot(end[0] - ax, end[1] - az);
        final String report = String.format(
          "RouteBench portée impériale : champ %d x %d (%d colonnes), de (%d, %d) à l'arrivée (%d, %d), %.0f blocs à vol d'oiseau%n"
            + "plan : %s en %.0f ms (budget %d ms)%n"
            + "mémoire : avant %d Mo, champ %d Mo (+%d), pic pendant le calcul %d Mo (+%d depuis avant), heap max %d Mo%n",
          w, h, w * h, ax, az, end[0], end[1], crow,
          plan == null ? "AUCUNE ROUTE" : plan.length() + " cases, " + plan.count(RoutePlan.BRIDGE) + " ponts, " + plan.count(RoutePlan.TUNNEL) + " tunnels",
          ms, RoutePlanning.IMPERIAL_BUDGET_MILLIS, before >> 20, withField >> 20, (withField - before) >> 20, peak.get() >> 20, (peak.get() - before) >> 20,
          Runtime.getRuntime().maxMemory() >> 20);
        System.out.print(report);
        final Path out = Path.of("build", "route-bench");
        Files.createDirectories(out);
        Files.writeString(out.resolve("portee.txt"), report);
        assertTrue(plan != null, report);
    }
}
