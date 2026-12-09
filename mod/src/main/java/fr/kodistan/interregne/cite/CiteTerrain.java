package fr.kodistan.interregne.cite;

import fr.kodistan.interregne.cite.CitePlan.Area;
import fr.kodistan.interregne.cite.CitePlan.Element;
import fr.kodistan.interregne.cite.CitePlan.Geo;

import java.util.List;
import java.util.Set;

/**
 * Relief of the imperial city and its countryside, as a pure function of (x, z) in plan coordinates (Y absolute for a river at Y62).
 * Inside the walls the ground climbs from the south gate (Y70) to the fountain (Y78) and the side terraces (Y86); every plot of the plan is
 * levelled to its own Y, so the generator turns the steps between them into retaining walls.
 */
public final class CiteTerrain
{
    public enum Surface
    {
        GRASS, FOREST, ROCK, FIELD, RIVERBED, CITY, PLATFORM
    }

    /** Plot kinds that level the ground; gates, bridges and market stalls are structures, they leave it alone. */
    private static final Set<String> LEVELLING = Set.of("batiment", "parcelle", "zone_libre", "place", "plateforme", "escalier");

    private static final double BANK = 30;
    /** Blocks of a main axis per block of climb where it meets a square: one step of 1 every 4 blocks, never a wall. */
    private static final double RAMP_RUN = 4;

    private final CitePlan  plan;
    private final Area      forest;
    private final Area      rock;
    private final Area      fields;
    private final List<Element> levelling;
    private final double    riverHalf;
    /** How far the walls reach east or west of the fountain: the side terraces rise toward it. */
    private final double    halfWidth;

    public CiteTerrain(final CitePlan plan)
    {
        this.plan = plan;
        this.forest = area(plan, "foret");
        this.rock = area(plan, "roche");
        this.fields = area(plan, "champs");
        this.levelling = plan.elements.stream().filter(e -> LEVELLING.contains(e.kind())).sorted((a, b) -> Boolean.compare(!a.kind().equals("plateforme"),
          !b.kind().equals("plateforme"))).toList();
        this.riverHalf = plan.riverWidth / 2;
        this.halfWidth = plan.halfWidth();
    }

    private static Area area(final CitePlan plan, final String kind)
    {
        return plan.terrain.stream().filter(a -> a.kind().equals(kind)).findFirst().orElseThrow();
    }

    public boolean insideWalls(final double x, final double z)
    {
        return Geo.inside(plan.hexagon, x, z);
    }

    /** Top solid block of the column. */
    public int ground(final int x, final int z)
    {
        return (int) Math.round(height(x + 0.5, z + 0.5));
    }

    /** Water surface of the column, or Integer.MIN_VALUE when dry. */
    public int water(final int x, final int z)
    {
        return river(x + 0.5, z + 0.5) < riverHalf && !insideWalls(x + 0.5, z + 0.5) ? plan.riverY - 1 : Integer.MIN_VALUE;
    }

    public Surface surface(final int x, final int z)
    {
        final double cx = x + 0.5;
        final double cz = z + 0.5;
        if (insideWalls(cx, cz))
        {
            for (final Element e : levelling)
            {
                if (e.kind().equals("plateforme") && e.shape().contains(cx, cz))
                {
                    return Surface.PLATFORM;
                }
            }
            return Surface.CITY;
        }
        if (river(cx, cz) < riverHalf + 2)
        {
            return Surface.RIVERBED;
        }
        if (Geo.weightInside(rock.poly(), wx(cx, cz), wz(cx, cz), 100) > 0.3 + 0.2 * noise(cx / 14, cz / 14))
        {
            return Surface.ROCK;
        }
        if (Geo.inside(fields.poly(), wx(cx, cz), wz(cx, cz)) && river(cx, cz) > riverHalf + 8)
        {
            return Surface.FIELD;
        }
        if (Geo.inside(forest.poly(), wx(cx, cz), wz(cx, cz)))
        {
            return Surface.FOREST;
        }
        return Surface.GRASS;
    }

    /** How much forest there is here, 0 to 1 (drives tree density). */
    public double forestWeight(final double x, final double z)
    {
        return Geo.weightInside(forest.poly(), wx(x, z), wz(x, z), 40);
    }

    public double river(final double x, final double z)
    {
        return Geo.distToPolyline(plan.river, false, x, z);
    }

    public double height(final double x, final double z)
    {
        final boolean inside = insideWalls(x, z);
        double slope = 10;
        double h;
        if (inside)
        {
            h = rampToSquare(cityBase(x, z), x, z);
        }
        else
        {
            h = countryside(x, z);
            // Meet the city ground at the foot of the walls
            final double toWall = Geo.distToPolyline(plan.hexagon, true, x, z);
            // Gentle plot slopes in the open country, short ones at the foot of the walls where gates and roads need level ground
            slope = 10 + 14 * Geo.smooth((toWall - 15) / 40);
            if (toWall < 40)
            {
                h = lerp(cityBase(x, z), h, Geo.smooth(toWall / 40));
            }
            final double d = river(x, z);
            if (d < riverHalf)
            {
                final double t = d / riverHalf;
                // The bed rises to the water surface at the shore: a beach, not a step
                return plan.riverY - 1 - 7 * (1 - t * t);
            }
            if (d < riverHalf + BANK && h > plan.riverY + 1)
            {
                h = lerp(plan.riverY, h, Geo.smooth((d - riverHalf) / BANK));
            }
        }

        for (final Element e : levelling)
        {
            if (e.kind().equals("escalier") && e.shape().contains(x, z))
            {
                // Stair flight from the palace (north end) down to the square (south end)
                final double[] r = e.shape().v();
                final double t = (z - r[1]) / (r[3] - r[1]);
                h = lerp(100, 78, t);
                continue;
            }
            if (inside)
            {
                if (e.shape().contains(x, z))
                {
                    h = e.y();
                }
            }
            else
            {
                // Plots in the countryside fade into the hills instead of standing on walls
                final double out = e.shape().outside(x, z);
                if (e.kind().equals("plateforme"))
                {
                    // The platform lies inside the walls: the countryside never climbs to its level
                    continue;
                }
                if (out > 0 && out < slope)
                {
                    h = lerp(e.y(), h, Geo.smooth(out / slope));
                }
            }
        }
        if (!inside)
        {
            // A neighbour's slope must never eat into a plot: the plots themselves stay dead flat
            for (final Element e : levelling)
            {
                if (!e.kind().equals("escalier") && e.shape().contains(x, z))
                {
                    h = e.y();
                }
            }
        }
        return h;
    }

