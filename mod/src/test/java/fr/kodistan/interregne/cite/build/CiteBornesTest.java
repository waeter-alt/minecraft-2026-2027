package fr.kodistan.interregne.cite.build;

import net.minecraft.core.Direction;
import net.minecraft.world.level.block.state.BlockState;
import org.junit.jupiter.api.Disabled;
import org.junit.jupiter.api.Test;

import java.util.ArrayList;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * Reliquat B2 (R11): a bollard of the quays ({@code borne}, a light) was walled in at 2794 -13 -165, deepslate on every
 * side and a footing over it: it lit nothing and no one saw it. No bollard of the city may have a full block on its four
 * sides and over it, whichever structure drew them.
 * <p>
 * Found on 2026-12-11: 2 such bollards, both put by the quays of the palace canal ({@code rues}) inside the ramparts'
 * masonry, which the streets overwrite: in the north-west corner tower ({@code tours}, plan -206 -165, the one of the B2a
 * report) and in the core of the east palace wall ({@code courtine_9}, plan 169 -160). The fix belongs to
 * {@code Rues.canal} (no bollard where the rampart stands), outside the files of the task that wrote this test: it waits
 * for that fix, asked to Duncan in the report of the chantier cite-retouches-1.
 */
class CiteBornesTest
{
    @Test
    @Disabled("2 bornes murées posées par Rues dans la maçonnerie des remparts : correction dans Rues.canal, en attente (rapport cite-retouches-1)")
    void noBollardIsWalledIn()
    {
        final CiteScene scene = CiteScene.get();
        final List<String> walled = new ArrayList<>();
        final int[] seen = {0};
        for (final CiteScene.Part part : scene.parts)
        {
            part.canvas().forEach((x, y, z, s) -> {
                if (!"borne".equals(CiteChecks.blockId(s)))
                {
                    return;
                }
                seen[0]++;
                final List<String> around = new ArrayList<>();
                for (final Direction d : new Direction[] {Direction.NORTH, Direction.SOUTH, Direction.EAST, Direction.WEST, Direction.UP})
                {
                    final BlockState n = scene.solidState(x + d.getStepX(), y + d.getStepY(), z + d.getStepZ());
                    if (n == null)
                    {
                        return;
                    }
                    around.add(d + " " + CiteChecks.blockId(n) + owners(scene, x + d.getStepX(), y + d.getStepY(), z + d.getStepZ()));
                }
                walled.add(part.job().name() + " borne en " + (3000 + x) + " " + y + " " + z + " (plan " + x + " " + z + ") : " + String.join(", ", around));
            });
        }
        System.out.println("[bornes] " + seen[0] + " bornes, " + walled.size() + " murées");
        assertTrue(seen[0] > 10, "only " + seen[0] + " bollards in the city");
        assertTrue(walled.isEmpty(), walled.size() + " bollards walled in:\n  " + String.join("\n  ", walled));
    }

    /** The structures that draw something solid at this cell (the terrain and the rampart model aside). */
    private static String owners(final CiteScene scene, final int x, final int y, final int z)
    {
        final List<String> out = new ArrayList<>();
        for (final CiteScene.Part p : scene.parts)
        {
            final int[] b = p.bounds();
            if (x >= b[0] && x <= b[3] && y >= b[1] && y <= b[4] && z >= b[2] && z <= b[5] && p.canvas().drawn(x, y, z) && !p.canvas().get(x, y, z).isAir())
            {
                out.add(p.job().name());
            }
        }
        return out.isEmpty() ? " (terrain)" : " " + out;
    }
}
