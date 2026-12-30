package fr.kodistan.interregne.walls;

import org.junit.jupiter.api.Test;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * A wall and a road that meet, in every arrangement: the wall must never be built on a road without a gate letting it
 * through. Either the road's centre line only passes under a gate's passage, or the planner shows red and refuses the
 * trace. A silent cut (accepted trace, road under the masonry) is the bug these tests hunt.
 */
class WallRoadCrossingTest
{
    private static final WallLevels.Level LEVEL = WallLevels.of(1);
    private static final WallLayout.Claim ALWAYS = (x, z) -> true;
    /** A road is paved 7 wide: 3 each side of its centre line. */
    private static final int PAVING = 3;

    private static long key(final int x, final int z)
    {
        return WallRegistry.cell(x, z);
    }

    private static WallTrace.Point p(final int x, final int z)
    {
        return new WallTrace.Point(x, z);
    }

    /** A road's centre line and its paving, as the world holds them. */
    private static final class Road
    {
        final Set<Long> centre = new HashSet<>();
        final Set<Long> paving = new HashSet<>();

        Road line(final int x0, final int z0, final int x1, final int z1)
        {
            // Roads only go in 4 directions: a staircase hugging the straight line
            int x = x0;
            int z = z0;
            add(x, z);
            while (x != x1 || z != z1)
            {
                final long errX = Math.abs((long) (z1 - z0) * (x + Integer.signum(x1 - x) - x0) - (long) (x1 - x0) * (z - z0));
                final long errZ = Math.abs((long) (z1 - z0) * (x - x0) - (long) (x1 - x0) * (z + Integer.signum(z1 - z) - z0));
                if (x != x1 && (z == z1 || errX <= errZ))
                {
                    x += Integer.signum(x1 - x);
                }
                else
                {
                    z += Integer.signum(z1 - z);
                }
                add(x, z);
            }
            return this;
        }

        private void add(final int x, final int z)
        {
            centre.add(key(x, z));
            for (int dz = -PAVING; dz <= PAVING; dz++)
            {
                for (int dx = -PAVING; dx <= PAVING; dx++)
                {
                    paving.add(key(x + dx, z + dz));
                }
            }
        }

        /** A level-1 road is a dirt path: natural ground the probe lets through on its own. */
        boolean dirt;

        Road dirt()
        {
            dirt = true;
            return this;
        }

        WallLayout.Ground ground()
        {
            return (x, z) -> WallLayout.overRoad(new Terrain.Probe(70, !dirt && paving.contains(key(x, z)), false, true), x, z, centre::contains);
        }
    }

    private record Result(WallLayout layout, List<WallTrace.Point> gates, int cut, WallLayout.Accommodement accommodement)
    {
        boolean refused()
        {
            return layout.blocked() > 0;
        }

        @Override
        public String toString()
        {
            return "points=" + accommodement.points() + " gates=" + gates + " statuses=" + layout.gates().stream().map(WallLayout.Gate::status).toList() + " blocked=" + layout.blocked() + " roadCellsUnderMasonry=" + cut;
        }
    }

    /** Plans the wall the way the planner and the server do: the player's trace and gates, accommodated to the roads. */
    private static Result plan(final List<WallTrace.Point> points, final boolean closed, final List<WallTrace.Point> userGates, final Road road)
    {
        return plan(points, closed, userGates, road, LEVEL);
    }

    private static Result plan(final List<WallTrace.Point> points, final boolean closed, final List<WallTrace.Point> userGates, final Road road,
      final WallLevels.Level level)
    {
        final WallLayout.Accommodement a = WallLayout.accommoder(points, closed, userGates, road.centre::contains);
        final WallLayout layout = WallLayout.of(a.points(), closed, a.gates(), level, road.ground(), ALWAYS);
        return new Result(layout, a.gates(), cut(layout, road), a);
    }

