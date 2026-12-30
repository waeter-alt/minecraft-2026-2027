package fr.kodistan.interregne.production;

import com.minecolonies.api.colony.IColony;
import com.minecolonies.api.colony.IColonyManager;
import com.minecolonies.api.colony.buildings.IBuilding;
import com.minecolonies.api.colony.requestsystem.token.IToken;
import com.minecolonies.api.crafting.IRecipeStorage;
import com.minecolonies.api.crafting.ItemStorage;
import com.minecolonies.api.util.InventoryUtils;
import com.minecolonies.api.util.ItemStackUtils;
import com.minecolonies.core.colony.buildings.modules.AbstractCraftingBuildingModule;
import fr.kodistan.interregne.Config;
import fr.kodistan.interregne.deplacement.RemappageMod;
import fr.kodistan.interregne.mixin.AbstractCraftingBuildingModuleAccessor;
import fr.kodistan.interregne.region.CrateStores;
import fr.kodistan.interregne.warehouse.MagicNetwork;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import com.minecolonies.api.items.ModItems;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.neoforged.neoforge.items.ItemHandlerHelper;
import net.minecraft.world.item.crafting.RecipeType;
import net.minecraft.world.level.block.Blocks;
import net.neoforged.neoforge.items.IItemHandler;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/**
 * Crafters work from the start with no orders: every production cycle, each one turns what the warehouse holds in
 * surplus into what it lacks, with the recipes it knows and the player left switched on. It stops once the warehouse
 * holds enough of an item and never digs into the last few of an ingredient. Furnace recipes burn the warehouse's fuel.
 * The sifter is handed its meshes. Real orders from citizens and the player still go through the crafter's own work as before.
 */
public final class Workshops
{
    private static final int SMELT_TICKS = 200;

    /**
     * Fuel already burnt and not used up, per crafter.
     */
    private static final Map<String, Integer> HEAT = new HashMap<>();

    /** One Minecraft day: a mesh gone with life left is given again after that, in case a worker wore it out. */
    private static final long MESH_FALLBACK_TICKS = 24_000L;

    /** Life left in each sifter's mesh, by sifter and tier, as last seen in the warehouse (not saved). */
    private static final Map<String, Integer> MESH_LIFE = new HashMap<>();

    /** When each missing mesh was first found missing, by sifter and tier (not saved). */
    private static final Map<String, Long> MESH_GONE_SINCE = new HashMap<>();

    private Workshops()
    {
    }

    /** A deleted colony's fuel already burnt is dropped. */
    public static void forget(final int colony)
    {
        final String prefix = colony + ":";
        HEAT.keySet().removeIf(key -> key.startsWith(prefix));
    }

    /**
     * A moved hut keeps the fuel it lit and what is known of its meshes: {@link #supplyMeshes} gives a new mesh to a sifter it
     * knows nothing about, so moving the hut after taking its mesh out would make meshes for free.
     */
    public static void transferer(final ServerLevel level, final int colony, final BlockPos before, final BlockPos after)
    {
        RemappageMod.transferer(HEAT, colony + ":" + before.asLong(), colony + ":" + after.asLong());
        for (int tier = 0; tier < meshes().length; tier++)
        {
            final String from = sifterKey(level, before) + "#" + tier;
            final String to = sifterKey(level, after) + "#" + tier;
            RemappageMod.transferer(MESH_LIFE, from, to);
            RemappageMod.transferer(MESH_GONE_SINCE, from, to);
        }
    }

    public static void craftSurplus(final IColony colony, final IBuilding building)
    {
        if (building.getModulesByType(AbstractCraftingBuildingModule.class).isEmpty() || !(colony.getWorld() instanceof ServerLevel level))
        {
            return;
        }
        final IBuilding warehouse = Huts.warehouse(colony);
        final IItemHandler racks = CrateStores.warehouseRacks(colony);
        if (warehouse == null || racks == null)
        {
            return;
        }
        if (Huts.SIFTER.equals(Huts.id(building)))
        {
            supplyMeshes(racks, building.getBuildingLevel(), sifterKey(level, building), budgetOf(building), level.getGameTime());
        }
        final List<ItemStack> brought = new ArrayList<>();
        final List<ItemStack> made = new ArrayList<>();
        final boolean crafted = craft(level, building, racks, brought, made);
        if (Huts.SIFTER.equals(Huts.id(building)))
        {
            noteMeshes(racks, building.getBuildingLevel(), sifterKey(level, building));
        }
        if (crafted)
        {
            MagicNetwork.show(level, colony, warehouse.getPosition(), building.getPosition(), warehouse.getPosition(), brought);
            MagicNetwork.show(level, colony, building.getPosition(), warehouse.getPosition(), warehouse.getPosition(), made);
        }
    }

