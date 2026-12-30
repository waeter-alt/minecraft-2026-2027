package fr.kodistan.interregne.region;

import com.minecolonies.api.colony.IColony;
import com.minecolonies.api.colony.buildings.IBuilding;
import com.minecolonies.api.colony.buildings.workerbuildings.IWareHouse;
import com.minecolonies.api.tileentities.AbstractTileEntityRack;
import com.minecolonies.core.tileentities.TileEntityWareHouse;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.item.ItemStack;
import net.neoforged.neoforge.items.IItemHandler;
import net.neoforged.neoforge.items.ItemHandlerHelper;
import org.jetbrains.annotations.Nullable;

/**
 * Counting, taking and storing crates in any inventory, and reaching a colony's warehouse racks.
 */
public final class CrateStores
{
    private CrateStores()
    {
    }

    /**
     * The colony's warehouse, when its chunk is loaded.
     */
    @Nullable
    public static IBuilding warehouse(final IColony colony)
    {
        if (!(colony.getWorld() instanceof ServerLevel level))
        {
            return null;
        }
        for (final IBuilding building : colony.getBuildingManager().getBuildings().values())
        {
            if (building instanceof IWareHouse && level.isLoaded(building.getPosition()) && building.getTileEntity() != null)
            {
                return building;
            }
        }
        return null;
    }

    /**
     * Whether the colony has built a warehouse, loaded or not.
     */
    public static boolean hasWarehouse(final IColony colony)
    {
        for (final IBuilding building : colony.getBuildingManager().getBuildings().values())
        {
            if (building instanceof IWareHouse)
            {
                return true;
            }
        }
        return false;
    }

    /**
     * Whether what the warehouse holds can be counted: false while one is built but not loaded, with its racks (every member
     * is far from the town). {@link #warehouseRacks} then sees nothing, or a part: that is not an empty warehouse.
     */
    public static boolean lisible(final IColony colony)
    {
        if (!(colony.getWorld() instanceof ServerLevel level))
        {
            return false;
        }
        for (final IBuilding building : colony.getBuildingManager().getBuildings().values())
        {
            if (building instanceof IWareHouse && !(level.isLoaded(building.getPosition()) && building.getContainers().stream().allMatch(level::isLoaded)))
            {
                return false;
            }
        }
        return true;
    }

    /**
     * Crates of this type the warehouse racks can still take, by the rule {@link TileEntityWareHouse#getRackForStack}
     * files by: only loaded racks with a free slot count (an empty slot for a full stack, a partial stack of the same type
     * for what it lacks); racks without a free slot are never chosen, whatever partial stacks they hold. 0 without a
     * loaded warehouse.
     */
    public static int rackRoom(final IColony colony, final Crate crate)
    {
        final IBuilding warehouse = warehouse(colony);
        if (warehouse == null || !(colony.getWorld() instanceof ServerLevel level))
        {
            return 0;
        }
        long room = 0;
        for (final BlockPos pos : warehouse.getContainers())
        {
            if (level.isLoaded(pos) && level.getBlockEntity(pos) instanceof AbstractTileEntityRack rack && rack.getFreeSlots() > 0)
            {
                room += room(rack.getItemHandlerCap(), crate);
            }
        }
        return (int) Math.min(Integer.MAX_VALUE, room);
    }

    /**
     * Room for this crate in one inventory: {@link Crates#STACK_SIZE} per empty slot, what a partial stack of the same
     * type lacks.
     */
    public static int room(@Nullable final IItemHandler handler, final Crate crate)
    {
        if (handler == null)
        {
            return 0;
        }
        int room = 0;
        for (int slot = 0; slot < handler.getSlots(); slot++)
        {
            final ItemStack stack = handler.getStackInSlot(slot);
            if (stack.isEmpty())
            {
                room += Crates.STACK_SIZE;
            }
            else if (Crate.of(stack) == crate)
            {
                room += Math.max(0, Crates.STACK_SIZE - stack.getCount());
            }
        }
        return room;
    }

