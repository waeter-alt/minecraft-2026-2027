package fr.kodistan.interregne.cite.build;

import com.google.gson.JsonObject;
import com.google.gson.JsonPrimitive;
import fr.kodistan.interregne.cite.CiteBounds;
import fr.kodistan.interregne.cite.CitePlan;
import fr.kodistan.interregne.cite.CitePlan.Element;
import fr.kodistan.interregne.cite.CitePlan.Shape;
import fr.kodistan.interregne.cite.CiteTerrain;
import fr.kodistan.interregne.cite.CiteWalls;
import fr.kodistan.interregne.cite.build.CiteRegistry.Job;
import fr.kodistan.interregne.cite.build.CiteRegistry.Registered;
import fr.kodistan.interregne.cite.build.CiteStructure.Sample;
import fr.kodistan.interregne.cite.maisons.MaisonColombages;
import net.minecraft.core.Direction;
import org.junit.jupiter.api.DynamicTest;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.TestFactory;

import java.awt.image.BufferedImage;
import java.io.File;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.stream.Stream;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * Every structure of every work site, built in memory on its real plot (and its stand-alone samples on flat ground),
 * must stay on its plot, have roofs that climb toward the ridge, float nowhere and, for a building, open a door with a
 * free way out toward its street. Each one is drawn in build/cite-shots/&lt;structure&gt;/, and the whole city in
 * build/cite-shots/ville.png. Run: ./gradlew test --tests "fr.kodistan.interregne.cite.*"
 */
class CiteStructuresTest
{
    private static final CitePlan     PLAN     = CitePlan.load();
    private static final CiteTerrain  TERRAIN  = new CiteTerrain(PLAN);
    private static final CiteRegistry REGISTRY = CiteRegistry.get();

    @TestFactory
    Stream<DynamicTest> everyStructureOnItsPlot()
    {
        final List<DynamicTest> tests = new ArrayList<>();
        for (final Job job : REGISTRY.allJobs(PLAN))
        {
            tests.add(DynamicTest.dynamicTest(job.name(), () -> {
                final MemoryCanvas canvas = job.build(PLAN, TERRAIN);
                final List<String> problems = new ArrayList<>();
                problems.addAll(CiteChecks.roofsClimb(canvas));
                problems.addAll(CiteChecks.roofsClosed(canvas));
                problems.addAll(CiteChecks.nothingFloats(canvas, TERRAIN::ground));
                if (job.element() != null)
                {
                    final Element e = job.element();
                    problems.addAll(CiteChecks.insidePlot(canvas, e.shape()::containsBlock));
                    if (job.structure().structure().needsDoor())
                    {
                        problems.addAll(CiteChecks.entrance(canvas, job.structure().structure(), Site.entrance(PLAN, e), e.shape()::containsBlock, TERRAIN::ground));
                    }
                    CiteShots.all(canvas, CiteShots.folder(job.structure().id()), e.id());
                }
                assertTrue(problems.isEmpty(), job.name() + ":\n  " + String.join("\n  ", problems));
            }));
        }
        return tests.stream();
    }

    @TestFactory
    Stream<DynamicTest> everySample()
    {
        final List<DynamicTest> tests = new ArrayList<>();
        for (final Registered r : REGISTRY.structures())
        {
            for (final Sample sample : r.structure().samples())
            {
                tests.add(DynamicTest.dynamicTest(r.id() + "/" + sample.name(), () -> {
                    final MemoryCanvas canvas = new MemoryCanvas();
                    final int y = 80;
                    r.structure().build(Site.flat(canvas, sample.width(), sample.depth(), y, sample.seed(), r.id() + "/" + sample.name()));
                    ShapeFix.apply(canvas);
                    final Site.Area lot = (x, z) -> x >= 0 && x < sample.width() && z >= 0 && z < sample.depth();
                    final List<String> problems = new ArrayList<>();
                    problems.addAll(CiteChecks.insidePlot(canvas, lot));
                    problems.addAll(CiteChecks.roofsClimb(canvas));
                    problems.addAll(CiteChecks.roofsClosed(canvas));
                    problems.addAll(CiteChecks.nothingFloats(canvas, (x, z) -> y));
                    if (r.structure().needsDoor())
                    {
                        problems.addAll(CiteChecks.entrance(canvas, r.structure(), Direction.SOUTH, lot, (x, z) -> y));
                    }
                    CiteShots.all(canvas, CiteShots.folder(r.id()), sample.name());
                    assertTrue(problems.isEmpty(), r.id() + "/" + sample.name() + ":\n  " + String.join("\n  ", problems));
                }));
            }
        }
        return tests.stream();
    }

    /**
     * A house drawn facing south, turned toward each street in turn, keeps its door on that street and its blocks on
     * its plot.
     */
    @Test
    void housesTurnTowardTheirStreet()
    {
        for (final String side : new String[] {"sud", "nord", "est", "ouest"})
        {
            final Element plot = new Element("essai_" + side, 29, "Essai " + side, "batiment", 80, new Shape("rect", new double[] {100, 200, 114, 216}, null), null,
              new JsonPrimitive(side), new JsonObject());
            final MemoryCanvas canvas = new MemoryCanvas();
            final Site site = Site.of(PLAN, (x, z) -> 80, plot, canvas, "essai");
            new MaisonColombages().build(site);
            ShapeFix.apply(canvas);
            final List<String> problems = new ArrayList<>();
            problems.addAll(CiteChecks.insidePlot(canvas, plot.shape()::containsBlock));
            problems.addAll(CiteChecks.roofsClimb(canvas));
            problems.addAll(CiteChecks.roofsClosed(canvas));
            problems.addAll(CiteChecks.doorOnEntrance(canvas, site.entrance(), plot.shape()::containsBlock, (x, z) -> 80));
            assertEquals(Site.entrance(PLAN, plot), site.entrance());
            assertTrue(problems.isEmpty(), side + ":\n  " + String.join("\n  ", problems));
            CiteShots.all(canvas, CiteShots.folder("rotation"), side);
        }
    }

