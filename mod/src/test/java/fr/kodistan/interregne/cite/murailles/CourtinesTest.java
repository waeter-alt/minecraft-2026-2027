package fr.kodistan.interregne.cite.murailles;

import fr.kodistan.interregne.cite.CitePlan;
import fr.kodistan.interregne.cite.CiteTerrain;
import fr.kodistan.interregne.cite.build.CiteRegistry;
import fr.kodistan.interregne.cite.build.CiteRegistry.Job;
import fr.kodistan.interregne.cite.build.MemoryCanvas;
import fr.kodistan.interregne.cite.murailles.Courtines.Feature;
import fr.kodistan.interregne.cite.murailles.Rempart.Cote;
import net.minecraft.world.level.block.Blocks;
import org.junit.jupiter.api.Test;

import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.atomic.AtomicInteger;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * The timber hoardings go on the side walls of the enclosure, from one corner tower to the next, whatever their slope
 * (conception cite-reduction §2.5): on the reduced enclosure no wall is parallel to an axis, and a slope test dropped them all.
 * Also the gazebo at the back of the palace gardens, which the closer north rampart could squeeze out without a word.
 */
class CourtinesTest
{
    /** The enclosure before the reduction. */
    private static final double[][] HEX_100    = {{0, -300}, {245, -175}, {245, 80}, {0, 150}, {-245, 80}, {-245, -175}}; // reduction: inchangé, hexagone 100 % de référence
    private static final double[][] TOWERS_100 = {{-245, -175}, {245, -175}, {-245, 80}, {245, 80}}; // reduction: inchangé, ses tours d'angle
    /** The reduced enclosure of the conception (§2.2), whatever plan.json holds when the test runs. */
    private static final double[][] HEX_80    = {{0, -300}, {224, -175}, {140, 115}, {0, 150}, {-140, 115}, {-224, -175}};
    private static final double[][] TOWERS_80 = {{-224, -175}, {224, -175}, {-140, 115}, {140, 115}};

    private static Rempart rempart(final double[][] hexagon, final double[][] towers)
    {
        final CitePlan plan = CitePlan.load();
        plan.hexagon = hexagon;
        plan.towers.clear();
        for (final double[] t : towers)
        {
            plan.towers.add(new CitePlan.Tower(t[0], t[1], 22));
        }
        // The inner walls stop where they meet the enclosure, as the reduced plan cuts them
        final List<CitePlan.Line> inner = new ArrayList<>();
        for (final CitePlan.Line l : plan.innerWalls)
        {
            final double[] a = l.points()[0];
            final double[] b = l.points()[1];
            inner.add(new CitePlan.Line(l.name(), new double[][] {inside(hexagon, a) ? a : cut(hexagon, b, a), inside(hexagon, b) ? b : cut(hexagon, a, b)}, l.width()));
        }
        plan.innerWalls.clear();
        plan.innerWalls.addAll(inner);
        return new Rempart(plan, new CiteTerrain(plan)::ground);
    }

    private static boolean inside(final double[][] poly, final double[] p)
    {
        boolean in = false;
        for (int i = 0, j = poly.length - 1; i < poly.length; j = i++)
        {
            if ((poly[i][1] > p[1]) != (poly[j][1] > p[1])
              && p[0] < (poly[j][0] - poly[i][0]) * (p[1] - poly[i][1]) / (poly[j][1] - poly[i][1]) + poly[i][0])
            {
                in = !in;
            }
        }
        return in;
    }

    /** Where the segment from an inside point to an outside one crosses the polygon. */
    private static double[] cut(final double[][] poly, final double[] in, final double[] out)
    {
        double lo = 0;
        double hi = 1;
        for (int k = 0; k < 40; k++)
        {
            final double m = (lo + hi) / 2;
            if (inside(poly, new double[] {in[0] + (out[0] - in[0]) * m, in[1] + (out[1] - in[1]) * m}))
            {
                lo = m;
            }
            else
            {
                hi = m;
            }
        }
        return new double[] {in[0] + (out[0] - in[0]) * lo, in[1] + (out[1] - in[1]) * lo};
    }

