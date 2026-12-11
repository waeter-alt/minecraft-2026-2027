package fr.kodistan.interregne.cite.entrepots;

import fr.kodistan.interregne.cite.CitePlan;
import fr.kodistan.interregne.cite.CiteTerrain;
import fr.kodistan.interregne.cite.build.CiteChecks;
import fr.kodistan.interregne.cite.build.CiteRegistry;
import fr.kodistan.interregne.cite.build.CiteRegistry.Job;
import fr.kodistan.interregne.cite.build.CiteShots;
import fr.kodistan.interregne.cite.build.Marker;
import fr.kodistan.interregne.cite.build.MemoryCanvas;
import fr.kodistan.interregne.cite.build.Site;
import fr.kodistan.interregne.cite.kit.GeantBlock;
import fr.kodistan.interregne.cite.shop.Vendors;
import net.minecraft.core.Direction;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.world.level.block.state.BlockState;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

import java.util.ArrayList;
import java.util.List;
import java.util.Set;
import java.util.TreeSet;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * The Entrepôts de la Couronne on their real plot (cite-retouches-1, T6): the city's counter, never the caravans' dock
 * block; the giant sign across the whole front; at least 12 crates stacked on the front, their faces to the street; the
 * clerk; a dark roof that holds; nothing floating; the gate on the axis. Pictures in build/cite-shots/entrepots/.
 * Run: ./gradlew test --tests '*EntrepotsBuildTest'
 */
class EntrepotsBuildTest
{
    private static final CitePlan    PLAN    = CitePlan.load();
    private static final CiteTerrain TERRAIN = new CiteTerrain(PLAN);

    private static Job          job;
    private static MemoryCanvas canvas;
    private static int          front;

    @BeforeAll
    static void build()
    {
        job = CiteRegistry.get().allJobs(PLAN).stream().filter(j -> j.name().equals(Entrepots.ID + "/" + Entrepots.ELEMENT)).findFirst().orElseThrow();
        canvas = job.build(PLAN, TERRAIN);
        front = (int) Math.ceil(job.element().shape().bounds()[0] - 0.5);
        CiteShots.all(canvas, CiteShots.folder("entrepots"), Entrepots.ELEMENT);
    }

    @Test
    void theNameIsTheOneDuncanChose()
    {
        assertEquals("Entrepôts de la Couronne", job.element().name());
        assertEquals(Direction.WEST, Site.entrance(PLAN, job.element()), "the gate on the south axis, west of the plot");
    }

    @Test
    void theCounterIsTheCitysNotTheDock()
    {
        final List<Marker> counters = canvas.markers().stream().filter(m -> m.kind() == Marker.Kind.COMPTOIR).toList();
        assertEquals(1, counters.stream().filter(m -> m.id().equals(Entrepots.COUNTER)).count(), "one comptoir_entrepots");
        assertEquals(0, counters.stream().filter(m -> m.id().equals("interregne:marche_imperial")).count(), "no marche_imperial: it is the caravans' dock");
        assertTrue(Vendors.known(CommisEntrepots.VENDOR));
        assertEquals(1, canvas.markers().stream().filter(m -> m.kind() == Marker.Kind.PNJ && m.id().equals(CommisEntrepots.VENDOR)).count(), "the clerk");
    }

    @Test
    void theGiantSignSpansTheFront()
    {
        final double[] b = job.element().shape().bounds();
        final Set<Integer> along = new TreeSet<>();
        final List<String> problems = new ArrayList<>();
        canvas.forEach((x, y, z, s) -> {
            if (s.getBlock() instanceof GeantBlock g && g.piece().equals("enseigne_entrepots"))
            {
                along.add(z);
                // Hung on the front wall, in the strip between the wall and the walk along the axis
                if (x != front + 1)
                {
                    problems.add("sign off the front at " + x + " " + y + " " + z);
                }
            }
        });
        assertTrue(problems.isEmpty(), String.join("\n", problems));
        final int width = (int) Math.floor(b[3] - 0.5) - (int) Math.ceil(b[1] - 0.5) + 1;
        // A giant piece is drawn by a few model blocks, each up to three cells wide: its blocks span the whole front
        final int span = ((TreeSet<Integer>) along).last() - ((TreeSet<Integer>) along).first() + 1;
        assertTrue(span >= width - 2, "the sign covers the whole front (" + width + "), blocks at " + along);
    }

    @Test
    void atLeastTwelveCratesAreStackedOnTheFront()
    {
        final int[] crates = {0};
        canvas.forEach((x, y, z, s) -> {
            if (x <= front + 1 && id(s).startsWith("caisse_marchandises_") && canvas.get(x - 1, y, z).isAir())
            {
                crates[0]++;
            }
        });
        assertTrue(crates[0] >= 12, crates[0] + " crates on the front with their face to the street");
    }

    @Test
    void theRoofIsDarkAndNotRed()
    {
        final int[] red = {0};
        final int[] slate = {0};
        for (final long p : canvas.roofBlocks())
        {
            final String id = id(canvas.at(p));
            red[0] += id.startsWith("tuile_rouge") ? 1 : 0;
            slate[0] += id.startsWith("tuile_ardoise") || id.startsWith("deepslate_tile") ? 1 : 0;
        }
        assertEquals(0, red[0], "no red tile");
        assertTrue(slate[0] > 0, "slate roof");
    }

    @Test
    void roofsWallsAndGateHold()
    {
        final List<String> problems = new ArrayList<>();
        problems.addAll(CiteChecks.roofsClimb(canvas));
        problems.addAll(CiteChecks.roofsClosed(canvas));
        problems.addAll(CiteChecks.nothingFloats(canvas, TERRAIN::ground));
        problems.addAll(CiteChecks.insidePlot(canvas, job.element().shape()::containsBlock));
        problems.addAll(CiteChecks.entrance(canvas, job.structure().structure(), Site.entrance(PLAN, job.element()), job.element().shape()::containsBlock,
          TERRAIN::ground));
        assertTrue(problems.isEmpty(), "\n  " + String.join("\n  ", problems));
    }

    private static String id(final BlockState s)
    {
        return BuiltInRegistries.BLOCK.getKey(s.getBlock()).getPath();
    }
}
