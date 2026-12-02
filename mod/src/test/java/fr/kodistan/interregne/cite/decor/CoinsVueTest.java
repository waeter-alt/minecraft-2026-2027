package fr.kodistan.interregne.cite.decor;

import fr.kodistan.interregne.cite.CitePlan;
import fr.kodistan.interregne.cite.CitePlan.Element;
import fr.kodistan.interregne.cite.CitePlan.Geo;
import fr.kodistan.interregne.cite.CiteTerrain;
import fr.kodistan.interregne.cite.CiteWalls;
import fr.kodistan.interregne.cite.build.CiteShots;
import org.junit.jupiter.api.Test;

import java.io.File;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * The decorative corners must be pretty where they stand: a plot never touches a rampart or another plot, and each one can be
 * looked at from two places in the open air. The test finds those two camera poses for every corner and writes them in the
 * RouteShot format (build/cite-shots/coins/poses-coins.txt), so the in-game captures never end up inside a wall.
 */
class CoinsVueTest
{
    private static final CitePlan PLAN = CitePlan.load();
    private static final CiteTerrain TERRAIN = new CiteTerrain(PLAN);
    private static final CiteWalls WALLS = new CiteWalls(PLAN, TERRAIN);

    /** Plan to world: the test world has the fountain at x = 3000, and the plan's Y is 102 above the world's. */
    private static final int WORLD_X = 3000;
    private static final int WORLD_Y = 102;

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

    /** A camera at (x, y, z) looking at (tx, ty, tz) is in the open: out of any wall, above the ground, and the view is not cut. */
    private static boolean clear(final double x, final double y, final double z, final double tx, final double ty, final double tz, final Element self)
    {
        if (!Geo.inside(PLAN.hexagon, x, z) || wallDistance(x, z) < 4 || inWall(x, y, z) || y < TERRAIN.ground((int) Math.floor(x), (int) Math.floor(z)) + 3)
        {
            return false;
        }
        for (final Element o : PLAN.elements)
        {
            if (o == self || !(o.kind().equals("batiment") || o.kind().equals("maisons")))
            {
                continue;
            }
            if (o.shape().outside(x, z) < 1)
            {
                return false;
            }
        }
        for (int i = 1; i <= 24; i++)
        {
            final double t = i / 24.0;
            final double px = x + (tx - x) * t;
            final double py = y + (ty - y) * t;
            final double pz = z + (tz - z) * t;
            if (inWall(px, py, pz) || py < TERRAIN.ground((int) Math.floor(px), (int) Math.floor(pz)) + 1)
            {
                return false;
            }
            // Buildings are not modelled here; no building is taller than its base + 16
            for (final Element o : PLAN.elements)
            {
                if (o != self && (o.kind().equals("batiment") || o.kind().equals("maisons")) && o.shape().contains(px, pz) && py < o.y() + 16)
                {
                    return false;
                }
            }
        }
        return true;
    }

    @Test
    void everyCoinHasTwoCleanViews() throws IOException
    {
        final StringBuilder file = new StringBuilder();
        final List<String> problems = new ArrayList<>();
        int n = 0;
        for (final Element c : coins())
        {
            if (c.id().equals(EXEMPT))
            {
                continue;
            }
            final double[] b = c.shape().bounds();
            final double cx = (b[0] + b[2]) / 2 + 0.5;
            final double cz = (b[1] + b[3]) / 2 + 0.5;
            final double ty = c.y() + 3;
            final List<double[]> found = new ArrayList<>();
            // Seen from the south first (the way in), then the sides; wide enough to hold the whole plot
            final double span = Math.max(b[2] - b[0], b[3] - b[1]);
            for (final double angle : new double[] {90, 60, 120, 30, 150, 0, 180, -30, 210, -60, 240, -90, 270})
            {
                for (final double r : new double[] {span + 6, span + 2, span + 12, span + 18})
                {
                    for (final double h : new double[] {13, 18, 24})
                    {
                        final double x = cx + Math.cos(Math.toRadians(angle)) * r;
                        final double z = cz + Math.sin(Math.toRadians(angle)) * r;
                        final boolean apart = found.stream().allMatch(f -> Math.abs(Math.toDegrees(Math.atan2(z - cz, x - cx)) - f[3]) > 50 && Math.abs(Math.toDegrees(Math.atan2(z - cz, x - cx)) - f[3]) < 310);
                        if (found.size() < 2 && apart && clear(x, c.y() + h, z, cx, ty, cz, c))
                        {
                            found.add(new double[] {x, c.y() + h, z, Math.toDegrees(Math.atan2(z - cz, x - cx)), r});
                        }
                    }
                }
            }
            if (found.size() < 2)
            {
                problems.add(c.id() + " : " + found.size() + " point(s) de vue dégagé(s) sur 2");
                continue;
            }
            String letter = "";
            for (final double[] f : found)
            {
                final double dx = cx - f[0];
                final double dz = cz - f[2];
                final double yaw = Math.toDegrees(Math.atan2(-dx, dz));
                final double pitch = Math.toDegrees(Math.atan2(f[1] - ty, Math.hypot(dx, dz)));
                file.append(String.format(Locale.ROOT, "90_coin_%02d%s_%s %.1f %.1f %.1f %.1f %.1f%n", n, letter, c.id(), WORLD_X + f[0], f[1] - WORLD_Y, f[2], yaw, pitch));
                letter = "b";
            }
            n++;
        }
        final File out = new File(CiteShots.folder("coins"), "poses-coins.txt");
        Files.writeString(out.toPath(), file.toString(), StandardCharsets.UTF_8);
        assertTrue(problems.isEmpty(), String.join("\n", problems));
    }
}
