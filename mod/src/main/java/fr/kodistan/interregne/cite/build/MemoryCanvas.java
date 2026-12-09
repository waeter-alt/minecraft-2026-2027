package fr.kodistan.interregne.cite.build;

import it.unimi.dsi.fastutil.longs.Long2ObjectLinkedOpenHashMap;
import it.unimi.dsi.fastutil.longs.LongOpenHashSet;
import it.unimi.dsi.fastutil.longs.LongSet;
import net.minecraft.core.BlockPos;
import net.minecraft.world.level.EmptyBlockGetter;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

/**
 * A canvas in memory: what the tests check and draw, and what the generator fills before copying it to the world a few
 * thousand blocks per tick. Air that was drawn is kept (it clears the world), unlike air that was never drawn.
 */
public final class MemoryCanvas implements Canvas
{
    public interface BlockVisitor
    {
        void accept(int x, int y, int z, BlockState state);
    }

    private final Long2ObjectLinkedOpenHashMap<BlockState> blocks = new Long2ObjectLinkedOpenHashMap<>();
    private final List<Marker> markers = new ArrayList<>();
    private final LongSet roof = new LongOpenHashSet();

    @Override
    public BlockState get(final int x, final int y, final int z)
    {
        final BlockState state = blocks.get(BlockPos.asLong(x, y, z));
        return state == null ? Blocks.AIR.defaultBlockState() : state;
    }

    /**
     * Whether something, air included, was drawn here.
     */
    public boolean drawn(final int x, final int y, final int z)
    {
        return blocks.containsKey(BlockPos.asLong(x, y, z));
    }

    @Override
    public void set(final int x, final int y, final int z, final BlockState state)
    {
        blocks.put(BlockPos.asLong(x, y, z), state);
    }

    @Override
    public void marker(final Marker marker)
    {
        markers.add(marker);
    }

    @Override
    public void roof(final int x, final int y, final int z)
    {
        roof.add(BlockPos.asLong(x, y, z));
    }

    public List<Marker> markers()
    {
        return Collections.unmodifiableList(markers);
    }

    public boolean isRoof(final int x, final int y, final int z)
    {
        return roof.contains(BlockPos.asLong(x, y, z));
    }

    /**
     * Whether this is a full block of a roof, under its surface: reported with {@link Canvas#roofFill} (or
     * {@link Canvas#roof}) and still a full cube.
     */
    public boolean isRoofFill(final int x, final int y, final int z)
    {
        return roof.contains(BlockPos.asLong(x, y, z)) && get(x, y, z).isCollisionShapeFullBlock(EmptyBlockGetter.INSTANCE, BlockPos.ZERO);
    }

    public LongSet roofBlocks()
    {
        return roof;
    }

    public int size()
    {
        return blocks.size();
    }

    /**
     * Every drawn block, air included, in drawing order.
     */
    public void forEach(final BlockVisitor visitor)
    {
        for (final Long2ObjectLinkedOpenHashMap.Entry<BlockState> e : blocks.long2ObjectEntrySet())
        {
            final long p = e.getLongKey();
            visitor.accept(BlockPos.getX(p), BlockPos.getY(p), BlockPos.getZ(p), e.getValue());
        }
    }

    /**
     * Packed positions in drawing order, for copying a few at a time.
     */
    public long[] positions()
    {
        return blocks.keySet().toLongArray();
    }

    public BlockState at(final long packed)
    {
        return blocks.get(packed);
    }

    /**
     * {minX, minY, minZ, maxX, maxY, maxZ} of the solid blocks, or null when there are none.
     */
    public int[] bounds()
    {
        final int[] b = {Integer.MAX_VALUE, Integer.MAX_VALUE, Integer.MAX_VALUE, Integer.MIN_VALUE, Integer.MIN_VALUE, Integer.MIN_VALUE};
        forEach((x, y, z, s) -> {
            if (!s.isAir())
            {
                b[0] = Math.min(b[0], x);
                b[1] = Math.min(b[1], y);
                b[2] = Math.min(b[2], z);
                b[3] = Math.max(b[3], x);
                b[4] = Math.max(b[4], y);
                b[5] = Math.max(b[5], z);
            }
        });
        return b[0] == Integer.MAX_VALUE ? null : b;
    }
}
