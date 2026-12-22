package fr.kodistan.interregne.mines;

import com.minecolonies.api.colony.buildings.IBuilding;
import fr.kodistan.interregne.production.Huts;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.neoforged.neoforge.items.IItemHandler;
import org.jetbrains.annotations.Nullable;

import java.util.ArrayList;
import java.util.List;
import java.util.Set;

/**
 * What a mine or a quarry digs out besides what it is for. Left unchecked in the hut window, it is destroyed on the spot
 * instead of filling the worker's pockets and the warehouse: the mine's stone (« Conserver la cobble », off by default),
 * the Nether's rock (off by default), each stone of a quarry on its own (all kept by default).
 */
public final class MineWaste
{
    public static final String MINER = "miner";
    public static final String NETHER = "netherworker";
    public static final String SIMPLE_QUARRY = "simplequarry";
    public static final String MEDIUM_QUARRY = "mediumquarry";

    /** The stone a mine or a quarry digs through, in the order the quarry's window lists it. */
    public static final List<Item> STONE = List.of(
      Items.COBBLESTONE, Items.COBBLED_DEEPSLATE, Items.STONE, Items.DEEPSLATE, Items.ANDESITE, Items.DIORITE, Items.GRANITE, Items.TUFF, Items.CALCITE,
      Items.GRAVEL, Items.DIRT, Items.SAND);

    /** The Nether's rock an expedition brings back. */
    public static final Set<Item> NETHER_ROCK = Set.of(Items.NETHERRACK, Items.BASALT, Items.SMOOTH_BASALT, Items.BLACKSTONE);

    private MineWaste()
    {
    }

    public static boolean isMine(final String id)
    {
        return MINER.equals(id);
    }

    public static boolean isQuarry(final String id)
    {
        return SIMPLE_QUARRY.equals(id) || MEDIUM_QUARRY.equals(id);
    }

    public static String key(final Item item)
    {
        return BuiltInRegistries.ITEM.getKey(item).toString();
    }

    /**
     * Whether the hut throws this away rather than keeping it.
     */
    public static boolean discards(final String hut, final MinesData.HutSettings settings, final Item item)
    {
        if (isMine(hut))
        {
            return !settings.keepWaste && STONE.contains(item);
        }
        if (isQuarry(hut))
        {
            return settings.discarded.contains(key(item));
        }
        if (NETHER.equals(hut))
        {
            return !settings.keepWaste && NETHER_ROCK.contains(item);
        }
        return false;
    }

    /**
     * The drops without what the hut throws away.
     */
    public static List<ItemStack> filter(@Nullable final IBuilding building, final List<ItemStack> drops)
    {
        if (building == null || drops.isEmpty())
        {
            return drops;
        }
        final String hut = Huts.id(building);
        if (!isMine(hut) && !isQuarry(hut) && !NETHER.equals(hut))
        {
            return drops;
        }
        final MinesData.HutSettings settings = MinesData.peek(building);
        if (settings == null && !isMine(hut))
        {
            // Quarries keep everything and the Nether is filtered by its expeditions until set otherwise
            return drops;
        }
        final MinesData.HutSettings used = settings == null ? MinesData.HutSettings.DEFAULT : settings;
        final List<ItemStack> kept = new ArrayList<>(drops.size());
        for (final ItemStack stack : drops)
        {
            if (!stack.isEmpty() && !discards(hut, used, stack.getItem()))
            {
                kept.add(stack);
            }
        }
        return kept;
    }

    /**
     * Destroy what the hut throws away from an inventory (the worker's pockets: blocks a gallery replaced went there
     * without passing through the drops). Returns how many items went.
     */
    public static int sweep(final String hut, final MinesData.HutSettings settings, @Nullable final IItemHandler inventory)
    {
        if (inventory == null)
        {
            return 0;
        }
        int removed = 0;
        for (int slot = 0; slot < inventory.getSlots(); slot++)
        {
            final ItemStack stack = inventory.getStackInSlot(slot);
            if (!stack.isEmpty() && discards(hut, settings, stack.getItem()))
            {
                removed += inventory.extractItem(slot, stack.getCount(), false).getCount();
            }
        }
        return removed;
    }
}
