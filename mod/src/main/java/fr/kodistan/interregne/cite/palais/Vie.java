package fr.kodistan.interregne.cite.palais;

import fr.kodistan.interregne.cite.build.Canvas;
import fr.kodistan.interregne.cite.build.Site;
import net.minecraft.core.BlockPos;
import net.minecraft.world.level.EmptyBlockGetter;
import net.minecraft.world.level.block.LeavesBlock;
import net.minecraft.world.level.block.state.BlockState;

/**
 * The animals of the palace and its gardens. A marker asked for a cell inside a hedge or a bed of flowers would suffocate its
 * animal, so each one is moved to the nearest cell with two blocks of air above a floor, within three blocks of the asked one.
 */
final class Vie
{
    private Vie()
    {
    }

    static void animal(final Site site, final int x, final int y, final int z, final String entity, final String name)
    {
        final Canvas c = site.canvas();
        for (int r = 0; r <= 3; r++)
        {
            for (int dx = -r; dx <= r; dx++)
            {
                for (int dz = -r; dz <= r; dz++)
                {
                    if (Math.max(Math.abs(dx), Math.abs(dz)) != r)
                    {
                        continue;
                    }
                    for (final int dy : new int[] {0, 1, -1, 2, -2})
                    {
                        final int px = x + dx;
                        final int py = y + dy;
                        final int pz = z + dz;
                        if (c.get(px, py, pz).isAir() && c.get(px, py + 1, pz).isAir() && floor(site, c.get(px, py - 1, pz), px, py - 1, pz))
                        {
                            site.animal(px, py, pz, entity, name);
                            return;
                        }
                    }
                }
            }
        }
    }

    private static boolean floor(final Site site, final BlockState s, final int x, final int y, final int z)
    {
        if (s.isAir())
        {
            // Undrawn: the terrain's own ground, when this is at its level
            return y <= site.ground(x, z) && site.inside(x, z);
        }
        return !(s.getBlock() instanceof LeavesBlock) && s.getFluidState().isEmpty() && !s.getCollisionShape(EmptyBlockGetter.INSTANCE, BlockPos.ZERO).isEmpty();
    }
}