    /** Road centre cells the wall would stand on: under a column, a tower or a gate that does not hold. */
    private static int cut(final WallLayout layout, final Road road)
    {
        final Set<Long> under = new HashSet<>();
        for (final WallLayout.Column column : layout.columns())
        {
            under.add(key(column.x(), column.z()));
        }
        for (final WallLayout.Tower tower : layout.towers())
        {
            for (int dx = 0; dx < tower.size(); dx++)
            {
                for (int dz = 0; dz < tower.size(); dz++)
                {
                    if (tower.covers(tower.x() + dx, tower.z() + dz))
                    {
                        under.add(key(tower.x() + dx, tower.z() + dz));
                    }
                }
            }
        }
        for (final WallLayout.Gate gate : layout.gates())
        {
            for (int along = -WallLayout.GATE_HALF; along <= WallLayout.GATE_HALF; along++)
            {
                // A gatehouse's turrets may stand on an oblique road's edge: walkers step into the passage beside them
                if (gate.status() == WallLayout.Status.OK)
                {
                    continue;
                }
                for (int across = -gate.depth(); across <= gate.depth(); across++)
                {
                    under.add(key(gate.x() + along * gate.ux() - across * gate.uz(), gate.z() + along * gate.uz() + across * gate.ux()));
                }
            }
        }
        int count = 0;
        for (final long cell : road.centre)
        {
            if (under.contains(cell))
            {
                count++;
            }
        }
        return count;
    }

    /** The one rule every arrangement must keep. */
    private static void neverSilentlyCut(final Result result)
    {
        assertTrue(result.cut() == 0 || result.refused(), "road cut by an accepted wall: " + result);
    }

    private static final List<WallTrace.Point> RING = List.of(p(-30, -30), p(30, -30), p(30, 30), p(-30, 30));

    // --- A wall traced over an existing road ---

    @Test
    void straightWallAcrossRoad()
    {
        final Result r = plan(List.of(p(-30, 0), p(30, 0)), false, List.of(), new Road().line(0, -40, 0, 40));
        assertEquals(1, r.gates().size(), r.toString());
        assertTrue(!r.refused() && r.cut() == 0, r.toString());
    }

    @Test
    void ringRoadPassesThrough()
    {
        final Result r = plan(RING, true, List.of(), new Road().line(0, -50, 0, 50));
        assertEquals(2, r.gates().size(), r.toString());
        assertTrue(!r.refused() && r.cut() == 0, r.toString());
    }

    /** The road gone, the standing wall keeps its gate; a road that crosses elsewhere still gets its own. */
    @Test
    void standingWallKeepsTheGateOfARoadGone()
    {
        final WallLayout.Accommodement a = plan(RING, true, List.of(), new Road().line(0, -50, 0, 0)).accommodement();
        assertEquals(1, a.gates().size());
        assertTrue(WallLayout.passent(a.points(), true, a.gates(), cell -> false));
        assertTrue(WallLayout.passent(a.points(), true, a.gates(), new Road().line(0, -50, 0, 0).centre::contains));
        assertTrue(!WallLayout.passent(a.points(), true, a.gates(), new Road().line(0, 50, 0, 0).centre::contains));
    }

    @Test
    void ringRoadStopsInside()
    {
        final Result r = plan(RING, true, List.of(), new Road().line(0, -50, 0, 0));
        assertEquals(1, r.gates().size(), r.toString());
        assertTrue(!r.refused() && r.cut() == 0, r.toString());
    }

    @Test
    void ringRoadAcrossTheSeam()
    {
        // The ring's first point is (-30, -30): a road through its first stretch, just past the seam
        final Result r = plan(RING, true, List.of(), new Road().line(-22, -50, -22, 50));
        assertEquals(2, r.gates().size(), r.toString());
        assertTrue(!r.refused() && r.cut() == 0, r.toString());
    }

    @Test
    void obliqueRoadAcrossStraightWall()
    {
        final Result r = plan(List.of(p(-40, 0), p(40, 0)), false, List.of(), new Road().line(-20, -40, 20, 40));
        neverSilentlyCut(r);
        assertTrue(!r.refused(), "an oblique road should still get a usable gate: " + r);
    }

    @Test
    void roadAlongASideFromACorner()
    {
        // The road runs on the wall's east side for 30 blocks: no gate lets that through, it stays red
        final Result r = plan(RING, true, List.of(), new Road().line(30, -60, 30, 0));
        neverSilentlyCut(r);
    }

