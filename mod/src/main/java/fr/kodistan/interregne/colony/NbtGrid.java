package fr.kodistan.interregne.colony;

import net.minecraft.core.BlockPos;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.Tag;
import org.jetbrains.annotations.Nullable;

/**
 * A {@code .blueprint} file's NBT seen as a {@link DoorSide.BlockGrid}. Reads the palette by name, not through
 * Structurize's Blueprint: Create is not loaded in the unit tests (see BlueprintGroundTest), and a name is all the
 * door rules need.
 */
public final class NbtGrid implements DoorSide.BlockGrid
{
    private static final String HUT_TILE = "minecolonies:colonybuilding";

    private final int sx;
    private final int sy;
    private final int sz;
    private final int[] cells;
    private final String[] names;
    private final CompoundTag[] properties;
    private final BlockPos hut;

    private NbtGrid(final CompoundTag root, final BlockPos hut)
    {
        this.sx = root.getShort("size_x");
        this.sy = root.getShort("size_y");
        this.sz = root.getShort("size_z");
        final int[] packed = root.getIntArray("blocks");
        this.cells = new int[sx * sy * sz];
        // two palette indexes per int, high half first, index = (y * sizeZ + z) * sizeX + x
        for (int i = 0; i < cells.length; i++)
        {
            cells[i] = (i % 2 == 0 ? packed[i / 2] >>> 16 : packed[i / 2]) & 0xFFFF;
        }
        final ListTag palette = root.getList("palette", Tag.TAG_COMPOUND);
        this.names = new String[palette.size()];
        this.properties = new CompoundTag[palette.size()];
        for (int i = 0; i < palette.size(); i++)
        {
            names[i] = palette.getCompound(i).getString("Name");
            properties[i] = palette.getCompound(i).getCompound("Properties");
        }
        this.hut = hut;
    }

    /**
     * The grid of a hut blueprint: its anchor ({@code primary_offset}) carries the colony building tile entity. Null for
     * a decoration or anything else.
     */
    @Nullable
    public static NbtGrid of(final CompoundTag root)
    {
        if (!root.contains("palette") || !root.contains("blocks"))
        {
            return null;
        }
        final CompoundTag offset = root.getCompound("optional_data").getCompound("structurize").getCompound("primary_offset");
        if (offset.isEmpty())
        {
            return null;
        }
        final BlockPos anchor = new BlockPos(offset.getInt("x"), offset.getInt("y"), offset.getInt("z"));
        for (final Tag tag : root.getList("tile_entities", Tag.TAG_COMPOUND))
        {
            final CompoundTag tile = (CompoundTag) tag;
            if (HUT_TILE.equals(tile.getString("id")) && tile.getInt("x") == anchor.getX() && tile.getInt("y") == anchor.getY()
                  && tile.getInt("z") == anchor.getZ())
            {
                final NbtGrid grid = new NbtGrid(root, anchor);
                return grid.inside(anchor.getX(), anchor.getY(), anchor.getZ()) ? grid : null;
            }
        }
        return null;
    }

    private boolean inside(final int x, final int y, final int z)
    {
        return x >= 0 && x < sx && y >= 0 && y < sy && z >= 0 && z < sz;
    }

    /** Registry name of the hut block, e.g. {@code minecolonies:blockhutbarracks}. */
    public String hutBlock()
    {
        return name(hut.getX(), hut.getY(), hut.getZ());
    }

    @Override
    public int sizeX()
    {
        return sx;
    }

    @Override
    public int sizeY()
    {
        return sy;
    }

    @Override
    public int sizeZ()
    {
        return sz;
    }

    @Override
    public String name(final int x, final int y, final int z)
    {
        return names[cells[(y * sz + z) * sx + x]];
    }

    @Nullable
    @Override
    public String property(final int x, final int y, final int z, final String key)
    {
        final CompoundTag tag = properties[cells[(y * sz + z) * sx + x]];
        return tag.contains(key) ? tag.getString(key) : null;
    }

    @Override
    public BlockPos hut()
    {
        return hut;
    }
}
