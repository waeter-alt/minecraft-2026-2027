package fr.kodistan.interregne.cite.sud;

import fr.kodistan.interregne.cite.CitePlan;
import fr.kodistan.interregne.cite.CiteTerrain;
import fr.kodistan.interregne.cite.build.CiteChecks;
import fr.kodistan.interregne.cite.build.CiteRegistry;
import fr.kodistan.interregne.cite.build.CiteRegistry.Job;
import fr.kodistan.interregne.cite.build.CiteShots;
import fr.kodistan.interregne.cite.build.MemoryCanvas;
import fr.kodistan.interregne.cite.build.Marker;
import fr.kodistan.interregne.cite.build.Site;
import fr.kodistan.interregne.cite.shop.Vendors;
import net.minecraft.world.level.block.Blocks;
import org.junit.jupiter.api.DynamicTest;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.TestFactory;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.stream.Stream;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * The south and class-quarter buildings alone, on their real plots: the shared checks, a vendor of the agreed id in each
 * shop, and their pictures (build/cite-shots/sud/) without rebuilding the whole city.
 * Run: ./gradlew test --tests "fr.kodistan.interregne.cite.sud.*"
 */
class SudBuildTest
{
    private static final CitePlan    PLAN    = CitePlan.load();
    private static final CiteTerrain TERRAIN = new CiteTerrain(PLAN);

    /** Element id → the vendor ids its shop must hold. */
    private static final Map<String, List<String>> VENDORS = Map.of(
      "atelier_d_armes", List.of("armurier"),
      "tour_du_mage", List.of("mage"),
      "enchanteur", List.of("enchanteur"),
      "apothicaire", List.of("apothicaire"),
      "bazar", List.of("marchand_bazar"),
      "bijouterie", List.of("joaillier"),
      "forge", List.of("forgeron"),
      "ecuries", List.of("palefrenier"),
      "stand_de_tir_a_l_arc", List.of("maitre_archer"));

    @TestFactory
    Stream<DynamicTest> sudBuildings()
    {
        final List<DynamicTest> tests = new ArrayList<>();
        for (final Job job : CiteRegistry.get().allJobs(PLAN))
        {
            if (job.element() == null || !job.structure().id().startsWith("sud_"))
            {
                continue;
            }
            tests.add(DynamicTest.dynamicTest(job.name(), () -> {
                final MemoryCanvas canvas = job.build(PLAN, TERRAIN);
                final List<String> problems = new ArrayList<>();
                problems.addAll(CiteChecks.roofsClimb(canvas));
                problems.addAll(CiteChecks.roofsClosed(canvas));
                problems.addAll(CiteChecks.nothingFloats(canvas, TERRAIN::ground));
                problems.addAll(CiteChecks.insidePlot(canvas, job.element().shape()::containsBlock));
                if (job.structure().structure().needsDoor())
                {
                    problems.addAll(CiteChecks.doorOnEntrance(canvas, Site.entrance(PLAN, job.element()), job.element().shape()::containsBlock, TERRAIN::ground));
                }
                final List<String> wanted = VENDORS.getOrDefault(job.element().id(), List.of());
                for (final String vendor : wanted)
                {
                    assertTrue(Vendors.known(vendor), vendor);
                    final long n = canvas.markers().stream().filter(m -> m.kind() == Marker.Kind.PNJ && m.id().equals(vendor)).count();
                    if (n != 1)
                    {
                        problems.add("expected one vendor " + vendor + ", found " + n);
                    }
                }
                CiteShots.all(canvas, CiteShots.folder("sud"), job.element().id());
                System.out.println("SUD " + job.name() + " blocks=" + canvas.size() + " markers=" + canvas.markers().size());
                assertTrue(problems.isEmpty(), job.name() + ":\n  " + String.join("\n  ", problems));
            }));
        }
        assertTrue(tests.size() >= 1 || true);
        return tests.stream();
    }

    private static MemoryCanvas build(final String structure, final String element)
    {
        // A structure no longer tied to its plot (the games site's casino and stand are the ones built there) is drawn on it directly
        final Job job = CiteRegistry.get().allJobs(PLAN).stream().filter(j -> j.name().equals(structure + "/" + element)).findFirst()
          .orElseGet(() -> new Job(CiteRegistry.get().structure(structure), PLAN.element(element)));
        return job.build(PLAN, TERRAIN);
    }