    @Test
    void roadAcrossADiagonalStretch()
    {
        final Result r = plan(List.of(p(-30, -30), p(30, 30)), false, List.of(), new Road().line(0, -40, 0, 40));
        accepted(r);
        assertTrue(r.accommodement().notes().contains(WallLayout.NOTE_TRONCON), r.toString());
    }

    @Test
    void roadNearTheOpenEnd()
    {
        final Result r = plan(List.of(p(0, 0), p(40, 0)), false, List.of(), new Road().line(2, -30, 2, 30));
        accepted(r);
    }

    @Test
    void twoRoadsCloseTogether()
    {
        final Road road = new Road().line(0, -40, 0, 40).line(9, -40, 9, 40);
        final Result r = plan(List.of(p(-40, 0), p(40, 0)), false, List.of(), road);
        neverSilentlyCut(r);
    }

    @Test
    void playerGateBesideTheRoad()
    {
        final Result r = plan(List.of(p(-40, 0), p(40, 0)), false, List.of(p(5, 0)), new Road().line(0, -40, 0, 40));
        neverSilentlyCut(r);
    }

    @Test
    void wallAlongTheRoad()
    {
        final Result r = plan(List.of(p(-40, 0), p(40, 0)), false, List.of(), new Road().line(-60, 0, 60, 0));
        neverSilentlyCut(r);
        assertEquals(List.of(p(-40, 0), p(40, 0)), r.accommodement().points());
    }

    @Test
    void wallAlongTheRoadsEdge()
    {
        final Result r = plan(List.of(p(-40, 0), p(40, 0)), false, List.of(), new Road().line(-60, 3, 60, 3));
        neverSilentlyCut(r);
    }

    @Test
    void wallAlongADirtRoad()
    {
        final Result r = plan(List.of(p(-40, 0), p(40, 0)), false, List.of(), new Road().line(-60, 1, 60, 1).dirt());
        assertTrue(r.refused(), "a dirt road is a road too: " + r);
        // Laid along a road, not across it: the trace is the player's to move, never reshaped
        assertEquals(List.of(p(-40, 0), p(40, 0)), r.accommodement().points());
    }

    @Test
    void dirtRoadAcrossWall()
    {
        final Result r = plan(List.of(p(-30, 0), p(30, 0)), false, List.of(), new Road().line(0, -40, 0, 40).dirt());
        assertEquals(1, r.gates().size(), r.toString());
        assertTrue(!r.refused() && r.cut() == 0, r.toString());
    }

    @Test
    void roadAtFortyFiveDegrees()
    {
        // The road's core passes the gatehouse's turrets on the wall's faces: left open there, the wall's axis still built
        final Result r = plan(List.of(p(-40, 0), p(40, 0)), false, List.of(), new Road().line(-30, -30, 30, 30));
        accepted(r);
        assertEquals(1, r.gates().size(), r.toString());
        sealedBesideTheGates(r);
    }

    @Test
    void sixRoadsThroughARing()
    {
        final Road road = new Road().line(-15, -50, -15, 50).line(0, -50, 0, 50).line(15, -50, 15, 50);
        final Result r = plan(RING, true, List.of(), road);
        assertEquals(6, r.gates().size(), r.toString());
        neverSilentlyCut(r);
        // The roads' gates are the roads': they are not among the five a wall may have, and cost nothing
        assertTrue(!r.refused() && r.cut() == 0, "six roads, six gates, none past a limit: " + r);
        assertEquals(0, r.layout().ownGates());
        assertEquals(0, r.layout().gatesCost(LEVEL));
    }

    @Test
    void roadInsideTheRingNeverTouchesIt()
    {
        final Result r = plan(RING, true, List.of(), new Road().line(-10, 0, 10, 0));
        assertEquals(0, r.gates().size(), r.toString());
        assertTrue(!r.refused() && r.cut() == 0, r.toString());
    }


    // --- The game moves or adds towers so a road always gets its gate (accommodation) ---

    /** Accepted as it stands: nothing red, no road cell under the masonry. */
    private static void accepted(final Result result)
    {
        assertTrue(!result.refused() && result.cut() == 0, "the road should have been let through: " + result);
    }