    /**
     * The colony's warehouse as the destination of cashed crates.
     */
    public static CrateSink sink(final IColony colony)
    {
        return new CrateSink()
        {
            @Override
            public Reach reach()
            {
                if (warehouse(colony) != null)
                {
                    return Reach.READY;
                }
                return hasWarehouse(colony) ? Reach.UNLOADED : Reach.NONE;
            }

            @Override
            public int room(final Crate crate)
            {
                return rackRoom(colony, crate);
            }

            @Override
            public int store(final Crate crate, final int count)
            {
                return storeInWarehouse(colony, crate, count);
            }
        };
    }

    /**
     * Every rack of the colony's warehouse as one inventory; null without a loaded warehouse.
     */
    @Nullable
    public static IItemHandler warehouseRacks(final IColony colony)
    {
        final IBuilding warehouse = warehouse(colony);
        return warehouse == null ? null : warehouse.getItemHandlerCap();
    }

    /**
     * Store crates in the warehouse racks, the way the magic network files goods.
     *
     * @return how many were stored.
     */
    public static int storeInWarehouse(final IColony colony, final Crate crate, final int count)
    {
        final IBuilding warehouse = warehouse(colony);
        if (warehouse == null || !(warehouse.getTileEntity() instanceof TileEntityWareHouse storage))
        {
            return 0;
        }
        int left = count;
        while (left > 0)
        {
            final ItemStack stack = crate.stack(Math.min(left, Crates.STACK_SIZE));
            final AbstractTileEntityRack rack = storage.getRackForStack(stack);
            if (rack == null)
            {
                break;
            }
            final int offered = stack.getCount();
            final ItemStack rest = ItemHandlerHelper.insertItemStacked(rack.getItemHandlerCap(), stack, false);
            final int stored = offered - rest.getCount();
            left -= stored;
            if (stored == 0)
            {
                break;
            }
        }
        if (left < count)
        {
            warehouse.markDirty();
        }
        return count - left;
    }

    /**
     * Store any items in the warehouse racks, by the same rule as {@link #storeInWarehouse}: the rack
     * {@link TileEntityWareHouse#getRackForStack} chooses, one stack at a time.
     *
     * @return how many were stored (0 without a loaded warehouse).
     */
    public static int storeStack(final IColony colony, final ItemStack stack)
    {
        final IBuilding warehouse = warehouse(colony);
        if (stack.isEmpty() || warehouse == null || !(warehouse.getTileEntity() instanceof TileEntityWareHouse storage))
        {
            return 0;
        }
        final int count = stack.getCount();
        int left = count;
        while (left > 0)
        {
            final ItemStack part = stack.copyWithCount(Math.min(left, stack.getMaxStackSize()));
            final AbstractTileEntityRack rack = storage.getRackForStack(part);
            if (rack == null)
            {
                break;
            }
            final int offered = part.getCount();
            final ItemStack rest = ItemHandlerHelper.insertItemStacked(rack.getItemHandlerCap(), part, false);
            final int stored = offered - rest.getCount();
            left -= stored;
            if (stored == 0)
            {
                break;
            }
        }
        if (left < count)
        {
            warehouse.markDirty();
        }
        return count - left;
    }

    public static int count(@Nullable final IItemHandler handler, final Crate crate)
    {
        if (handler == null)
        {
            return 0;
        }
        int total = 0;
        for (int slot = 0; slot < handler.getSlots(); slot++)
        {
            final ItemStack stack = handler.getStackInSlot(slot);
            if (Crate.of(stack) == crate)
            {
                total += stack.getCount();
            }
        }
        return total;
    }

    /**
     * Every crate of any type in the inventory.
     */
    public static int countAll(final IItemHandler handler)
    {
        int total = 0;
        for (int slot = 0; slot < handler.getSlots(); slot++)
        {
            final ItemStack stack = handler.getStackInSlot(slot);
            if (Crate.of(stack) != null)
            {
                total += stack.getCount();
            }
        }
        return total;
    }

    /**
     * Take up to this many crates.
     *
     * @return how many were taken.
     */
    public static int extract(@Nullable final IItemHandler handler, final Crate crate, final int amount)
    {
        if (handler == null)
        {
            return 0;
        }
        int taken = 0;
        for (int slot = 0; slot < handler.getSlots() && taken < amount; slot++)
        {
            if (Crate.of(handler.getStackInSlot(slot)) == crate)
            {
                taken += handler.extractItem(slot, amount - taken, false).getCount();
            }
        }
        return taken;
    }
}
