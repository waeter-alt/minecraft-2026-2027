package fr.kodistan.interregne.production;

import net.minecraft.core.BlockPos;
import net.minecraft.core.HolderLookup;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.Tag;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.saveddata.SavedData;
import org.jetbrains.annotations.Nullable;

import java.util.HashMap;
import java.util.HashSet;
import java.util.Map;
import java.util.Set;
import java.util.function.UnaryOperator;

/**
 * Where the farm fields lie in one dimension: each field cell (its farmland) and the farmer hut it belongs to. Kept flat
 * and saved with the world rather than looked up through colonies, so a cell outside its colony's border or a hut in an
 * unloaded chunk stays protected, and so is a farm placed without a colony (GameTests).
 */
public final class FarmFieldsData extends SavedData
{
    private static final String NAME = "interregne_farm_fields";

    private final Map<BlockPos, BlockPos>      hutOfCell = new HashMap<>();
    private final Map<BlockPos, Set<BlockPos>> cellsOfHut = new HashMap<>();

    public static FarmFieldsData get(final ServerLevel level)
    {
        return level.getDataStorage().computeIfAbsent(new Factory<>(FarmFieldsData::new, FarmFieldsData::load, null), NAME);
    }

    @Nullable
    BlockPos hutOf(final BlockPos cell)
    {
        return hutOfCell.get(cell);
    }

    /**
     * Every field cell of this dimension, whatever its hut.
     */
    Set<BlockPos> allCells()
    {
        return hutOfCell.keySet();
    }

    /**
     * Make these the only cells of this hut's field.
     */
    void replace(final BlockPos hut, final Set<BlockPos> cells)
    {
        removeCells(hut);
        if (!cells.isEmpty())
        {
            final Set<BlockPos> own = new HashSet<>();
            for (final BlockPos cell : cells)
            {
                final BlockPos immutable = cell.immutable();
                own.add(immutable);
                // A cell claimed by another hut (overlapping plans) moves to this one
                final BlockPos previous = hutOfCell.put(immutable, hut.immutable());
                if (previous != null && !previous.equals(hut))
                {
                    final Set<BlockPos> theirs = cellsOfHut.get(previous);
                    if (theirs != null)
                    {
                        theirs.remove(immutable);
                    }
                }
            }
            cellsOfHut.put(hut.immutable(), own);
        }
        setDirty();
    }

    /** A moved farm keeps its field: the crops are already at their new place, nothing is planted. */
    public void transferer(final BlockPos before, final BlockPos after, final UnaryOperator<BlockPos> move)
    {
        final Set<BlockPos> cells = cellsOfHut.get(before);
        if (cells == null)
        {
            return;
        }
        final Set<BlockPos> moved = new HashSet<>();
        cells.forEach(cell -> moved.add(move.apply(cell)));
        removeCells(before);
        replace(after, moved);
    }

    /**
     * Forget this hut's field: it is no longer a farm.
     */
    public void remove(final BlockPos hut)
    {
        if (removeCells(hut))
        {
            setDirty();
        }
    }

    private boolean removeCells(final BlockPos hut)
    {
        final Set<BlockPos> cells = cellsOfHut.remove(hut);
        if (cells == null)
        {
            return false;
        }
        for (final BlockPos cell : cells)
        {
            hutOfCell.remove(cell, hut);
        }
        return true;
    }

    @Override
    public CompoundTag save(final CompoundTag tag, final HolderLookup.Provider provider)
    {
        final ListTag huts = new ListTag();
        cellsOfHut.forEach((hut, cells) -> {
            final CompoundTag entry = new CompoundTag();
            entry.putLong("hut", hut.asLong());
            entry.putLongArray("cells", cells.stream().mapToLong(BlockPos::asLong).toArray());
            huts.add(entry);
        });
        tag.put("huts", huts);
        return tag;
    }

    private static FarmFieldsData load(final CompoundTag tag, final HolderLookup.Provider provider)
    {
        final FarmFieldsData data = new FarmFieldsData();
        final ListTag huts = tag.getList("huts", Tag.TAG_COMPOUND);
        for (int i = 0; i < huts.size(); i++)
        {
            final CompoundTag entry = huts.getCompound(i);
            final BlockPos hut = BlockPos.of(entry.getLong("hut"));
            final Set<BlockPos> cells = new HashSet<>();
            for (final long cell : entry.getLongArray("cells"))
            {
                cells.add(BlockPos.of(cell));
            }
            data.cellsOfHut.put(hut, cells);
            cells.forEach(cell -> data.hutOfCell.put(cell, hut));
        }
        return data;
    }
}
