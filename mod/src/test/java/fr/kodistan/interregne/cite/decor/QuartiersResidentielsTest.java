package fr.kodistan.interregne.cite.decor;

import fr.kodistan.interregne.cite.CitePlan;
import fr.kodistan.interregne.cite.CiteTerrain;
import fr.kodistan.interregne.cite.build.CiteRegistry;
import fr.kodistan.interregne.cite.build.CiteRegistry.Job;
import fr.kodistan.interregne.cite.build.MemoryCanvas;

import net.minecraft.core.BlockPos;

import org.junit.jupiter.api.Test;

import java.util.HashSet;
import java.util.Set;

import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * The two residential quarters must read as a town from above, not as lawns: a good share of their ground carries a
 * house roof, while some plots stay bare for the players' huts.
 */
class QuartiersResidentielsTest
{
    private static final CitePlan PLAN = CitePlan.load();
    private static final CiteTerrain TERRAIN = new CiteTerrain(PLAN);

    @Test
    void housesFillTheResidentialQuarters()
    {
        int zones = 0;
        long roofed = 0;
        long area = 0;
        for (final Job job : CiteRegistry.get().jobs(PLAN, CiteRegistry.DECOR))
        {
            if (job.structure().id().equals(ZonesLibres.ID) && job.element() != null)
            {
                zones++;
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
        }
        assertTrue(zones >= 6, "residential terraces: " + zones);
        assertTrue(roofed >= area * 0.2, "house roofs cover " + roofed + " of " + area + " blocks of the quarters");
        assertTrue(roofed <= area * 0.6, "some plots must stay bare for the huts: " + roofed + " of " + area);
    }
}