    /**
     * The recipes the crafter holds and the player left switched on.
     */
    public static List<IRecipeStorage> activeRecipes(final IBuilding building)
    {
        final List<IRecipeStorage> recipes = new ArrayList<>();
        for (final AbstractCraftingBuildingModule module : building.getModulesByType(AbstractCraftingBuildingModule.class))
        {
            final List<IToken<?>> disabled = ((AbstractCraftingBuildingModuleAccessor) module).interregne$disabledRecipes();
            for (final IToken<?> token : new ArrayList<>(module.getRecipes()))
            {
                final IRecipeStorage storage = IColonyManager.getInstance().getRecipeManager().getRecipe(token);
                // Loot recipes (the sifter's) have no fixed result but are worth running all the same
                if (storage != null && !disabled.contains(token) && (!storage.getPrimaryOutput().isEmpty() || storage.getLootTable() != null))
                {
                    recipes.add(storage);
                }
            }
        }
        return recipes;
    }

    /**
     * One production cycle of a crafter on these racks (the warehouse's): what it took and made is noted in
     * {@code brought} and {@code made}. True when it made anything.
     */
    public static boolean craft(final ServerLevel level, final IBuilding building, final IItemHandler racks, final List<ItemStack> brought, final List<ItemStack> made)
    {
        final List<IRecipeStorage> recipes = activeRecipes(building);
        final String key = building.getColony().getID() + ":" + building.getPosition().asLong();
        int budget = budgetOf(building);
        boolean crafted = false;
        // Worked out once: a crafter may know hundreds of recipes
        final java.util.Set<IRecipeStorage> undoing = java.util.Collections.newSetFromMap(new java.util.IdentityHashMap<>());
        for (final IRecipeStorage recipe : recipes)
        {
            if (undoes(recipe, recipes))
            {
                undoing.add(recipe);
            }
        }
        for (final IRecipeStorage recipe : recipes)
        {
            if (budget <= 0)
            {
                break;
            }
            if (undoing.contains(recipe))
            {
                continue;
            }
            final boolean furnace = recipe.getIntermediate() == Blocks.FURNACE;
            while (budget > 0 && (recipe.getPrimaryOutput().isEmpty() || count(racks, recipe.getPrimaryOutput()) < Config.CRAFT_TARGET.get()) && spare(racks, recipe))
            {
                if (furnace && !heat(racks, key))
                {
                    break;
                }
                if (!recipe.fullfillRecipe(level, List.of(racks)))
                {
                    break;
                }
                if (furnace)
                {
                    HEAT.merge(key, -SMELT_TICKS, Integer::sum);
                }
                budget -= Math.max(1, recipe.getPrimaryOutput().getCount());
                crafted = true;
                for (final ItemStorage ingredient : recipe.getCleanedInput())
                {
                    MagicNetwork.note(brought, ingredient.getItemStack(), ingredient.getAmount());
                }
                MagicNetwork.note(made, recipe.getPrimaryOutput(), recipe.getPrimaryOutput().getCount());
            }
        }
        return crafted;
    }

    /**
     * Every ingredient is there with some left over afterwards.
     */
    private static boolean spare(final IItemHandler racks, final IRecipeStorage recipe)
    {
        for (final ItemStorage input : recipe.getCleanedInput())
        {
            // A tool (the sifter's mesh) comes back after use: having it is enough
            final boolean tool = recipe.getCraftingTools().stream().anyMatch(stack -> same(input, stack));
            if (count(racks, input) - input.getAmount() < (tool ? 0 : Config.CRAFT_RESERVE.get()))
            {
                return false;
            }
        }
        return true;
    }

    /**
     * Whether another recipe of the same crafter turns this one's result back into one of its ingredients (ingots and
     * blocks): crafting those from surplus would go back and forth for nothing.
     */
    private static boolean undoes(final IRecipeStorage recipe, final List<IRecipeStorage> recipes)
    {
        for (final IRecipeStorage other : recipes)
        {
            if (other == recipe)
            {
                continue;
            }
            final boolean takesOutput = other.getCleanedInput().stream().anyMatch(input -> same(input, recipe.getPrimaryOutput()));
            final boolean givesInput = recipe.getCleanedInput().stream().anyMatch(input -> same(input, other.getPrimaryOutput()));
            if (takesOutput && givesInput)
            {
                return true;
            }
        }
        return false;
    }

