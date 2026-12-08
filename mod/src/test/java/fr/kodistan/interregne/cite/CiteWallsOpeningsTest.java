package fr.kodistan.interregne.cite;

import fr.kodistan.interregne.cite.CiteCirculation.Path;
import fr.kodistan.interregne.cite.CitePlan.Geo;
import fr.kodistan.interregne.cite.CitePlan.Line;
import fr.kodistan.interregne.cite.CiteWalls.Opening;
import fr.kodistan.interregne.cite.CiteWalls.Segment;
import fr.kodistan.interregne.cite.murailles.Rempart;
import org.junit.jupiter.api.Test;

import java.util.ArrayList;
import java.util.List;
import java.util.Set;
import java.util.TreeSet;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * Where the ramparts open once the logical plan replaced the roads (conception B1 §2.3, R4): the side gates on the east and
 * west roads and the two posterns of diagonale_so and liaison_route_se come from {@link CiteWalls#segments()} openings; the
 * south gate comes from the gatehouse box {@link Rempart#GATE}, since axe_sud stops short of the wall. No alley and no path
 * leading to a corner or a door pierces a wall.
 */
class CiteWallsOpeningsTest
{
    private final CitePlan    plan    = CitePlan.load();
    private final CiteTerrain terrain = new CiteTerrain(plan);

    @Test
    void outerWallOpensOnlyForTheSideGatesAndThePosterns()
    {
        final CiteWalls walls = new CiteWalls(plan, terrain);
        final Set<String> outer = new TreeSet<>();
        for (final Segment seg : walls.segments())
        {
            if (seg.outer)
            {
                seg.openings.forEach(o -> outer.add(o.road()));
            }
        }
        assertEquals(new TreeSet<>(List.of(
          "Rue du Croissant vers la porte ouest", "Route vers le hameau ouest",
          "Rue du Croissant vers la porte est", "Route vers le hameau est",
          "diagonale_so", "Route SO",
          "liaison_route_se", "Route SE")), outer, "roads opening the outer wall");
    }

    @Test
    void noAlleyNorDeadEndPathPiercesAWall()
    {
        assertNotNull(plan.circulation);
        final CiteWalls walls = new CiteWalls(plan, terrain);
        final List<String> wrong = new ArrayList<>();
        for (final Segment seg : walls.segments())
        {
            for (final Opening o : seg.openings)
            {
                final Path p = plan.circulation.path(o.road());
                if (p != null && (p.rank() >= 3 || p.end() != null))
                {
                    wrong.add(o.road() + " (rank " + p.rank() + ", end " + p.end() + ") at s=" + Math.round(o.s()));
                }
            }
        }
        assertTrue(wrong.isEmpty(), "walls pierced by alleys or dead-end paths: " + wrong);
    }

    @Test
    void thePosternsAreWalkable()
    {
        final CiteWalls walls = new CiteWalls(plan, terrain);
        for (final String id : List.of("diagonale_so", "liaison_route_se"))
        {
            final Path p = plan.circulation.path(id);
            assertNotNull(p, id);
            assertEquals(2, p.rank(), id + " is a street");
            final double[] end = p.line()[p.line().length - 1];
            final Segment seg = nearestOuter(walls, end);
            final double[] at = seg.at(Math.max(0, Math.min(seg.length, seg.along(end[0], end[1]))));
            final CiteWalls.Column col = walls.column((int) Math.floor(at[0]), (int) Math.floor(at[1]));
            assertNotNull(col, id + ": no wall where the path meets it");
            assertTrue(col.passage() >= 3, id + ": the passage through the wall is " + col.passage() + " high");
        }
    }

    @Test
    void theSouthGateIsTheGatehouse()
    {
        final Path axe = plan.circulation.path("axe_sud");
        assertNotNull(axe);
        assertFalse(names(plan.roads).contains("Grand-rue sud"), "the old main street still opens the wall");
        final double[] end = axe.line()[0];
        assertTrue(Rempart.inGate(end[0], end[1], 0), "axe_sud stops outside the gatehouse box: " + end[0] + ", " + end[1]);
        // The wall where the axis meets it is inside the gatehouse box, which keeps its own passage
        final CiteWalls walls = new CiteWalls(plan, terrain);
        final Segment seg = nearestOuter(walls, end);
        final double[] at = seg.at(seg.along(end[0], end[1]));
        assertTrue(Rempart.inGate(at[0], at[1], 0), "south wall at " + at[0] + ", " + at[1] + " is outside the gatehouse");
    }

    @Test
    void theGuardHoldsForAPathAddedLater()
    {
        // An alley of the plan and an unknown road, both made to stop 2 blocks short of the south-west wall
        // The south-west corner and the south point of the enclosure, read in plan.hexagon
        double[] a = null;
        double[] b = plan.hexagon[0];
        for (final double[] p : plan.hexagon)
        {
            if (p[0] < 0 && (a == null || p[1] > a[1]))
            {
                a = p;
            }
            if (p[1] > b[1])
            {
                b = p;
            }
        }
        assertNotNull(a, "no south-west corner in the plan");
        final double[] mid = {(a[0] + b[0]) / 2, (a[1] + b[1]) / 2};
        plan.roads.add(new Line("allee_puits_des_voeux", new double[][] {{mid[0], mid[1] - 30}, {mid[0], mid[1] - 2}}, 2));
        plan.roads.add(new Line("essai sans rang", new double[][] {{mid[0] + 40, mid[1] - 20}, {mid[0] + 40, mid[1] + 9}}, 5));
        final Set<String> roads = new TreeSet<>();
        for (final Segment seg : new CiteWalls(plan, terrain).segments())
        {
            seg.openings.forEach(o -> roads.add(o.road()));
        }
        assertFalse(roads.contains("allee_puits_des_voeux"), "a rank-3 path ending at the wall pierced it");
        assertTrue(roads.contains("essai sans rang"), "a road ending at the wall no longer pierces it");
    }

    private static Segment nearestOuter(final CiteWalls walls, final double[] p)
    {
        Segment best = null;
        double d = Double.MAX_VALUE;
        for (final Segment seg : walls.segments())
        {
            final double k = Geo.distToSegment(p[0], p[1], seg.a, seg.b);
            if (seg.outer && k < d)
            {
                d = k;
                best = seg;
            }
        }
        return best;
    }

    private static Set<String> names(final List<Line> lines)
    {
        final Set<String> s = new TreeSet<>();
        lines.forEach(l -> s.add(l.name()));
        return s;
    }
}
