package fr.kodistan.interregne.cite.services;

import fr.kodistan.interregne.InterregneMod;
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
 * <p>
 * A world's shelves start with the lots of {@link ServiceData#initialStock()}, once: only while they are empty, never
 * evicting anything, and the {@code seeded} mark is saved only when at least one lot went up. A world that already has
 * lots (one from before the initial stock existed) is marked without receiving anything.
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
    private boolean seeded;

    public static ResaleStock get(final MinecraftServer server)
    {
        final ResaleStock stock = server.overworld().getDataStorage().computeIfAbsent(new Factory<>(ResaleStock::new, ResaleStock::load, null), NAME);
        if (!stock.seeded)
        {
            stock.seed(ServiceData.initialStock());
        }
        return stock;
    }

    public boolean seeded()
    {
        return seeded;
    }

    /**
     * Puts the initial lots up if these shelves were never seeded; returns whether they are seeded afterwards. An empty
     * list (file missing, empty or unreadable) leaves them unseeded with a warning, so a fixed file fills them at the
     * next start.
     */
    public boolean seed(final List<ServiceData.StockLine> lines)
    {
        if (seeded)
        {
            return true;
        }
        if (!lots.isEmpty())
        {
            seeded = true;
            setDirty();
            return true;
        }
        for (final ServiceData.StockLine line : lines)
        {
            if (lots.size() >= MAX_LOTS)
            {
                break;
            }
            final ItemStack one = new ItemStack(line.item());
            if (one.isEmpty() || line.count() <= 0)
            {
                continue;
            }
            final Lot same = lots.stream().filter(lot -> ItemStack.isSameItemSameComponents(lot.item, one)).findFirst().orElse(null);
            if (same != null)
            {
                same.count += line.count();
            }
            else
            {
                lots.add(new Lot(nextId++, one, line.count()));
            }
        }
        if (lots.isEmpty())
        {
            InterregneMod.LOGGER.warn("Cité : Hôtel des Ventes : aucun lot de départ lisible dans cite_services/stock_initial.json, étagères laissées vides");
            return false;
        }
        seeded = true;
        setDirty();
        return true;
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
        stock.seeded = tag.getBoolean("seeded");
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
        tag.putBoolean("seeded", seeded);
        tag.put("lots", list);
        return tag;
    }
}
