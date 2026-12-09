package fr.kodistan.interregne.cite.palais;

import fr.kodistan.interregne.cite.CitePlan;
import fr.kodistan.interregne.cite.CitePlan.Element;
import fr.kodistan.interregne.cite.CiteTerrain;
import fr.kodistan.interregne.cite.build.CiteRegistry;
import fr.kodistan.interregne.cite.build.CiteRegistry.Job;
import fr.kodistan.interregne.cite.build.MemoryCanvas;
import net.minecraft.core.Direction;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.SlabBlock;
import net.minecraft.world.level.block.state.BlockState;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.atomic.AtomicInteger;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * What the palace work site promises beyond "it stands": the throne, the four tiers of the treasure, the lecterns of the map
 * room, a stair one can walk down from the platform to the square, and water that stays where it was put.
 */
class PalaisFeaturesTest
{
    private static final CitePlan    PLAN    = CitePlan.load();
    private static final CiteTerrain TERRAIN = new CiteTerrain(PLAN);

    private static MemoryCanvas palace;
    private static MemoryCanvas stair;
    private static MemoryCanvas platform;

    @BeforeAll
    static void build()
    {
        platform = new MemoryCanvas();
        for (final Job job : CiteRegistry.get().allJobs(PLAN))
        {
            if (!job.structure().structure().getClass().getName().contains(".palais."))
            {
                continue;
            }
            final MemoryCanvas c = job.build(PLAN, TERRAIN);
            c.forEach(platform::set);
            if (job.name().equals("palais_imperial/palais_imperial"))
            {
                palace = c;
            }
            else if (job.name().equals("grand_escalier/grand_escalier"))
            {
                stair = c;
            }
        }
    }

    private static int count(final MemoryCanvas c, final String blockId)
    {
        final AtomicInteger n = new AtomicInteger();
        c.forEach((x, y, z, s) -> {
            if (s.getBlock().builtInRegistryHolder().key().location().toString().equals(blockId))
            {
                n.incrementAndGet();
            }
        });
        return n.get();
    }

    @Test
    void theThroneIsInTheHall()
    {
        assertEquals(1, count(palace, "interregne:trone_imperial"), "one imperial throne");
    }

    @Test
    void theTreasureHasFourTiers()
    {
        for (int tier = 0; tier < Tresor.TIERS.length; tier++)
        {
            final int[] t = Tresor.TIERS[tier];
            final int x = PLAN.element("palais_imperial") == null ? 0 : -50 + (t[0] + t[2]) / 2;
            final int z = -250 + (t[1] + t[3]) / 2;
            boolean found = false;
            for (int y = 101; y < 112; y++)
            {
                found |= palace.get(x, y, z).getBlock() == Blocks.GOLD_BLOCK
                           || palace.get(x, y, z).getBlock().builtInRegistryHolder().key().location().getPath().equals("tresor_de_la_banque");
            }
            assertTrue(found, "tier " + (tier + 1) + " of the treasure at " + x + " " + z);
        }
        assertTrue(count(palace, "interregne:tresor_de_la_banque") >= 150, "many piles of coins and bars");
    }

    @Test
    void theMapRoomHasItsLecterns()
    {
        assertTrue(count(palace, "minecraft:lectern") >= 12, "lecterns round the map table");
        assertTrue(count(palace, "minecraft:cartography_table") >= 2);
    }

    /** One can walk the stair's two outer lanes from the top to the bottom: a step is never more than one block. */
    @Test
    void theStairCanBeWalkedDown()
    {
        for (final int x : new int[] {11, 18})
        {
            double last = Double.NaN;
            for (int z = 0; z < GrandEscalier.D; z++)
            {
                final int px = -15 + x;
                final int pz = -130 + z;
                double surface = Double.NaN;
                for (int y = 110; y >= 70; y--)
                {
                    final BlockState s = stair.get(px, y, pz);
                    if (!s.isAir() && stair.get(px, y + 1, pz).isAir() && stair.get(px, y + 2, pz).isAir())
                    {
                        surface = y + (s.getBlock() instanceof SlabBlock ? 0.5 : 1.0);
                        break;
                    }
                }
                assertTrue(!Double.isNaN(surface), "a floor at lane " + x + ", row " + z);
                if (!Double.isNaN(last))
                {
                    assertTrue(Math.abs(surface - last) <= 1.0, "steps of at most a block at lane " + x + ", row " + z + ": " + last + " → " + surface);
                }
                last = surface;
            }
            assertEquals(79.0, last, "the stair ends at the square's level");
        }
    }

    /** Still water has solid sides: curbs, rims, walls; nothing leaks except the falls' own sheet of water. */
    @Test
    void waterStaysInItsBasin()
    {
        final List<String> leaks = new ArrayList<>();
        platform.forEach((x, y, z, s) -> {
            if (s.getBlock() != Blocks.WATER || leaks.size() > 5)
            {
                return;
            }
            for (final Direction d : Direction.Plane.HORIZONTAL)
            {
                final int nx = x + d.getStepX();
                final int nz = z + d.getStepZ();
                final BlockState n = platform.get(nx, y, nz);
                final boolean sheet = z >= -130 && d == Direction.SOUTH;
                if (n.isAir() && !sheet && !(y <= TERRAIN.ground(nx, nz) && !platform.drawn(nx, y, nz)))
                {
                    leaks.add("water open to the " + d + " at " + x + " " + y + " " + z);
                }
            }
        });
        assertTrue(leaks.isEmpty(), String.join("\n", leaks));
    }

    @Test
    void gardensStayOnThePlatform()
    {
        final Element platformShape = PLAN.element("plateforme_du_palais");
        final List<String> off = new ArrayList<>();
        for (final Job job : CiteRegistry.get().allJobs(PLAN))
        {
            if (!job.structure().id().equals("jardin_palais") && !job.structure().id().equals("canaux_palais"))
            {
                continue;
            }
            job.build(PLAN, TERRAIN).forEach((x, y, z, s) -> {
                if (!s.isAir() && !platformShape.shape().containsBlock(x, z) && off.size() < 5)
                {
                    off.add(job.name() + " builds off the platform at " + x + " " + y + " " + z);
                }
            });
        }
        assertTrue(off.isEmpty(), String.join("\n", off));
    }
}
