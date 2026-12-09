package fr.kodistan.interregne.cite.build;

import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.state.BlockState;

/**
 * The plan written into a world: plan (x, y, z) lands at (ox + x, y + off, oz + z), where (ox, oz) is the fountain and off
 * moves the plan's river (Y62) to the world's. Blocks go in without neighbour updates, like the terrain, so nothing
 * drops, flows or breaks while the city is half built; the generator fixes stair corners and fence links beforehand
 * ({@link ShapeFix}). Markers are not handled here: the generator's "pnj" layer reads them from the memory canvas.
 */
public final class WorldCanvas implements Canvas
{
    public static final int FLAGS = Block.UPDATE_CLIENTS | Block.UPDATE_KNOWN_SHAPE;

    private final ServerLevel level;
    private final int ox;
    private final int oz;
    private final int off;
    private final BlockPos.MutableBlockPos pos = new BlockPos.MutableBlockPos();

    public WorldCanvas(final ServerLevel level, final int ox, final int off, final int oz)
    {
        this.level = level;
        this.ox = ox;
        this.oz = oz;
        this.off = off;
    }

    public ServerLevel level()
    {
        return level;
    }

    public BlockPos toWorld(final int x, final int y, final int z)
    {
        return new BlockPos(ox + x, y + off, oz + z);
    }

    @Override
    public BlockState get(final int x, final int y, final int z)
    {
        return level.getBlockState(pos.set(ox + x, y + off, oz + z));
    }

    @Override
    public void set(final int x, final int y, final int z, final BlockState state)
    {
        pos.set(ox + x, y + off, oz + z);
        if (level.getBlockState(pos) != state)
        {
            level.setBlock(pos, state, FLAGS);
        }
    }

    @Override
    public void marker(final Marker marker)
    {
    }
}