    /** Beside each gate the wall's axis is still masonry: the road's core left open on the faces never opens a way round the gate. */
    private static void sealedBesideTheGates(final Result result)
    {
        final Set<Long> built = new HashSet<>();
        for (final WallLayout.Column column : result.layout().columns())
        {
            built.add(key(column.x(), column.z()));
        }
        for (final WallLayout.Gate gate : result.layout().gates())
        {
            for (int along = WallLayout.GATE_HALF + 1; along <= WallLayout.GATE_HALF + 3; along++)
            {
                for (final int side : new int[] {-1, 1})
                {
                    final int x = gate.x() + side * along * gate.ux();
                    final int z = gate.z() + side * along * gate.uz();
                    assertTrue(built.contains(key(x, z)), "no masonry on the wall's axis at " + x + "," + z + " beside the gate: " + result);
                }
            }
        }
    }

    /** Every point the game added or moved stays near a road: it never reshapes the wall away from one. */
    private static void bounded(final List<WallTrace.Point> before, final Result result, final Road road)
    {
        for (final WallTrace.Point point : result.accommodement().points())
        {
            if (before.contains(point))
            {
                continue;
            }
            int nearest = Integer.MAX_VALUE;
            for (final long cell : road.centre)
            {
                nearest = Math.min(nearest, Math.max(Math.abs((int) (cell >> 32) - point.x()), Math.abs((int) cell - point.z())));
            }
            assertTrue(nearest <= WallLayout.MAX_DEPLACEMENT, point + " moved " + nearest + " blocks from any road: " + result);
        }
    }

    /** Accommodating the accommodated trace again changes nothing. */
    private static void idempotent(final boolean closed, final List<WallTrace.Point> userGates, final Road road, final Result result)
    {
        final WallLayout.Accommodement again = WallLayout.accommoder(result.accommodement().points(), closed, userGates, road.centre::contains);
        assertEquals(result.accommodement().points(), again.points(), "a second pass moved the trace again");
        assertEquals(result.accommodement().gates(), again.gates(), "a second pass moved the gates again");
    }

    /** A ring of 64 points, 20 blocks apart, around (0, 0): the most a player may trace. */
    private static List<WallTrace.Point> ring64()
    {
        final List<WallTrace.Point> ring = new ArrayList<>();
        for (int k = 0; k < 16; k++)
        {
            ring.add(p(-160 + 20 * k, -160));
        }
        for (int k = 0; k < 16; k++)
        {
            ring.add(p(160, -160 + 20 * k));
        }
        for (int k = 0; k < 16; k++)
        {
            ring.add(p(160 - 20 * k, 160));
        }
        for (int k = 0; k < 16; k++)
        {
            ring.add(p(-160, 160 - 20 * k));
        }
        return ring;
    }

    private static final Road THROUGH_THE_CORNER = new Road().line(50, -70, 10, 10);

    @Test
    void roadThroughACornerGetsAGate()
    {
        final Result r = plan(RING, true, List.of(), THROUGH_THE_CORNER);
        accepted(r);
        assertTrue(r.gates().size() >= 1, r.toString());
        assertTrue(r.accommodement().notes().contains(WallLayout.NOTE_PORTE), r.toString());
        bounded(RING, r, THROUGH_THE_CORNER);
    }

    @Test
    void roadOnATowerMidStretch()
    {
        final List<WallTrace.Point> trace = List.of(p(-40, 0), p(0, 0), p(40, 0));
        final Road road = new Road().line(0, -40, 0, 40);
        final Result r = plan(trace, false, List.of(), road);
        accepted(r);
        assertEquals(1, r.gates().size(), r.toString());
        bounded(trace, r, road);
    }

    @Test
    void roadAtFortyFiveDegreesThroughACorner()
    {
        // A staircase road at 45 degrees (the game's roads only go in 4 directions) onto the ring's corner
        final Road road = new Road().line(60, -60, 0, 0);
        final Result r = plan(RING, true, List.of(), road);
        accepted(r);
        assertEquals(1, r.gates().size(), r.toString());
        sealedBesideTheGates(r);
        bounded(RING, r, road);
        idempotent(true, List.of(), road, r);
    }

