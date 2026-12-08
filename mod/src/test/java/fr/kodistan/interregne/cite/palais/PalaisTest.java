package fr.kodistan.interregne.cite.palais;

import fr.kodistan.interregne.cite.CitePlan;
import fr.kodistan.interregne.cite.CitePlan.Element;
import fr.kodistan.interregne.cite.CiteTerrain;
import fr.kodistan.interregne.cite.build.CiteChecks;
import fr.kodistan.interregne.cite.build.CiteRegistry;
import fr.kodistan.interregne.cite.build.CiteRegistry.Job;
import fr.kodistan.interregne.cite.build.CiteShots;
import fr.kodistan.interregne.cite.build.MemoryCanvas;
import fr.kodistan.interregne.cite.build.Site;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.material.MapColor;
import org.junit.jupiter.api.DynamicTest;
import org.junit.jupiter.api.TestFactory;

import java.util.ArrayList;
import java.util.List;
import java.util.stream.Stream;

import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * The palace work site alone, for quick turns: every structure of the "palais" package on its real plot, with the same
 * checks as the city-wide test and its pictures in build/cite-shots/palais/. Run:
 * ./gradlew test --tests "fr.kodistan.interregne.cite.palais.*"
 */
class PalaisTest
{
    private static final CitePlan     PLAN     = CitePlan.load();
    private static final CiteTerrain  TERRAIN  = new CiteTerrain(PLAN);
    private static final CiteRegistry REGISTRY = CiteRegistry.get();

    @TestFactory
    Stream<DynamicTest> palaceStructures()
    {
        final List<DynamicTest> tests = new ArrayList<>();
        for (final Job job : REGISTRY.allJobs(PLAN))
        {
            if (!job.structure().structure().getClass().getName().contains(".palais."))
            {
                continue;
            }
            tests.add(DynamicTest.dynamicTest(job.name(), () -> {
                final MemoryCanvas canvas = job.build(PLAN, TERRAIN);
                final List<String> problems = new ArrayList<>();
                problems.addAll(CiteChecks.roofsClimb(canvas));
                problems.addAll(CiteChecks.roofsClosed(canvas));
                problems.addAll(CiteChecks.nothingFloats(canvas, TERRAIN::ground));
                final Element e = job.element();
                if (e != null)
                {
                    problems.addAll(CiteChecks.insidePlot(canvas, e.shape()::containsBlock));
                    if (job.structure().structure().needsDoor())
                    {
                        problems.addAll(CiteChecks.doorOnEntrance(canvas, Site.entrance(PLAN, e), e.shape()::containsBlock, TERRAIN::ground));
                    }
                    final MemoryCanvas seen = visible(canvas);
                    CiteShots.all(seen, CiteShots.folder("palais"), e.id());
                    if (e.id().equals("palais_imperial"))
                    {
                        sections(seen);
                    }
                }
                assertTrue(problems.isEmpty(), job.name() + ":\n  " + String.join("\n  ", problems));
            }));
        }
        return tests.stream();
    }

    /** Everything of the palace work site together, seen from above: build/cite-shots/palais/plateforme-dessus.png. */
    @org.junit.jupiter.api.Test
    void drawThePlatform()
    {
        final MemoryCanvas all = new MemoryCanvas();
        for (final Job job : REGISTRY.allJobs(PLAN))
        {
            if (job.structure().structure().getClass().getName().contains(".palais."))
            {
                visible(job.build(PLAN, TERRAIN)).forEach(all::set);
            }
        }
        final int[] b = all.bounds();
        CiteShots.write(CiteShots.top(all, b, 4), new java.io.File(CiteShots.folder("palais"), "plateforme-dessus.png"));
    }

    /**
     * The kit's blocks have no map colour, so the pictures would leave them out (roofs, trim, banners): a copy with a
     * vanilla stand-in of the same colour is drawn instead. The checks above ran on the real blocks.
     */
    private static MemoryCanvas visible(final MemoryCanvas canvas)
    {
        final MemoryCanvas copy = new MemoryCanvas();
        canvas.forEach((x, y, z, s) -> copy.set(x, y, z, standIn(s)));
        return copy;
    }

    private static BlockState standIn(final BlockState s)
    {
        if (s.isAir() || !s.getBlock().builtInRegistryHolder().key().location().getNamespace().equals("interregne")
              || s.getMapColor(net.minecraft.world.level.EmptyBlockGetter.INSTANCE, net.minecraft.core.BlockPos.ZERO) != MapColor.NONE)
        {
            return s;
        }
        final String id = s.getBlock().builtInRegistryHolder().key().location().getPath();
        if (id.startsWith("tuile_rouge"))
        {
            return Blocks.BRICKS.defaultBlockState();
        }
        if (id.startsWith("tuile_ardoise"))
        {
            return Blocks.DEEPSLATE_TILES.defaultBlockState();
        }
        if (id.startsWith("tuile_violette"))
        {
            return Blocks.PURPUR_BLOCK.defaultBlockState();
        }
        if (id.startsWith("crepi") || id.startsWith("colombage"))
        {
            return Blocks.WHITE_TERRACOTTA.defaultBlockState();
        }
        if (id.startsWith("jardiniere") || id.startsWith("haie"))
        {
            return Blocks.AZALEA_LEAVES.defaultBlockState();
        }
        if (id.startsWith("banniere") || id.startsWith("auvent_raye_rouge"))
        {
            return Blocks.RED_WOOL.defaultBlockState();
        }
        if (id.startsWith("girouette") || id.startsWith("lanterne"))
        {
            return Blocks.GOLD_BLOCK.defaultBlockState();
        }
        if (id.startsWith("gemme"))
        {
            return Blocks.AMETHYST_BLOCK.defaultBlockState();
        }
        if (id.startsWith("banc") || id.startsWith("etal"))
        {
            return Blocks.SPRUCE_PLANKS.defaultBlockState();
        }
        return Blocks.STONE.defaultBlockState();
    }

    /** Plan slices and vertical cuts of the palace, to look at its rooms: build/cite-shots/palais/coupe-*.png. */
    private static void sections(final MemoryCanvas seen)
    {
        final int[] b = seen.bounds();
        final int g = 100;
        final int[] levels = {g + 6, g + 16, g + 24, g + 33};
        for (int i = 0; i < levels.length; i++)
        {
            final MemoryCanvas cut = new MemoryCanvas();
            final int y = levels[i];
            seen.forEach((x, yy, z, s) -> {
                if (yy <= y)
                {
                    cut.set(x, yy, z, s);
                }
            });
            CiteShots.write(CiteShots.top(cut, cut.bounds(), 10), new java.io.File(CiteShots.folder("palais"), "coupe-plan" + i + ".png"));
        }
        final MemoryCanvas ns = new MemoryCanvas();
        final MemoryCanvas ew = new MemoryCanvas();
        seen.forEach((x, y, z, s) -> {
            if (x >= -1)
            {
                ns.set(x, y, z, s);
            }
            if (z >= -233)
            {
                ew.set(x, y, z, s);
            }
        });
        CiteShots.write(CiteShots.side(ns, ns.bounds(), 3, 12), new java.io.File(CiteShots.folder("palais"), "coupe-nordsud.png"));
        CiteShots.write(CiteShots.side(ew, ew.bounds(), 1, 12), new java.io.File(CiteShots.folder("palais"), "coupe-estouest.png"));
    }
}