    @Test
    void sameSiteSameBlocks()
    {
        final Job job = REGISTRY.jobs(PLAN, CiteRegistry.BATIMENTS).get(0);
        final MemoryCanvas a = job.build(PLAN, TERRAIN);
        final MemoryCanvas b = job.build(PLAN, TERRAIN);
        assertEquals(a.size(), b.size());
        a.forEach((x, y, z, s) -> assertEquals(s, b.get(x, y, z), "at " + x + " " + y + " " + z));
    }

    /**
     * The whole city seen from above at one pixel per block, and the centre at three.
     */
    @Test
    void drawTheCity()
    {
        final int x0 = CiteBounds.MIN_X;
        final int z0 = CiteBounds.MIN_Z;
        final int w = CiteBounds.MAX_X - x0 + 1;
        final int h = CiteBounds.MAX_Z - z0 + 1;
        final CiteWalls walls = new CiteWalls(PLAN, TERRAIN);
        final int[][] top = new int[w][h];
        final int[][] rgb = new int[w][h];
        for (int i = 0; i < w; i++)
        {
            for (int k = 0; k < h; k++)
            {
                final int x = x0 + i;
                final int z = z0 + k;
                top[i][k] = TERRAIN.ground(x, z);
                final CiteWalls.Column col = walls.near(x, z) ? walls.column(x, z) : null;
                if (col != null && col.passage() == 0)
                {
                    top[i][k] = col.top();
                    rgb[i][k] = col.merlon() ? 0x8A8A86 : 0xA9A9A4;
                }
                else if (TERRAIN.water(x, z) != Integer.MIN_VALUE)
                {
                    top[i][k] = PLAN.riverY - 1;
                    rgb[i][k] = 0x3F76E4;
                }
                else
                {
                    rgb[i][k] = switch (TERRAIN.surface(x, z))
                    {
                        case FOREST -> 0x3E7A33;
                        case ROCK -> 0x8F8F8A;
                        case FIELD -> 0xB89A4A;
                        case RIVERBED -> 0xD8C88A;
                        case PLATFORM -> 0x9AA07A;
                        default -> 0x7FB238;
                    };
                }
            }
        }
        for (final Job job : REGISTRY.allJobs(PLAN))
        {
            final MemoryCanvas canvas = job.build(PLAN, TERRAIN);
            // Per column: highest coloured block of this structure, and whether it dug into the ground (a canal)
            final Map<Long, int[]> columns = new HashMap<>();
            canvas.forEach((x, y, z, s) -> {
                final int[] c = columns.computeIfAbsent(((long) x << 32) | (z & 0xFFFFFFFFL), k -> new int[] {Integer.MIN_VALUE, 0, 0});
                final int col = CiteShots.color(s);
                if (col >= 0 && y > c[0])
                {
                    c[0] = y;
                    c[1] = col;
                }
                if (s.isAir() && y <= TERRAIN.ground(x, z))
                {
                    c[2] = 1;
                }
            });
            columns.forEach((key, c) -> {
                final int i = (int) (key >> 32) - x0;
                final int k = (int) (long) key - z0;
                if (i < 0 || k < 0 || i >= w || k >= h || c[0] == Integer.MIN_VALUE)
                {
                    return;
                }
                if (c[2] == 1 || c[0] >= top[i][k])
                {
                    top[i][k] = c[0];
                    rgb[i][k] = c[1];
                }
            });
        }
        CiteShots.write(picture(top, rgb, 0, 0, w, h, 1), new File(CiteShots.folder(""), "ville.png"));
        CiteShots.write(picture(top, rgb, -170 - x0, -90 - z0, 340, 260, 3), new File(CiteShots.folder(""), "ville-centre.png"));
        CiteShots.write(picture(top, rgb, -250 - x0, -285 - z0, 240, 250, 4), new File(CiteShots.folder(""), "ville-palais-eglise.png"));
        CiteShots.write(picture(top, rgb, -80 - x0, -130 - z0, 75, 105, 9), new File(CiteShots.folder(""), "ville-eglise.png"));
    }

    private static BufferedImage picture(final int[][] top, final int[][] rgb, final int i0, final int k0, final int w, final int h, final int scale)
    {
        final BufferedImage img = new BufferedImage(w * scale, h * scale, BufferedImage.TYPE_INT_RGB);
        for (int i = 0; i < w; i++)
        {
            for (int k = 0; k < h; k++)
            {
                final int gi = i0 + i;
                final int gk = k0 + k;
                final int nw = gi > 0 && gk > 0 ? top[gi - 1][gk - 1] : top[gi][gk];
                final double f = 0.9 + Math.max(-0.25, Math.min(0.25, (top[gi][gk] - nw) * 0.08)) + (top[gi][gk] - 78) * 0.006;
                CiteShots.fill(img, i * scale, k * scale, scale, scale, CiteShots.shade(rgb[gi][gk], f));
            }
        }
        return img;
    }
}
