package fr.kodistan.interregne.cite.decor;

import fr.kodistan.interregne.cite.CitePlan;
import fr.kodistan.interregne.cite.CiteTerrain;
import fr.kodistan.interregne.cite.build.CiteRegistry;
import fr.kodistan.interregne.cite.build.CiteRegistry.Job;
import fr.kodistan.interregne.cite.build.MemoryCanvas;
import fr.kodistan.interregne.cite.build.Site;

import net.minecraft.core.BlockPos;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;

import org.junit.jupiter.api.Test;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * The residential terraces keep one house plot in three (Duncan, 2026-12-08): the streets still read as a town from
 * above, spread so that no street is left empty, and the plots given back are flat grass a hut can go down on.
 */
class QuartiersResidentielsTest
{
    private static final CitePlan PLAN = CitePlan.load();
    private static final CiteTerrain TERRAIN = new CiteTerrain(PLAN);

    private static List<Job> terraces()
    {
        final List<Job> jobs = new ArrayList<>();
        for (final Job job : CiteRegistry.get().jobs(PLAN, CiteRegistry.DECOR))
        {
            if (job.structure().id().equals(ZonesLibres.ID) && job.element() != null)
            {
                jobs.add(job);
            }
        }
        assertTrue(jobs.size() >= 6, "residential terraces: " + jobs.size());
        return jobs;
    }

    private static ZonesLibres.Layout layout(final Job job)
    {
        return ZonesLibres.layout(job.site(PLAN, TERRAIN, new MemoryCanvas()));
    }

    @Test
    void oneHousePlotInThreeIsKeptOnEveryTerrace()
    {
        int before = 0;
        int after = 0;
        for (final Job job : terraces())
        {
            final ZonesLibres.Layout l = layout(job);
            final int whole = l.houses().size();
            System.out.println("QUARTIER " + job.name() + " parcelles de huttes " + l.plots().values().stream().filter(v -> v == ZonesLibres.HUT_PLOT).count());
            final int kept = l.kept().size();
            System.out.println("QUARTIER " + job.name() + " maisons gardées " + kept + " sur " + whole);
            before += whole;
            after += kept;
            if (whole == 0)
            {
                assertEquals(0, kept, job.name());
                continue;
            }
            assertTrue(kept >= 1, job.name() + " keeps no house");
            assertTrue(Math.abs(kept * 3 - whole) <= 3, job.name() + " keeps " + kept + " house plots of " + whole);
            for (final long k : l.houses())
            {
                assertEquals((Integer) (l.kept().contains(k) ? ZonesLibres.HOUSES : ZonesLibres.HUT_PLOT), l.plots().get(k), job.name() + " plot " + (k >> 32) + "," + (int) k);
            }
        }
        System.out.println("QUARTIERS maisons gardées " + after + " sur " + before);
        assertTrue(before > 0, "no house plot on any terrace");
    }

    @Test
    void everyStreetKeepsHousesAndNoTwoKeptPlotsTouch()
    {
        for (final Job job : terraces())
        {
            final ZonesLibres.Layout l = layout(job);
            final Map<Integer, List<Integer>> rows = new HashMap<>();
            final Map<Integer, List<Integer>> keptRows = new HashMap<>();
            for (final long k : l.houses())
            {
                rows.computeIfAbsent((int) k, r -> new ArrayList<>()).add((int) (k >> 32));
                if (l.kept().contains(k))
                {
                    keptRows.computeIfAbsent((int) k, r -> new ArrayList<>()).add((int) (k >> 32));
                }
            }
            for (final Map.Entry<Integer, List<Integer>> row : rows.entrySet())
            {
                final List<Integer> kept = keptRows.getOrDefault(row.getKey(), List.of());
                if (row.getValue().size() >= 3)
                {
                    assertTrue(!kept.isEmpty(), job.name() + ": row " + row.getKey() + " of " + row.getValue().size() + " house plots keeps none");
                }
                for (final int a : kept)
                {
                    assertTrue(!kept.contains(a + 1), job.name() + ": kept plots " + a + " and " + (a + 1) + " touch in row " + row.getKey());
                }
            }
        }
    }

