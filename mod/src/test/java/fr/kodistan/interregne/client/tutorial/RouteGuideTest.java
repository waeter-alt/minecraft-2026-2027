package fr.kodistan.interregne.client.tutorial;

import fr.kodistan.interregne.walls.WallTrace;
import org.junit.jupiter.api.Test;

import java.util.ArrayList;
import java.util.List;
import java.util.stream.IntStream;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

class RouteGuideTest
{
    /** 200 cells east, from the player's gate to the rival's. */
    private static final int[] X = IntStream.range(0, 200).toArray();
    private static final int[] Z = new int[200];

    @Test
    void leLongDeLaRouteVersLaRivale()
    {
        assertEquals(50 + RouteGuide.DEVANT, RouteGuide.etape(X, Z, 50, 3, 240, 0));
        assertEquals(50 + RouteGuide.DEVANT, RouteGuide.etape(X, Z, 50, 40, 240, 0), "perdu dans la forêt, elle y ramène");
        assertEquals(150 - RouteGuide.DEVANT, RouteGuide.etape(X, Z, 150, 0, -40, 0), "tracée dans l'autre sens");
    }

    @Test
    void toutDroitQuandLaRouteNAideplus()
    {
        assertEquals(-1, RouteGuide.etape(X, Z, 190, 0, 240, 0), "au bout");
        assertEquals(-1, RouteGuide.etape(X, Z, 50, 100, 240, 0), "trop loin d'elle");
        assertEquals(-1, RouteGuide.etape(X, Z, 50, 0, 50, 900), "elle mène ailleurs");
        assertEquals(-1, RouteGuide.etape(new int[0], new int[0], 0, 0, 0, 0));
    }

    private static final List<WallTrace.Point> MUR =
      List.of(new WallTrace.Point(-60, -60), new WallTrace.Point(60, -60), new WallTrace.Point(60, 60), new WallTrace.Point(-60, 60));
    private static final WallTrace.Point PORTE = new WallTrace.Point(-60, 0);

    /** The town's one gate looks west, the rival is east: the road goes round by the north, six blocks from the wall. */
    private static int[][] contourne()
    {
        final List<int[]> cells = new ArrayList<>();
        for (int x = -62; x > -66; x--) cells.add(new int[] {x, 0});
        for (int z = 0; z > -66; z--) cells.add(new int[] {-66, z});
        for (int x = -66; x < 66; x++) cells.add(new int[] {x, -66});
        for (int z = -66; z < 0; z++) cells.add(new int[] {66, z});
        for (int x = 66; x < 300; x++) cells.add(new int[] {x, 0});
        return new int[][] {cells.stream().mapToInt(c -> c[0]).toArray(), cells.stream().mapToInt(c -> c[1]).toArray()};
    }

    @Test
    void leRetourContourneLaMuraille()
    {
        final int[][] route = contourne();
        double x = 290;
        double z = 3;
        for (int pas = 0; pas < 1000 && Math.hypot(x - PORTE.x(), z - PORTE.z()) > 2; pas++)
        {
            final WallTrace.Point[] retour = RouteGuide.versLaPorte(MUR, List.of(PORTE), route[0], route[1], x, z);
            assertEquals(PORTE, retour[0]);
            final double d = Math.max(1, Math.hypot(retour[1].x() - x, retour[1].z() - z));
            x += (retour[1].x() - x) / d;
            z += (retour[1].z() - z) / d;
            assertFalse(PorteMuraille.dedans(MUR, x, z), "la flèche a mené dans la muraille en " + x + ", " + z);
        }
        assertTrue(Math.hypot(x - PORTE.x(), z - PORTE.z()) <= 2, "arrêté en " + x + ", " + z);
    }

    @Test
    void leRetourSansRouteVaDroitALaPorte()
    {
        final int[][] route = contourne();
        assertNull(RouteGuide.versLaPorte(MUR, List.of(PORTE), route[0], route[1], 0, 200), "trop loin de la route");
        assertNull(RouteGuide.versLaPorte(MUR, List.of(new WallTrace.Point(60, 0)), new int[0], new int[0], 100, 0));
    }
}