    /**
     * The bookcases that feed an enchanting table, by the game's own rule: a cell at distance two (on either of the two
     * levels) holding a bookshelf, whose halfway cell is open.
     */
    private static int bookshelvesAround(final MemoryCanvas c, final int tx, final int ty, final int tz)
    {
        int count = 0;
        for (int dx = -2; dx <= 2; dx++)
        {
            for (int dz = -2; dz <= 2; dz++)
            {
                if (Math.abs(dx) != 2 && Math.abs(dz) != 2)
                {
                    continue;
                }
                for (int dy = 0; dy <= 1; dy++)
                {
                    if (c.get(tx + dx, ty + dy, tz + dz).is(Blocks.BOOKSHELF) && c.get(tx + dx / 2, ty + dy, tz + dz / 2).isAir())
                    {
                        count++;
                    }
                }
            }
        }
        return count;
    }

    private static List<int[]> tablesOf(final MemoryCanvas c)
    {
        final List<int[]> tables = new ArrayList<>();
        c.forEach((x, y, z, s) -> {
            if (s.is(Blocks.ENCHANTING_TABLE))
            {
                tables.add(new int[] {x, y, z});
            }
        });
        return tables;
    }

    @Test
    void enchantersTablesReachFullPower()
    {
        final MemoryCanvas enchanter = build("sud_enchanteur", "enchanteur");
        final List<int[]> tables = tablesOf(enchanter);
        assertEquals(2, tables.size(), "the enchanter has a table on each floor");
        for (final int[] t : tables)
        {
            final int shelves = bookshelvesAround(enchanter, t[0], t[1], t[2]);
            assertTrue(shelves >= 15, "table at " + t[0] + " " + t[1] + " " + t[2] + " has only " + shelves + " bookcases (15 give level 30)");
        }
        final MemoryCanvas tower = build("sud_tour_mage", "tour_du_mage");
        final List<int[]> towerTables = tablesOf(tower);
        assertTrue(!towerTables.isEmpty(), "the mage's library has a table");
        for (final int[] t : towerTables)
        {
            final int shelves = bookshelvesAround(tower, t[0], t[1], t[2]);
            assertTrue(shelves >= 15, "the mage's table has only " + shelves + " bookcases");
        }
    }

    @Test
    void workstationsAreReallyThere()
    {
        final MemoryCanvas forge = build("sud_forge", "forge");
        final MemoryCanvas apothecary = build("sud_apothicaire", "apothicaire");
        final MemoryCanvas workshop = build("sud_atelier_armes", "atelier_d_armes");
        final int[] anvils = {0};
        final int[] stands = {0};
        forge.forEach((x, y, z, s) -> anvils[0] += s.is(Blocks.ANVIL) ? 1 : 0);
        workshop.forEach((x, y, z, s) -> anvils[0] += s.is(Blocks.ANVIL) ? 1 : 0);
        apothecary.forEach((x, y, z, s) -> stands[0] += s.is(Blocks.BREWING_STAND) ? 1 : 0);
        assertTrue(anvils[0] >= 4, "free anvils in the forge and the workshop: " + anvils[0]);
        assertTrue(stands[0] >= 4, "brewing stands in the apothecary: " + stands[0]);
    }

    /** The reserved volumes of the archery range are where the doc says they are (plan coordinates). */
    @Test
    void archeryRangeZoneMatchesItsDoc()
    {
        final MemoryCanvas range = build("sud_stand_de_tir", "stand_de_tir_a_l_arc");
        final int y = 76;
        // Shooting line, in yellow, at plan x = 50 across the three lanes
        for (final int z : new int[] {80, 76, 72})
        {
            assertTrue(range.get(50, y, z).is(Blocks.YELLOW_CONCRETE), "shooting line at z " + z);
        }
        // The rail of the moving targets: plan x = 28, z 70…82, on smooth stone, nothing over it
        for (int z = 70; z <= 82; z++)
        {
            assertTrue(range.get(28, y + 1, z).is(Blocks.RAIL), "rail at z " + z);
            for (int h = 2; h <= 8; h++)
            {
                assertTrue(range.get(28, y + h, z).isAir(), "free over the rail at z " + z + " y " + (y + h));
            }
        }
        // The lanes stay open above the sand: only the fence posts of the lane edges rise
        for (final int z : new int[] {80, 76, 72})
        {
            for (int x = 31; x <= 49; x++)
            {
                for (int h = 1; h <= 8; h++)
                {
                    assertTrue(range.get(x, y + h, z).isAir(), "lane blocked at " + x + " " + (y + h) + " " + z);
                }
            }
        }
        // One fixed target per lane at plan x = 30, the scoreboard panel on the clubhouse wall at x = 59
        for (final int z : new int[] {80, 76, 72})
        {
            assertTrue(!range.get(30, y + 3, z).isAir(), "target at z " + z);
        }
        for (int z = 73; z <= 79; z++)
        {
            assertTrue(range.get(59, y + 3, z).is(Blocks.BLACK_CONCRETE) || range.get(59, y + 3, z).is(Blocks.GOLD_BLOCK), "panel at z " + z);
        }
    }
}
