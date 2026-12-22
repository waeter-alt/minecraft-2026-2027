package fr.kodistan.interregne.cite.kit;

import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.util.RandomSource;
import net.minecraft.world.level.block.LeavesBlock;
import net.minecraft.world.level.block.state.BlockState;

/**
 * A kit hedge (kind {@code leaves}): drawn like foliage (not occluding, faces between two hedges skipped), so the holes
 * of its texture never show the void; always persistent, it never decays.
 */
public class KitHaieBlock extends LeavesBlock
{
    public KitHaieBlock(final Properties properties)
    {
        super(properties);
        registerDefaultState(defaultBlockState().setValue(PERSISTENT, true));
    }

    @Override
    protected boolean isRandomlyTicking(final BlockState state)
    {
        return false;
    }

    @Override
    protected void randomTick(final BlockState state, final ServerLevel level, final BlockPos pos, final RandomSource random)
    {
    }
}