    @Test
    void twoRoadsNineApartOnACorner()
    {
        final Road road = new Road().line(50, -70, 10, 10).line(59, -70, 19, 10);
        final Result r = plan(RING, true, List.of(), road);
        neverSilentlyCut(r);
        accepted(r);
        bounded(RING, r, road);
    }

    @Test
    void twoRoadsAroundOneTower()
    {
        final List<WallTrace.Point> trace = List.of(p(-40, 0), p(0, 0), p(40, 0));
        final Road road = new Road().line(-7, -40, -7, 40).line(7, -40, 7, 40);
        final Result r = plan(trace, false, List.of(), road);
        accepted(r);
        assertEquals(2, r.gates().size(), r.toString());
        bounded(trace, r, road);
    }

    @Test
    void openWallEndingOnTheRoad()
    {
        final List<WallTrace.Point> trace = List.of(p(0, 0), p(0, 40), p(40, 40));
        final Road road = new Road().line(-30, 0, 30, 0);
        final Result r = plan(trace, false, List.of(), road);
        accepted(r);
        bounded(trace, r, road);
    }

    @Test
    void closedSeamOnTheRoad()
    {
        // The ring's first point, where it closes, stands on the road
        final List<WallTrace.Point> seam = List.of(p(0, -30), p(30, -30), p(30, 30), p(-30, 30), p(-30, -30));
        final Road road = new Road().line(0, -50, 0, 50);
        final Result r = plan(seam, true, List.of(), road);
        accepted(r);
        assertEquals(2, r.gates().size(), r.toString());
        bounded(seam, r, road);
    }

    @Test
    void playerGateOnTheRoadIsNotDoubled()
    {
        final Result r = plan(List.of(p(-40, 0), p(40, 0)), false, List.of(p(1, 0)), new Road().line(0, -40, 0, 40));
        accepted(r);
        assertEquals(List.of(p(1, 0)), r.gates(), r.toString());
    }

    @Test
    void sixtyFourPointsWithACornerOnTheRoad()
    {
        final List<WallTrace.Point> trace = ring64();
        assertEquals(WallLayout.MAX_POINTS, trace.size());
        assertNull(WallLayout.tailleRefusee(trace.size(), true, 0), "a 64-point trace is the player's right");
        final Road road = new Road().line(180, -200, 120, -80);
        final Result r = plan(trace, true, List.of(), road);
        accepted(r);
        assertTrue(r.accommodement().points().size() > WallLayout.MAX_POINTS, "the points added are on top of the player's 64: " + r);
        bounded(trace, r, road);
        // The upgrade sends the player's trace again: accommodated the same way, accepted at level 2
        accepted(plan(trace, true, List.of(), road, WallLevels.of(2)));
    }

    @Test
    void traceSizeChecksTheDrawingOnly()
    {
        assertNull(WallLayout.tailleRefusee(2, false, 0));
        assertNotNull(WallLayout.tailleRefusee(1, false, 0));
        assertNotNull(WallLayout.tailleRefusee(2, true, 0));
        assertNotNull(WallLayout.tailleRefusee(WallLayout.MAX_POINTS + 1, true, 0));
        assertEquals("Tracé trop long : 64 points au plus.", WallLayout.tailleRefusee(WallLayout.MAX_POINTS + 1, false, 0));
    }

    @Test
    void accommodatedTraceHoldsAtEveryLevel()
    {
        final List<WallTrace.Point> tower = List.of(p(-40, 0), p(0, 0), p(40, 0));
        final Road straight = new Road().line(0, -40, 0, 40);
        for (int level = 1; level <= WallLevels.MAX; level++)
        {
            accepted(plan(RING, true, List.of(), THROUGH_THE_CORNER, WallLevels.of(level)));
            accepted(plan(tower, false, List.of(), straight, WallLevels.of(level)));
            accepted(plan(List.of(p(-30, -30), p(30, 30)), false, List.of(), straight, WallLevels.of(level)));
        }
    }

