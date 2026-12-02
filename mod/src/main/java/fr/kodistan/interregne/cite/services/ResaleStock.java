package fr.kodistan.interregne.cite.services;

import net.minecraft.core.HolderLookup;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.Tag;
import net.minecraft.server.MinecraftServer;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.saveddata.SavedData;
import org.jetbrains.annotations.Nullable;

import java.util.ArrayList;
import java.util.List;

/**
 * The auction house's shelves, shared by every player and kept with the world: whatever the Empire bought is here,
 * in lots of identical items (same item, same components), until someone buys it back. The shelves hold
 * {@link #MAX_LOTS} lots; past that the oldest lot is cleared out (the Empire liquidates).
 */
public final class ResaleStock extends SavedData
{
    public static final int MAX_LOTS = 80;
    private static final String NAME = "interregne_cite_revente";

    /**
     * {@code item} always has a count of 1 (the number of units is {@code count}); {@code id} never repeats.
     */
    public static final class Lot
    {
        private final int id;
        private final ItemStack item;
        private int count;

        private Lot(final int id, final ItemStack item, final int count)
        {
            this.id = id;
            this.item = item;
            this.count = count;
        }

        public int id()
        {
            return id;
        }

        public ItemStack item()
        {
            return item.copy();
        }

        public int count()
        {
            return count;
        }
    }

    private final List<Lot> lots = new ArrayList<>();
    private int nextId = 1;

    public static ResaleStock get(final MinecraftServer server)
    {
        return server.overworld().getDataStorage().computeIfAbsent(new Factory<>(ResaleStock::new, ResaleStock::load, null), NAME);
    }

    public List<Lot> lots()
    {
        return List.copyOf(lots);
    }

    @Nullable
    public Lot find(final int id)
    {
        for (final Lot lot : lots)
        {
            if (lot.id == id)
            {
                return lot;
            }
        }
        return null;
    }

    /**
     * Shelves what the Empire just bought.
     */
    public void add(final ItemStack sold)
    {
        final int count = sold.getCount();
        for (final Lot lot : lots)
        {
            if (ItemStack.isSameItemSameComponents(lot.item, sold))
            {
                lot.count += count;
                setDirty();
                return;
            }
        }
        final ItemStack one = sold.copyWithCount(1);
        lots.add(new Lot(nextId++, one, count));
        while (lots.size() > MAX_LOTS)
        {
            lots.removeFirst();
        }
        setDirty();
    }

    /**
     * One unit of a lot, or EMPTY when the lot is gone.
     */
    public ItemStack takeOne(final int id)
    {
        final Lot lot = find(id);
        if (lot == null)
        {
            return ItemStack.EMPTY;
        }
        lot.count--;
        if (lot.count <= 0)
        {
            lots.remove(lot);
        }
        setDirty();
        return lot.item.copy();
    }

    public static ResaleStock load(final CompoundTag tag, final HolderLookup.Provider registries)
    {
        final ResaleStock stock = new ResaleStock();
        stock.nextId = Math.max(1, tag.getInt("next"));
        final ListTag list = tag.getList("lots", Tag.TAG_COMPOUND);
        for (int i = 0; i < list.size(); i++)
        {
            final CompoundTag entry = list.getCompound(i);
            final ItemStack item = ItemStack.parse(registries, entry.getCompound("item")).orElse(ItemStack.EMPTY);
            if (!item.isEmpty() && entry.getInt("count") > 0)
            {
                stock.lots.add(new Lot(entry.getInt("id"), item.copyWithCount(1), entry.getInt("count")));
            }
        }
        return stock;
    }

    @Override
    public CompoundTag save(final CompoundTag tag, final HolderLookup.Provider registries)
    {
        final ListTag list = new ListTag();
        for (final Lot lot : lots)
        {
            final CompoundTag entry = new CompoundTag();
            entry.putInt("id", lot.id);
            entry.putInt("count", lot.count);
            entry.put("item", lot.item.save(registries));
            list.add(entry);
        }
        tag.putInt("next", nextId);
        tag.put("lots", list);
        return tag;
    }
}
