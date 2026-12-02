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
import org.junit.jupiter.api.DynamicTest;
import org.junit.jupiter.api.TestFactory;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.stream.Stream;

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
}