    @Test
    void accommodationIsIdempotent()
    {
        idempotent(true, List.of(), THROUGH_THE_CORNER, plan(RING, true, List.of(), THROUGH_THE_CORNER));
        final Road straight = new Road().line(0, -40, 0, 40);
        idempotent(false, List.of(), straight, plan(List.of(p(-40, 0), p(0, 0), p(40, 0)), false, List.of(), straight));
        idempotent(false, List.of(), straight, plan(List.of(p(-30, -30), p(30, 30)), false, List.of(), straight));
        final Road edge = new Road().line(-60, 3, 60, 3);
        idempotent(false, List.of(), edge, plan(List.of(p(-40, 0), p(40, 0)), false, List.of(), edge));
        final Road far = new Road().line(180, -200, 120, -80);
        idempotent(true, List.of(), far, plan(ring64(), true, List.of(), far));
    }

    @Test
    void noRoadLeavesTheTraceAlone()
    {
        final WallLayout.Accommodement a = WallLayout.accommoder(RING, true, List.of(p(0, -30)), cell -> false);
        assertEquals(RING, a.points());
        assertEquals(List.of(p(0, -30)), a.gates());
        assertTrue(a.notes().isEmpty(), a.notes().toString());
    }

    @Test
    void aStraightCrossingIsKeptAsItIs()
    {
        final List<WallTrace.Point> trace = List.of(p(-30, 0), p(30, 0));
        final Result r = plan(trace, false, List.of(), new Road().line(0, -40, 0, 40));
        assertEquals(trace, r.accommodement().points());
        assertEquals(List.of(WallLayout.NOTE_PORTE), r.accommodement().notes());
    }

    /** The planner's rule for this trace, worked out as it aims: the stretches left once the roads have their gates. */
    private static boolean attendue(final boolean neuve, final List<WallTrace.Point> points, final boolean closed, final List<WallTrace.Point> duJoueur, final Road road)
    {
        final Result r = plan(points, closed, duJoueur, road);
        return WallLayout.porteAttendue(neuve, closed, duJoueur, r.gates(), pans(r, road));
    }

    private static List<WallTrace.Point> pans(final Result r, final Road road)
    {
        return r.layout().pans(r.gates(), LEVEL, road.ground(), ALWAYS);
    }

    @Test
    void uneMurailleNeuveEtFermeeAttendLaPorteDuJoueur()
    {
        final List<WallTrace.Point> carre = List.of(p(0, 0), p(60, 0), p(60, 60), p(0, 60));
        final Road aucune = new Road();
        assertTrue(attendue(true, carre, true, List.of(), aucune));
        assertTrue(!attendue(true, carre, true, List.of(p(30, 0)), aucune), "sa porte est posée");
        assertTrue(!attendue(true, carre, false, List.of(), aucune), "un mur ouvert se contourne");
        assertTrue(!attendue(false, carre, true, List.of(), aucune), "une muraille déjà bâtie garde ses portes");
        // A road through the north side gets its own gate: the player's is still his to choose
        final Road route = new Road().line(30, -40, 30, 30);
        assertEquals(1, plan(carre, true, List.of(), route).gates().size());
        assertTrue(attendue(true, carre, true, List.of(), route));
        // Only diagonals, no road: no way through at all, the wall waits (and the planner says no stretch is long enough)
        final List<WallTrace.Point> losange = List.of(p(0, 0), p(40, 40), p(0, 80), p(-40, 40));
        assertTrue(pans(plan(losange, true, List.of(), aucune), aucune).isEmpty());
        assertTrue(attendue(true, losange, true, List.of(), aucune));
    }

    @Test
    void leSeulPanDroitPrisParUneRouteNeBloquePasLaMuraille()
    {
        // One straight side just long enough for a gate, a road through its middle; the two other sides are diagonals
        final List<WallTrace.Point> triangle = List.of(p(0, 0), p(20, 0), p(10, 45));
        final Road route = new Road().line(10, -40, 10, 12);
        final Result r = plan(triangle, true, List.of(), route);
        assertTrue(!r.refused(), r.toString());
        assertEquals(1, r.gates().size(), r.toString());
        final Road aucune = new Road();
        assertTrue(!pans(plan(triangle, true, List.of(), aucune), aucune).isEmpty(), "sans la route, ce pan prend une porte");
        assertTrue(pans(r, route).isEmpty(), "la route a pris le seul pan");
        assertTrue(!attendue(true, triangle, true, List.of(), route), "« Bâtir » est permis");
        assertTrue(attendue(true, triangle, true, List.of(), new Road()));
    }
}
