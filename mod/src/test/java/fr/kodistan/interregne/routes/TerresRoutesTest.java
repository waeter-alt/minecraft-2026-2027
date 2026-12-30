package fr.kodistan.interregne.routes;

import fr.kodistan.interregne.routes.plan.RoutePlan;
import org.junit.jupiter.api.Test;

import java.util.Arrays;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * Where a road may lie on a town's land. The line of these tests runs east along z = 0, x = its index: town 1 holds
 * 0 to 19, town 3 holds 40 to 59, town 2 holds 80 to 99.
 */
final class TerresRoutesTest
{
    private static final int N = 100;
    private static final int[] X = java.util.stream.IntStream.range(0, N).toArray();
    private static final int[] Z = new int[N];
    private static final TerresRoutes.Terres TERRES = (x, z) -> x < 20 ? 1 : x >= 80 ? 2 : x >= 40 && x < 60 ? 3 : 0;

    private static TerresRoutes.Bout porte(final int ville)
    {
        return new TerresRoutes.Bout(ville, (x, z) -> false);
    }

    private static boolean[] interdites(final byte[] mode, final TerresRoutes.Bout a, final TerresRoutes.Bout b)
    {
        return TerresRoutes.interdites(X, Z, mode, TERRES, a, b);
    }

    private static String cellules(final boolean[] flags)
    {
        final StringBuilder out = new StringBuilder();
        for (int i = 0; i < flags.length; i++)
        {
            if (flags[i] && (i == 0 || !flags[i - 1]))
            {
                out.append(out.isEmpty() ? "" : " ").append(i).append('-');
            }
            if (flags[i] && (i == flags.length - 1 || !flags[i + 1]))
            {
                out.append(i);
            }
        }
        return out.toString();
    }

    @Test
    void onlyTheStretchFromTheBorderToTheGateIsAllowed()
    {
        assertEquals("40-59", cellules(interdites(new byte[N], porte(1), porte(2))));
    }

    @Test
    void aTownWithoutAGateIsNeverEntered()
    {
        assertEquals("0-19 40-59 80-99", cellules(interdites(new byte[N], TerresRoutes.Bout.LIBRE, TerresRoutes.Bout.LIBRE)));
        assertEquals("40-59 80-99", cellules(interdites(new byte[N], porte(1), TerresRoutes.Bout.LIBRE)));
    }

    @Test
    void theInsideOfTheWallIsClosedAndWhatLiesBehindItToo()
    {
        final TerresRoutes.Bout a = new TerresRoutes.Bout(1, (x, z) -> x >= 8 && x <= 10);
        assertEquals("8-19 40-59", cellules(interdites(new byte[N], a, porte(2))));
    }

    @Test
    void aRoadThatLeavesItsTownDoesNotComeBack()
    {
        final TerresRoutes.Terres coin = (x, z) -> x < 20 || x >= 25 && x < 30 ? 1 : 0;
        assertEquals("25-29", cellules(TerresRoutes.interdites(X, Z, new byte[N], coin, porte(1), TerresRoutes.Bout.LIBRE)));
    }

    @Test
    void aTunnelRunsUnderAnyTownButADeckDoesNot()
    {
        final byte[] mode = new byte[N];
        Arrays.fill(mode, 38, 62, RoutePlan.TUNNEL);
        assertEquals("", cellules(interdites(mode, porte(1), porte(2))));
        Arrays.fill(mode, 38, 62, RoutePlan.BRIDGE);
        assertEquals("40-59", cellules(interdites(mode, porte(1), porte(2))));
    }

    @Test
    void theWayOutTakesTheShortestBorderAndKeepsClearOfBuildings()
    {
        // The town holds columns 10 to 69 both ways; its gate opens at 40, 40, with a building right across the way east
        final int w = 80;
        final boolean[] libre = new boolean[w * w];
        final boolean[] dehors = new boolean[w * w];
        for (int i = 0; i < w * w; i++)
        {
            final int x = i % w;
            final int z = i / w;
            final boolean ville = x >= 10 && x < 70 && z >= 10 && z < 70;
            libre[i] = ville && !(x >= 50 && x <= 56 && z >= 30 && z <= 44);
            dehors[i] = !ville;
        }
        final boolean[] couloir = Couloir.tracer(w, w, libre, dehors, 40, 40, 400, 40);
        assertNotNull(couloir);
        int ouvertes = 0;
        for (int i = 0; i < w * w; i++)
        {
            assertFalse(couloir[i] && !libre[i], "a closed column is open");
            ouvertes += couloir[i] ? 1 : 0;
        }
        assertTrue(couloir[48 * w + 53], "the way goes round the building on its short side");
        assertFalse(couloir[15 * w + 15], "the far corner of the town stays closed");
        assertTrue(ouvertes < 60 * 60 / 2, "half the town is open: " + ouvertes);
    }

    @Test
    void aGateShutInHasNoWayOut()
    {
        final int w = 40;
        final boolean[] libre = new boolean[w * w];
        for (int i = 0; i < w * w; i++)
        {
            final int d = Math.max(Math.abs(i % w - 20), Math.abs(i / w - 20));
            libre[i] = d < 12 && d != 6;
        }
        final boolean[] dehors = new boolean[w * w];
        for (int i = 0; i < w * w; i++)
        {
            dehors[i] = Math.max(Math.abs(i % w - 20), Math.abs(i / w - 20)) >= 12;
        }
        assertNull(Couloir.tracer(w, w, libre, dehors, 20, 20, 400, 20));
    }

    @Test
    void theGatesOwnStretchBelongsToItsTownOnly()
    {
        final int[] attendu = new int[N];
        Arrays.fill(attendu, 0, 20, 1);
        Arrays.fill(attendu, 80, N, 2);
        assertArrayEquals(attendu, TerresRoutes.permis(X, Z, TERRES, porte(1), porte(2)));
    }

    /** Land left by a deleted town whose number was given again: the server ran out of memory on the rectangle holding both. */
    @Test
    void lesRestesDUneAncienneVilleNElargissentPasLEmprise()
    {
        final Couloir.Chunks siens = (cx, cz) -> Math.abs(cx - 8400) <= 5 && Math.abs(cz - 1250) <= 5 || cx == -290000 && cz == -350000;
        assertArrayEquals(new int[] {8395, 1245, 8405, 1255}, Couloir.emprise(siens, 8406, 1250, 8400, 1250));
        assertNull(Couloir.emprise(siens, 0, 0));
    }
}
