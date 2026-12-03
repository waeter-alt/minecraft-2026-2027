package fr.kodistan.interregne.dev.gametest;

import fr.kodistan.interregne.region.Crate;
import fr.kodistan.interregne.region.CrateSink;
import fr.kodistan.interregne.region.CrateStores;
import fr.kodistan.interregne.region.Crates;
import net.minecraft.world.item.ItemStack;
import net.neoforged.neoforge.items.ItemHandlerHelper;
import net.neoforged.neoforge.items.ItemStackHandler;

import java.util.ArrayList;
import java.util.List;

/**
 * A stand-in warehouse for the GameTests, which cannot build a MineColonies one: a few racks, each an
 * {@link ItemStackHandler}, filed by the rule of TileEntityWareHouse#getRackForStack. A rack is chosen only while it
 * has an empty slot (one already holding the crate first), so partial stacks in a rack with no empty slot never take
 * anything, exactly what {@link CrateStores#rackRoom} counts.
 */
final class RackSink implements CrateSink
{
    final List<ItemStackHandler> racks = new ArrayList<>();
    private final Reach reach;

    RackSink(final Reach reach, final int... rackSlots)
    {
        this.reach = reach;
        for (final int slots : rackSlots)
        {
            racks.add(new ItemStackHandler(slots));
        }
    }

    /**
     * Racks of these sizes, the warehouse loaded.
     */
    static RackSink ready(final int... rackSlots)
    {
        return new RackSink(Reach.READY, rackSlots);
    }

    /**
     * Put this stack in this slot of this rack, to fill the warehouse before a test.
     */
    RackSink put(final int rack, final int slot, final ItemStack stack)
    {
        racks.get(rack).setStackInSlot(slot, stack);
        return this;
    }

    @Override
    public Reach reach()
    {
        return reach;
    }

    @Override
    public int room(final Crate crate)
    {
        if (reach != Reach.READY)
        {
            return 0;
        }
        int room = 0;
        for (final ItemStackHandler rack : racks)
        {
            if (hasEmptySlot(rack))
            {
                room += CrateStores.room(rack, crate);
            }
        }
        return room;
    }

    @Override
    public int store(final Crate crate, final int count)
    {
        if (reach != Reach.READY)
        {
            return 0;
        }
        int left = Math.max(0, count);
        while (left > 0)
        {
            final ItemStack stack = crate.stack(Math.min(left, Crates.STACK_SIZE));
            final ItemStackHandler rack = rackFor(crate);
            if (rack == null)
            {
                break;
            }
            final int offered = stack.getCount();
            final int stored = offered - ItemHandlerHelper.insertItemStacked(rack, stack, false).getCount();
            left -= stored;
            if (stored == 0)
            {
                break;
            }
        }
        return Math.max(0, count) - left;
    }

    /**
     * Crates of this type in all the racks.
     */
    int count(final Crate crate)
    {
        int total = 0;
        for (final ItemStackHandler rack : racks)
        {
            total += CrateStores.count(rack, crate);
        }
        return total;
    }

    /**
     * A rack with an empty slot, one that already holds the crate first; null when every rack is without an empty slot.
     */
    private ItemStackHandler rackFor(final Crate crate)
    {
        ItemStackHandler fallback = null;
        for (final ItemStackHandler rack : racks)
        {
            if (!hasEmptySlot(rack))
            {
                continue;
            }
            if (CrateStores.count(rack, crate) > 0)
            {
                return rack;
            }
            if (fallback == null)
            {
                fallback = rack;
            }
        }
        return fallback;
    }

    private static boolean hasEmptySlot(final ItemStackHandler rack)
    {
        for (int slot = 0; slot < rack.getSlots(); slot++)
        {
            if (rack.getStackInSlot(slot).isEmpty())
            {
                return true;
            }
        }
        return false;
    }
}
