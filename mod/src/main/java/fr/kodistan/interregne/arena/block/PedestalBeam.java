package fr.kodistan.interregne.arena.block;

import net.minecraft.core.BlockPos;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;

/**
 * How high a beam of light may rise from a place of the arena (retours 3): up to the first block that has a collision, so
 * that a buried pedestal or zone never shows through the floor above. Barriers and light blocks, unseen, do not stop it,
 * nor do water and lava (no collision). Pure reading of the blocks: the same on the server and the client.
 */
public final class PedestalBeam
{
    private PedestalBeam()
    {
    }

    /**
     * @param pos where the beam starts (its own block is not looked at: the pedestal, or the air of a zone's centre)
     * @param max the highest the beam goes, in blocks
     * @return the height of the beam from the bottom of {@code pos} to the underside of the first block that stops it, at
     *   least 1 and at most {@code max}
     */
    public static int height(final BlockGetter level, final BlockPos pos, final int max)
    {
        final BlockPos.MutableBlockPos above = pos.mutable();
        for (int height = 1; height < max; height++)
        {
            above.setY(pos.getY() + height);
            if (stops(level, above))
            {
                return height;
            }
        }
        return Math.max(1, max);
    }

    private static boolean stops(final BlockGetter level, final BlockPos pos)
    {
        final BlockState state = level.getBlockState(pos);
        return !state.is(Blocks.BARRIER) && !state.is(Blocks.LIGHT) && !state.getCollisionShape(level, pos).isEmpty();
    }
}