    private static int hoardings(final Rempart r, final Cote w)
    {
        int n = 0;
        for (final Feature f : Courtines.features(r, w))
        {
            if (f == Feature.HOURD)
            {
                n++;
            }
        }
        return n;
    }

    /** The outer walls that link two corner towers, and those that get hoardings: the same two, each with some. */
    private static void sideWallsCarryHoardings(final Rempart r, final String what)
    {
        final List<Integer> sides = new ArrayList<>();
        final List<String> wrong = new ArrayList<>();
        for (final Cote w : r.cotes)
        {
            final int n = hoardings(r, w);
            if (Courtines.linksCorners(r, w))
            {
                sides.add(w.index);
                if (n == 0)
                {
                    wrong.add("side wall " + w.index + " has no hoarding");
                }
            }
            else if (n > 0)
            {
                wrong.add("wall " + w.index + " (outer " + w.outer + ") has " + n + " blocks of hoarding");
            }
        }
        assertEquals(2, sides.size(), what + ": walls linking two corner towers " + sides);
        assertTrue(wrong.isEmpty(), what + ": " + wrong);
    }

    @Test
    void hoardingsOnBothSideWallsOfTheReducedEnclosure()
    {
        sideWallsCarryHoardings(rempart(HEX_80, TOWERS_80), "80 %");
    }

    @Test
    void hoardingsOnTheSideWallsOfTheDeliveredPlan()
    {
        final CitePlan plan = CitePlan.load();
        sideWallsCarryHoardings(new Rempart(plan, new CiteTerrain(plan)::ground), "plan.json");
    }

    @Test
    void onTheFullEnclosureTheRoleChoosesTheWallsTheSlopeChose()
    {
        final Rempart r = rempart(HEX_100, TOWERS_100);
        for (final Cote w : r.cotes)
        {
            final boolean straight = w.outer && (Math.abs(w.tx) < 0.05 || Math.abs(w.tz) < 0.05);
            assertEquals(straight, Courtines.linksCorners(r, w), "wall " + w.index + " from " + w.seg.a[0] + "," + w.seg.a[1]);
        }
        sideWallsCarryHoardings(r, "100 %");
    }

    @Test
    void theGazeboAtTheBackOfThePalaceGardensIsBuilt()
    {
        final CitePlan plan = CitePlan.load();
        final CiteTerrain terrain = new CiteTerrain(plan);
        MemoryCanvas sol = null;
        for (final Job job : CiteRegistry.get().allJobs(plan))
        {
            if (job.structure().id().equals("jardin_palais") && job.element() != null && "sol".equals(job.element().data().has("style")
              ? job.element().data().get("style").getAsString() : null))
            {
                sol = job.build(plan, terrain);
            }
        }
        assertTrue(sol != null, "no work site draws the ground of the palace platform");
        // The gazebo (Decor.gazebo) stands on the axis, from z -286 southward where it first has room: a gold finial on its roof, and
        // four pillars round it
        final MemoryCanvas canvas = sol;
        final AtomicInteger at = new AtomicInteger(Integer.MIN_VALUE);
        canvas.forEach((x, y, z, s) -> {
            if (x == 0 && z >= -286 && z <= -276 && s.is(Blocks.GOLD_BLOCK))
            {
                at.set(z);
            }
        });
        assertTrue(at.get() != Integer.MIN_VALUE, "no gazebo at the back of the palace gardens, on the axis south of z -286");
        final int cz = at.get();
        final AtomicInteger pillars = new AtomicInteger();
        canvas.forEach((x, y, z, s) -> {
            if (((Math.abs(x) == 3 && z == cz) || (x == 0 && Math.abs(z - cz) == 3)) && !s.isAir())
            {
                pillars.incrementAndGet();
            }
        });
        assertTrue(pillars.get() >= 4 * 4, "the gazebo at (0, " + cz + ") is not whole: " + pillars.get() + " pillar blocks");
    }
}