    /**
     * A main axis (rank 1 path) rises to the square it ends on across its whole width, one block at a time: the ground
     * alone dropped 2 blocks at the edge of the fountain square, which made a retaining wall straight across the south axis.
     */
    private double rampToSquare(final double h, final double x, final double z)
    {
        if (plan.circulation == null)
        {
            return h;
        }
        double out = h;
        for (final CiteCirculation.Path path : plan.circulation.paths)
        {
            if (path.rank() != 1 || !path.paved() || Geo.distToPolyline(path.line(), false, x, z) > path.width() / 2)
            {
                continue;
            }
            for (final Element e : levelling)
            {
                if (e.kind().equals("place") && e.y() > h)
                {
                    out = Math.max(out, e.y() - e.shape().outside(x, z) / RAMP_RUN);
                }
            }
        }
        return out;
    }

    /** City ground before the plots are levelled: Y70 at the south gate, Y78 at the fountain, Y86 at the foot of the palace. */
    private double cityBase(final double x, final double z)
    {
        double h = z >= 0 ? 78 - 8 * Math.min(z, 160) / 150 : 78 + 8 * Math.min(1, -z / 125);
        if (z < -125)
        {
            h += 2 * Math.min(1, (-z - 125) / 175);
        }
        h += 3 * Geo.smooth(Math.abs(x) / halfWidth) * (z < 80 ? 1 : 0.3);
        return h + 0.8 * noise(x / 40, z / 40);
    }

    private double countryside(final double x, final double z)
    {
        // Broad swells plus a fine grain: without the grain a gentle slope rounds into long parallel bands of one block
        double h = 69 + 3 * noise(x / 90, z / 90) + 4 * noise(x / 190 + 300, z / 190 - 40);
        final double px = wx(x, z);
        final double pz = wz(x, z);
        final double wf = Geo.weightInside(forest.poly(), px, pz, 70);
        if (wf > 0)
        {
            h += wf * (9 + 8 * noise(x / 55 + 100, z / 55) + 2 * noise(x / 17, z / 17 + 5));
        }
        // Soft billows rather than creased ridges: the crease gave a saw-tooth cliff line
        final double wr = Geo.weightInside(rock.poly(), px, pz, 100);
        if (wr > 0)
        {
            h += wr * wr * (18 + 12 * noise(x / 60 + 40, z / 60 + 11) + 2.5 * noise(x / 13, z / 13));
        }
        final double wfi = Geo.weightInside(fields.poly(), px, pz, 30);
        if (wfi > 0)
        {
            h = lerp(h, 66 + 1.2 * noise(x / 120, z / 120), wfi);
        }
        return h;
    }

    /** Natural areas are tested on warped coordinates, so their borders wander instead of following the plan's straight lines. */
    private static double wx(final double x, final double z)
    {
        return x + 30 * noise(x / 70 + 50, z / 70);
    }

    private static double wz(final double x, final double z)
    {
        return z + 30 * noise(x / 70, z / 70 + 50);
    }

    private static double lerp(final double a, final double b, final double t)
    {
        return a + (b - a) * t;
    }

    /** Smooth value noise in [-1, 1], two octaves. */
    public static double noise(final double x, final double z)
    {
        return 0.7 * value(x, z) + 0.3 * value(x * 2.1 + 17, z * 2.1 - 9);
    }

    private static double value(final double x, final double z)
    {
        final int x0 = (int) Math.floor(x);
        final int z0 = (int) Math.floor(z);
        final double fx = Geo.smooth(x - x0);
        final double fz = Geo.smooth(z - z0);
        final double a = lerp(hash(x0, z0), hash(x0 + 1, z0), fx);
        final double b = lerp(hash(x0, z0 + 1), hash(x0 + 1, z0 + 1), fx);
        return lerp(a, b, fz) * 2 - 1;
    }

    /** Deterministic value in [0, 1) for a grid point. */
    public static double hash(final int x, final int z)
    {
        long h = x * 0x9E3779B97F4A7C15L ^ z * 0xC2B2AE3D27D4EB4FL ^ 0x2026_2027L;
        h ^= h >>> 33;
        h *= 0xFF51AFD7ED558CCDL;
        h ^= h >>> 33;
        h *= 0xC4CEB9FE1A85EC53L;
        h ^= h >>> 33;
        return (h >>> 11) * 0x1.0p-53;
    }
}
