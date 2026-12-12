package fr.kodistan.interregne.cite.foule;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.shapes.VoxelShape;

/**
 * Whether a body can stand in a cell of a real world: its feet free (a slab or a carpet laid in their own cell is a
 * floor), its head free, no water in either nor under the feet, and something to stand on. The same rules as the
 * city's figurants (CiteSpawnsClearTest), on blocks instead of the plan.
 */
public final class FouleSol
{
    private FouleSol()
    {
    }

    /** The world read through a shift: the plan's cell (x, y, z) is the world's (x + dx, y + dy, z + dz). */
    public static FouleVoies.Sol monde(final BlockGetter level, final int dx, final int dy, final int dz)
    {
        final BlockPos.MutableBlockPos p = new BlockPos.MutableBlockPos();
        return (x, y, z) -> {
            final double feet = hauteur(level, p.set(x + dx, y + dy, z + dz));
            if (feet > 0.5 || mouille(level, p))
            {
                return false;
            }
            if (hauteur(level, p.set(x + dx, y + dy + 1, z + dz)) > 0 || mouille(level, p))
            {
                return false;
            }
            p.set(x + dx, y + dy - 1, z + dz);
            if (mouille(level, p))
            {
                return false;
            }
            return feet > 0 || hauteur(level, p) > 0;
        };
    }

    /** Top of the cell's collision shape: 0 without one, 1 for a full block. */
    private static double hauteur(final BlockGetter level, final BlockPos pos)
    {
        final BlockState s = level.getBlockState(pos);
        final VoxelShape shape = s.getCollisionShape(level, pos);
        return shape.isEmpty() ? 0 : shape.max(Direction.Axis.Y);
    }

    private static boolean mouille(final BlockGetter level, final BlockPos pos)
    {
        return !level.getBlockState(pos).getFluidState().isEmpty();
    }
}