    /**
     * Counting the kept plots is not enough: a kept plot where no house fits used to fall back to bare ground, and terrace
     * y78 kept 2 plots of 6 without a single roof. Each kept plot must show a roof, so each terrace with house plots does.
     */
    @Test
    void everyKeptPlotShowsARoof()
    {
        for (final Job job : terraces())
        {
            final Site site = job.site(PLAN, TERRAIN, new MemoryCanvas());
            final ZonesLibres.Layout l = ZonesLibres.layout(site);
            final MemoryCanvas canvas = job.build(PLAN, TERRAIN);
            final Set<Long> roofs = new HashSet<>();
            canvas.roofBlocks().forEach(p -> roofs.add(((long) BlockPos.getX(p) << 32) | (BlockPos.getZ(p) & 0xFFFFFFFFL)));
            for (final long k : l.kept())
            {
                final int x0 = l.x0(k);
                final int z0 = l.z0(k);
                boolean roofed = false;
                for (int x = x0; x < x0 + 27 && !roofed; x++)
                {
                    for (int z = z0; z < z0 + 19 && !roofed; z++)
                    {
                        roofed = roofs.contains(((long) site.planX(x, z) << 32) | (site.planZ(x, z) & 0xFFFFFFFFL));
                    }
                }
                assertTrue(roofed, job.name() + ": kept house plot " + (k >> 32) + "," + (int) k + " shows no roof");
            }
            if (!l.houses().isEmpty())
            {
                assertTrue(!roofs.isEmpty(), job.name() + " keeps " + l.kept().size() + " house plots but has no roof");
            }
        }
    }

    @Test
    void housesStillFillTheResidentialQuarters()
    {
        long roofed = 0;
        long area = 0;
        for (final Job job : terraces())
        {
            final MemoryCanvas canvas = job.build(PLAN, TERRAIN);
            final Set<Long> columns = new HashSet<>();
            canvas.roofBlocks().forEach(p -> columns.add(((long) BlockPos.getX(p) << 32) | (BlockPos.getZ(p) & 0xFFFFFFFFL)));
            final int[] b = canvas.bounds();
            long zoneArea = 0;
            for (int x = b[0]; x <= b[3]; x++)
            {
                for (int z = b[2]; z <= b[5]; z++)
                {
                    if (job.element().shape().containsBlock(x, z))
                    {
                        zoneArea++;
                    }
                }
            }
            System.out.println("QUARTIER " + job.name() + " roofed " + columns.size() + " of " + zoneArea);
            roofed += columns.size();
            area += zoneArea;
        }
        assertTrue(roofed >= area * 0.06, "the streets keep houses: roofs cover " + roofed + " of " + area + " blocks of the quarters");
        assertTrue(roofed <= area * 0.25, "two house plots in three are left for the huts: roofs cover " + roofed + " of " + area);
    }

    @Test
    void aFreedPlotIsFlatGrassWithNoTree()
    {
        int plots = 0;
        for (final Job job : terraces())
        {
            final Site site = job.site(PLAN, TERRAIN, new MemoryCanvas());
            final ZonesLibres.Layout l = ZonesLibres.layout(site);
            final MemoryCanvas canvas = job.build(PLAN, TERRAIN);
            for (final Map.Entry<Long, Integer> plot : l.plots().entrySet())
            {
                if (plot.getValue() != ZonesLibres.HUT_PLOT)
                {
                    continue;
                }
                plots++;
                final int x0 = l.x0(plot.getKey());
                final int z0 = l.z0(plot.getKey());
                final int level = ZonesLibres.hutLevel(site, l.ok(), x0, z0);
                // Every free column of the plot but the north-west corner, where the post stands
                for (int x = Math.max(0, x0); x < Math.min(l.ok().length, x0 + 27); x++)
                {
                    for (int z = Math.max(0, z0); z < Math.min(l.ok()[0].length, z0 + 19); z++)
                    {
                        if (!l.ok()[x][z] || x == x0 && z == z0)
                        {
                            continue;
                        }
                        final int px = site.planX(x, z);
                        final int pz = site.planZ(x, z);
                        final String where = job.name() + " hut plot at " + px + "," + pz;
                        assertEquals(Blocks.GRASS_BLOCK.defaultBlockState(), canvas.get(px, level, pz), where + ": no grass at the plot's level " + level);
                        for (int y = level + 2; y <= level + 12; y++)
                        {
                            final BlockState above = canvas.get(px, y, pz);
                            assertTrue(above.isAir(), where + ": " + above + " stands " + (y - level) + " blocks high");
                        }
                    }
                }
            }
        }
        assertTrue(plots > 0, "no plot given back to the huts");
    }
}
