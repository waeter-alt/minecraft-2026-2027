package fr.kodistan.interregne.cite.palais;

import fr.kodistan.interregne.cite.build.CiteScene;
import net.minecraft.world.level.block.LeavesBlock;
import net.minecraft.world.level.block.RotatedPillarBlock;
import org.junit.jupiter.api.Test;

import java.util.Map;
import java.util.TreeMap;

import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * The foot of the great stair reads clear from the square: no tree of the city stands or hangs within a few blocks of the
 * stair's parapets (x -15 and 14), above head height, along its lower half, from landing C down to the gate piers (capture escalier_1_pied: the great tree of the
 * lanterns hung over the west pier, the willow of the lily pond over the east one).
 */
class PiedEscalierTest
{
    private static final int WEST = -15;
    private static final int EAST = 14;
    private static final int MARGIN = 6;
    /** Shrubs and hedges as high as a walker are welcome beside the parapets: a tree is what stands above head height. */
    private static final int HEAD = 83;

    @Test
    void noTreeHangsOverTheFootOfTheStair()
    {
        final Map<String, int[]> found = new TreeMap<>();
        for (final CiteScene.Part p : CiteScene.get().parts)
        {
            if (p.job().name().startsWith("grand_escalier/"))
            {
                continue;
            }
            p.canvas().forEach((x, y, z, s) -> {
                if (x < WEST - MARGIN || x > EAST + MARGIN || z < -50 || z > -20 || y < HEAD)
                {
                    return;
                }
                final boolean leaf = s.getBlock() instanceof LeavesBlock;
                final boolean log = s.getBlock() instanceof RotatedPillarBlock && s.getBlock().getDescriptionId().endsWith("_log");
                if (leaf || log)
                {
                    final int[] e = found.computeIfAbsent(p.job().name(), q -> new int[] {999, 999, 999, -999, -999, -999, 0});
                    e[0] = Math.min(e[0], x); e[1] = Math.min(e[1], y); e[2] = Math.min(e[2], z);
                    e[3] = Math.max(e[3], x); e[4] = Math.max(e[4], y); e[5] = Math.max(e[5], z); e[6]++;
                }
            });
        }
        final StringBuilder b = new StringBuilder();
        found.forEach((k, e) -> b.append("\n  ").append(k).append(" : ").append(e[6]).append(" blocs, x ").append(e[0]).append("..").append(e[3])
          .append(" y ").append(e[1]).append("..").append(e[4]).append(" z ").append(e[2]).append("..").append(e[5]));
        System.out.println("PIED " + (found.isEmpty() ? "dégagé" : b));
        assertTrue(found.isEmpty(), "arbres à moins de " + MARGIN + " blocs des parapets, au pied du grand escalier :" + b);
    }
}