    /**
     * Enough fuel burning for one more smelt, lighting another piece from the warehouse if needed.
     */
    private static boolean heat(final IItemHandler racks, final String key)
    {
        while (HEAT.getOrDefault(key, 0) < SMELT_TICKS)
        {
            int found = -1;
            for (int slot = 0; slot < racks.getSlots(); slot++)
            {
                final ItemStack stack = racks.getStackInSlot(slot);
                if (!stack.isEmpty() && !stack.hasCraftingRemainingItem() && stack.getBurnTime(RecipeType.SMELTING) > 0)
                {
                    found = slot;
                    break;
                }
            }
            if (found < 0)
            {
                return false;
            }
            final ItemStack fuel = racks.extractItem(found, 1, false);
            if (fuel.isEmpty())
            {
                return false;
            }
            HEAT.merge(key, fuel.getBurnTime(RecipeType.SMELTING), Integer::sum);
        }
        return true;
    }

    private static Item[] meshes()
    {
        return new Item[] {ModItems.sifterMeshString, ModItems.sifterMeshFlint, ModItems.sifterMeshIron, ModItems.sifterMeshDiamond};
    }

    private static String sifterKey(final ServerLevel level, final IBuilding building)
    {
        return sifterKey(level, building.getPosition());
    }

    private static String sifterKey(final ServerLevel level, final BlockPos sifter)
    {
        return level.dimension().location() + "|" + sifter.asLong();
    }

    private static int budgetOf(final IBuilding building)
    {
        return building.getBuildingLevel() * Config.CRAFT_SURPLUS_PER_LEVEL.get();
    }

    /**
     * The sifter is handed its meshes: one of each kind its level allows waits in the warehouse, replaced when worn out.
     * A mesh that left the warehouse with plenty of life was taken out (by a player through the warehouse, or by a
     * worker): it is not given again for free at once, only after {@link #MESH_FALLBACK_TICKS} (a worker may have
     * worn it out in its hands), so taking meshes out is no source of diamond meshes.
     *
     * @param uses how many times a sifting cycle may use a mesh
     */
    public static void supplyMeshes(final IItemHandler racks, final int level, final String sifter, final int uses, final long now)
    {
        final Item[] meshes = meshes();
        for (int tier = 0; tier < Math.min(meshes.length, level); tier++)
        {
            final String key = sifter + "#" + tier;
            if (InventoryUtils.getItemCountInItemHandler(racks, meshes[tier]) > 0)
            {
                MESH_GONE_SINCE.remove(key);
                continue;
            }
            final Integer life = MESH_LIFE.get(key);
            final int worn = Math.max(uses, new ItemStack(meshes[tier]).getMaxDamage() / 4);
            final long since = MESH_GONE_SINCE.computeIfAbsent(key, k -> now);
            if (life == null || life <= worn || now - since >= MESH_FALLBACK_TICKS)
            {
                ItemHandlerHelper.insertItemStacked(racks, new ItemStack(meshes[tier]), false);
                MESH_LIFE.remove(key);
                MESH_GONE_SINCE.remove(key);
            }
        }
    }

    /**
     * After a sifting cycle: the life left in each mesh in the warehouse, so the next cycle tells a worn-out mesh from
     * one taken out.
     */
    public static void noteMeshes(final IItemHandler racks, final int level, final String sifter)
    {
        final Item[] meshes = meshes();
        for (int tier = 0; tier < Math.min(meshes.length, level); tier++)
        {
            int life = -1;
            for (int slot = 0; slot < racks.getSlots(); slot++)
            {
                final ItemStack stack = racks.getStackInSlot(slot);
                if (stack.is(meshes[tier]))
                {
                    life = Math.max(life, stack.isDamageableItem() ? stack.getMaxDamage() - stack.getDamageValue() : Integer.MAX_VALUE);
                }
            }
            if (life >= 0)
            {
                MESH_LIFE.put(sifter + "#" + tier, life);
            }
        }
    }

    private static int count(final IItemHandler racks, final ItemStack wanted)
    {
        return InventoryUtils.getItemCountInItemHandler(racks, stack -> ItemStackUtils.compareItemStacksIgnoreStackSize(stack, wanted, false, true));
    }

    private static int count(final IItemHandler racks, final ItemStorage wanted)
    {
        return InventoryUtils.getItemCountInItemHandler(racks, stack -> same(wanted, stack));
    }

    private static boolean same(final ItemStorage storage, final ItemStack stack)
    {
        return !stack.isEmpty() && ItemStackUtils.compareItemStacksIgnoreStackSize(stack, storage.getItemStack(), !storage.ignoreDamageValue(), !storage.ignoreNBT());
    }
}
