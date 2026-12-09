package fr.kodistan.interregne.cite.decor;

import fr.kodistan.interregne.cite.CitePlan;
import fr.kodistan.interregne.cite.CitePlan.Element;
import fr.kodistan.interregne.cite.CitePlan.Geo;
import fr.kodistan.interregne.cite.CiteTerrain;
import fr.kodistan.interregne.cite.CiteWalls;
import org.junit.jupiter.api.Test;

import java.util.ArrayList;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * The decorative corners must be pretty where they stand: a plot never touches a rampart or another plot. Their camera poses
 * are found in the whole city by {@code CitePoses}, which sees the rampart and tower blocks this plan-level test cannot.
 */
class CoinsVueTest
{
    private static final CitePlan PLAN = CitePlan.load();
    private static final CiteTerrain TERRAIN = new CiteTerrain(PLAN);
    private static final CiteWalls WALLS = new CiteWalls(PLAN, TERRAIN);

    private static final java.util.Set<String> STRUCTURES = java.util.Set.of("jardin_francais", "verger", "bassin_nenuphars", "grand_arbre_lanternes", "tonnelle_fleurie",
      "belvedere", "statue_empereur", "cimetiere_du_clocher", "kiosque_musique", "puits_place", "cour_linge", "pigeonnier", "sud_arbre_violet", "sud_puits_voeux");

    /** The mage's tree stands in the void against the south-east wall, on the plot of the "boutiques" site: left out of both checks. */
    private static final String EXEMPT = "arbre_du_mage";

    private static List<Element> coins()
    {
        final List<Element> out = new ArrayList<>();
        for (final Element e : PLAN.elements)
        {
            if (e.structure() != null && STRUCTURES.contains(e.structure()))
            {
                out.add(e);
            }
        }
        return out;
    }

    private static boolean inWall(final double x, final double y, final double z)
    {
        final CiteWalls.Column col = WALLS.column((int) Math.floor(x), (int) Math.floor(z));
        return col != null && y <= col.top() + 2;
    }

    @Test
    void coinsStayClearOfRampartsAndNeighbours()
    {
        final List<String> problems = new ArrayList<>();
        final List<Element> coins = coins();
        assertTrue(coins.size() >= 14, "Il manque des coins : " + coins.size());
        for (final Element c : coins)
        {
            if (c.id().equals(EXEMPT))
            {
                continue;
            }
            final double[] b = c.shape().bounds();
            for (double x = b[0]; x <= b[2]; x += 1)
            {
                for (double z = b[1]; z <= b[3]; z += 1)
                {
                    if (WALLS.near((int) x, (int) z) && wallDistance(x + 0.5, z + 0.5) < 2.0)
                    {
                        problems.add(c.id() + " touche une muraille en (" + x + ", " + z + ")");
                        x = b[2] + 1;
                        break;
                    }
                }
            }
            for (final Element o : PLAN.elements)
            {
                if (o == c || o.kind().equals("place") || o.kind().equals("plateforme") || o.kind().equals("maisons"))
                {
                    continue;
                }
                final double[] ob = o.shape().bounds();
                if (b[0] < ob[2] && b[2] > ob[0] && b[1] < ob[3] && b[3] > ob[1] && o.shape().type().equals("rect"))
                {
                    problems.add(c.id() + " recouvre " + o.id());
                }
            }
        }
        assertTrue(problems.isEmpty(), String.join("\n", problems));
    }

    private static double wallDistance(final double x, final double z)
    {
        double best = Double.MAX_VALUE;
        for (final CiteWalls.Segment s : WALLS.segments())
        {
            best = Math.min(best, Geo.distToSegment(x, z, s.a, s.b) - s.thickness / 2.0);
        }
        for (final CitePlan.Tower t : WALLS.towers())
        {
            best = Math.min(best, Geo.dist(x, z, t.x(), t.z()) - t.r());
        }
        return best;
    }
}
