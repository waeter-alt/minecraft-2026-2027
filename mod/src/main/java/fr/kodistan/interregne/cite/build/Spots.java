package fr.kodistan.interregne.cite.build;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.level.EmptyBlockGetter;
import net.minecraft.world.level.block.LeavesBlock;
import net.minecraft.world.level.block.state.BlockState;
import org.jetbrains.annotations.Nullable;

/**
 * Where a living marker can really stand. A marker asked for a cell inside a hedge, a bed of flowers or a piece of furniture
 * would suffocate its animal or bury its figurant, so each one is moved to the nearest cell with two blocks of air above a
 * floor, within three blocks of the asked one.
 */
public final class Spots
{
    private Spots()
    {
    }

    /**
     * The nearest standing cell (local x, y, z) to the asked one, or null when there is none within three blocks.
     */
    @Nullable
    public static int[] free(final Site site, final int x, final int y, final int z)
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
                            return new int[] {px, py, pz};
                        }
                    }
                }
            }
        }
        return null;
    }

    public static void animal(final Site site, final int x, final int y, final int z, final String entity, final String name)
    {
        final int[] p = free(site, x, y, z);
        if (p != null)
        {
            site.animal(p[0], p[1], p[2], entity, name);
        }
    }

    /**
     * A figurant (guard, passer-by, courtier…) on the nearest standing cell, looking toward {@code facing}; {@code tag} tells
     * the several of one kind in a place apart.
     */
    public static void figurant(final Site site, final int x, final int y, final int z, final Direction facing, final String id, final String tag)
    {
        final int[] p = free(site, x, y, z);
        if (p != null)
        {
            site.figurant(p[0], p[1], p[2], facing, id, tag);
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
