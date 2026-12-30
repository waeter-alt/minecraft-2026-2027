package fr.kodistan.interregne.production;

import com.minecolonies.api.colony.IColonyManager;
import com.minecolonies.api.colony.buildings.IBuilding;
import com.minecolonies.api.colony.requestsystem.token.IToken;
import com.minecolonies.api.crafting.GenericRecipe;
import com.minecolonies.api.crafting.IGenericRecipe;
import com.minecolonies.api.crafting.IRecipeManager;
import com.minecolonies.api.crafting.IRecipeStorage;
import com.minecolonies.api.crafting.ItemStorage;
import com.minecolonies.api.crafting.RecipeStorage;
import com.minecolonies.api.crafting.registry.CraftingType;
import com.minecolonies.core.colony.buildings.modules.AbstractCraftingBuildingModule;
import com.minecolonies.core.colony.crafting.CustomRecipe;
import com.minecolonies.core.colony.crafting.CustomRecipeManager;
import com.minecolonies.core.colony.crafting.GenericRecipeUtils;
import com.minecolonies.core.colony.crafting.RecipeAnalyzer;
import fr.kodistan.interregne.InterregneMod;
import fr.kodistan.interregne.deplacement.RemappageMod;
import fr.kodistan.interregne.mixin.AbstractCraftingBuildingModuleAccessor;
import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.Blocks;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.event.OnDatapackSyncEvent;
import net.neoforged.neoforge.event.server.ServerStoppedEvent;
import org.jetbrains.annotations.Nullable;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.TreeSet;

/**
 * Crafters know every recipe of their trade from the start, unlocked by the hut's level: nobody teaches them a recipe
 * in MineColonies' crafting grid any more. A crafter's trade is what MineColonies itself lists for it (in JEI): the
 * game's recipes its module accepts, plus the datapack recipes made for it ({@code crafterrecipes}). The game's recipes
 * need the level of their rarest material ({@link RecipeLevels}); the datapack ones keep their own level and research,
 * which MineColonies applies itself. A recipe whose ingredient may be any of several (any planks) comes in one variant per
 * choice, shown and switched as one.
 * <p>
 * The recipes stay MineColonies' own (the module's list), so the worker's orders and the surplus crafting
 * ({@link Workshops}) both use them, and switching one off is MineColonies' own « disabled ». A game recipe that is
 * crafted on a grid starts switched off, so a sawmill does not fill the warehouse with every wooden thing there is; a
 * furnace recipe or a datapack recipe starts on.
 */
@EventBusSubscriber(modid = InterregneMod.MODID)
public final class ArtisanRecipes
{
    /** The crafters concerned, by MineColonies' building id. */
    public static final Set<String> HUTS = Set.of("baker", "sawmill", "stonemason", "kitchen", "crusher", "stonesmeltery", "glassblower", "blacksmith",
      "smeltery", "fletcher", "sifter", "concretemixer", "mechanic", "dyer", "alchemist");

    /** MineColonies' id of the kitchen, whose dishes join the restaurant's menu ({@link MenuCuisine}). */
    static final String KITCHEN = "kitchen";

    /** At most this many variants of one recipe (one per kind of wood). */
    private static final int MAX_VARIANTS = 12;

    /**
     * One tile of the grid: a recipe of the trade, in one or more variants.
     *
     * @param key      stable name of the recipe (its recipe id)
     * @param level    hut level it needs
     * @param custom   a datapack recipe, added by MineColonies itself (its research may hold it back)
     * @param variants the recipes the crafter holds for it, first one shown
     */
    public record Entry(String key, int level, boolean custom, List<IRecipeStorage> variants)
    {
        public IRecipeStorage shown()
        {
            return variants.get(0);
        }
    }

    /** The trade of each crafting module, by its custom recipe key ("sawmill_crafting"), worked out once per datapack load. */
    private static final Map<String, List<Entry>> CATALOGUES = new HashMap<>();
    @Nullable
    private static Map<CraftingType, List<IGenericRecipe>> vanilla;
    /** Bumped at each datapack load: huts synced before it are synced again. */
    private static int generation;
    /** For each hut ("colony:pos"), the level and generation it was last synced at. */
    private static final Map<String, Long> SYNCED = new HashMap<>();

    private ArtisanRecipes()
    {
    }

    @SubscribeEvent
    public static void onDatapackSync(final OnDatapackSyncEvent event)
    {
        if (event.getPlayer() == null)
        {
            forgetCatalogues();
        }
    }

    @SubscribeEvent
    public static void onServerStopped(final ServerStoppedEvent event)
    {
        forgetCatalogues();
        SYNCED.clear();
    }

    private static void forgetCatalogues()
    {
        CATALOGUES.clear();
        vanilla = null;
        generation++;
    }

    public static boolean concerns(final IBuilding building)
    {
        return HUTS.contains(Huts.id(building));
    }

    /**
     * The modules of a crafter whose recipes it knows from the start (not the architect's cutter, whose recipes are
     * endless).
     */
    public static List<AbstractCraftingBuildingModule> modules(final IBuilding building)
    {
        final List<AbstractCraftingBuildingModule> modules = new ArrayList<>();
        for (final AbstractCraftingBuildingModule module : building.getModulesByType(AbstractCraftingBuildingModule.class))
        {
            if (!(module instanceof AbstractCraftingBuildingModule.Domum))
            {
                modules.add(module);
            }
        }
        return modules;
    }

    /**
     * The whole trade of a module, unlocked or not, sorted by level then name.
     */
    public static List<Entry> catalogue(final ServerLevel level, final AbstractCraftingBuildingModule module)
    {
        final String key = module.getCustomRecipeKey();
        final List<Entry> known = CATALOGUES.get(key);
        if (known != null)
        {
            return known;
        }
        final List<Entry> entries = build(level, module);
        CATALOGUES.put(key, entries);
        return entries;
    }

    private static List<Entry> build(final ServerLevel level, final AbstractCraftingBuildingModule module)
    {
        if (vanilla == null)
        {
            vanilla = RecipeAnalyzer.buildVanillaRecipesMap(level.getServer().getRecipeManager(), level);
        }
        final List<Entry> entries = new ArrayList<>();
        final Set<String> customSignatures = new HashSet<>();
        for (final CustomRecipe custom : CustomRecipeManager.getInstance().getRecipes(module.getCustomRecipeKey()))
        {
            final IRecipeStorage storage = custom.getRecipeStorage();
            if (storage.getPrimaryOutput().isEmpty() && storage.getLootTable() == null)
            {
                continue;
            }
            entries.add(new Entry(custom.getRecipeId().toString(), Math.max(1, Math.min(RecipeLevels.MAX, custom.getMinBuildingLevel())), true, List.of(storage)));
            customSignatures.add(signature(storage));
        }
        final Set<String> seen = new HashSet<>();
        for (final Map.Entry<CraftingType, List<IGenericRecipe>> type : vanilla.entrySet())
        {
            if (!module.canLearn(type.getKey()))
            {
                continue;
            }
            for (final IGenericRecipe recipe : type.getValue())
            {
                try
                {
                    final IGenericRecipe safe = GenericRecipeUtils.filterInputs(recipe, module.getIngredientValidator());
                    if (recipe.getRecipeId() == null || !module.isRecipeCompatible(safe) || !seen.add(recipe.getRecipeId().toString()))
                    {
                        continue;
                    }
                    final List<IRecipeStorage> variants = new ArrayList<>();
                    for (final IRecipeStorage storage : variants(safe))
                    {
                        // What MineColonies would drop again when it sends the hut to the players (see serializeToView)
                        if (module.isRecipeCompatible(GenericRecipe.builder(storage).build()) && !customSignatures.contains(signature(storage)))
                        {
                            variants.add(storage);
                        }
                    }
                    if (!variants.isEmpty())
                    {
                        entries.add(new Entry(recipe.getRecipeId().toString(), levelOf(variants), false, variants));
                    }
                }
                catch (final RuntimeException e)
                {
                    InterregneMod.LOGGER.debug("Recipe {} left out of {}", recipe.getRecipeId(), module.getCustomRecipeKey(), e);
                }
            }
        }
        entries.sort(Comparator.comparingInt(Entry::level).thenComparing(entry -> entry.shown().getPrimaryOutput().getHoverName().getString()));
        return List.copyOf(entries);
    }

    /**
     * The concrete recipes for a recipe of the game: where every multi-choice ingredient offers the same choices (any
     * planks), one per choice; otherwise the first choice of each.
     */
    private static List<IRecipeStorage> variants(final IGenericRecipe recipe)
    {
        final ItemStack output = recipe.getPrimaryOutput();
        // The empty cells of a shaped recipe come as one empty ingredient
        final List<List<ItemStack>> inputs = recipe.getInputs().stream().filter(slot -> !slot.isEmpty()).toList();
        if (output.isEmpty() || inputs.isEmpty() || isHut(output))
        {
            return List.of();
        }
        List<ItemStack> choices = null;
        boolean shared = true;
        for (final List<ItemStack> slot : inputs)
        {
            if (slot.size() > 1)
            {
                if (choices == null)
                {
                    choices = slot;
                }
                else if (!sameItems(choices, slot))
                {
                    shared = false;
                }
            }
        }
        final int count = choices != null && shared ? Math.min(MAX_VARIANTS, choices.size()) : 1;
        final List<IRecipeStorage> storages = new ArrayList<>();
        for (int pick = 0; pick < count; pick++)
        {
            final List<ItemStorage> chosen = new ArrayList<>();
            for (final List<ItemStack> slot : inputs)
            {
                final ItemStack stack = slot.get(slot.size() > 1 ? Math.min(pick, slot.size() - 1) : 0);
                chosen.add(new ItemStorage(stack.copy(), stack.getCount()));
            }
            storages.add(RecipeStorage.builder()
              .withInputs(chosen)
              .withPrimaryOutput(output.copy())
              .withSecondaryOutputs(recipe.getAdditionalOutputs())
              .withGridSize(recipe.getGridSize())
              .withIntermediate(recipe.getIntermediate())
              .build());
        }
        return storages;
    }

    /**
     * A MineColonies hut block: huts come from the catalogue, no crafter makes them.
     */
    private static boolean isHut(final ItemStack stack)
    {
        final var id = BuiltInRegistries.ITEM.getKey(stack.getItem());
        return id.getNamespace().equals("minecolonies") && id.getPath().startsWith("blockhut");
    }

    private static boolean sameItems(final List<ItemStack> a, final List<ItemStack> b)
    {
        if (a.size() != b.size())
        {
            return false;
        }
        for (int i = 0; i < a.size(); i++)
        {
            if (a.get(i).getItem() != b.get(i).getItem())
            {
                return false;
            }
        }
        return true;
    }

    /**
     * The level of the cheapest variant: a stone pickaxe needs level 1 even though one of its variants takes blackstone.
     */
    private static int levelOf(final List<IRecipeStorage> variants)
    {
        int level = RecipeLevels.MAX;
        for (final IRecipeStorage storage : variants)
        {
            final List<String> paths = new ArrayList<>();
            paths.add(BuiltInRegistries.ITEM.getKey(storage.getPrimaryOutput().getItem()).getPath());
            for (final ItemStorage input : storage.getCleanedInput())
            {
                paths.add(BuiltInRegistries.ITEM.getKey(input.getItem()).getPath());
            }
            level = Math.min(level, RecipeLevels.levelOf(paths));
        }
        return level;
    }

    /**
     * What a recipe makes from what, whatever the amounts: a recipe MineColonies improved (one ingredient fewer) still
     * counts as the same.
     */
    static String signature(final IRecipeStorage storage)
    {
        final TreeSet<String> inputs = new TreeSet<>();
        for (final ItemStorage input : storage.getCleanedInput())
        {
            inputs.add(BuiltInRegistries.ITEM.getKey(input.getItem()).toString());
        }
        final ItemStack output = storage.getPrimaryOutput();
        return (output.isEmpty() ? String.valueOf(storage.getLootTable()) : BuiltInRegistries.ITEM.getKey(output.getItem()).toString()) + "<" + inputs;
    }

    /**
     * Gives the crafter every recipe its level unlocks that it does not hold yet, once per level and datapack load.
     */
    public static void sync(final ServerLevel level, final IBuilding building)
    {
        if (!concerns(building) || building.getBuildingLevel() <= 0)
        {
            return;
        }
        final String hut = building.getColony().getID() + ":" + building.getPosition().asLong();
        final long stamp = (long) generation << 8 | building.getBuildingLevel();
        final Long last = SYNCED.get(hut);
        if (last != null && last == stamp)
        {
            return;
        }
        SYNCED.put(hut, stamp);
        final IRecipeManager manager = IColonyManager.getInstance().getRecipeManager();
        for (final AbstractCraftingBuildingModule module : modules(building))
        {
            final Set<String> held = new HashSet<>();
            for (final IToken<?> token : module.getRecipes())
            {
                final IRecipeStorage storage = manager.getRecipe(token);
                if (storage != null)
                {
                    held.add(signature(storage));
                }
            }
            final List<IToken<?>> disabled = ((AbstractCraftingBuildingModuleAccessor) module).interregne$disabledRecipes();
            boolean changed = false;
            for (final Entry entry : catalogue(level, module))
            {
                if (entry.custom() || entry.level() > building.getBuildingLevel())
                {
                    continue;
                }
                final boolean startsOn = entry.shown().getIntermediate() != Blocks.AIR;
                for (final IRecipeStorage variant : entry.variants())
                {
                    if (held.add(signature(variant)))
                    {
                        final IToken<?> token = manager.checkOrAddRecipe(variant);
                        module.addRecipeToList(token, false);
                        if (!startsOn)
                        {
                            disabled.add(token);
                        }
                        else
                        {
                            module.handleRecipeUpdate(token);
                        }
                        changed = true;
                    }
                }
            }
            if (changed)
            {
                module.markDirty();
            }
        }
    }

    /** A moved hut is not synced again: the recipes its player switched off stay off. */
    public static void transferer(final int colony, final BlockPos before, final BlockPos after)
    {
        RemappageMod.transferer(SYNCED, colony + ":" + before.asLong(), colony + ":" + after.asLong());
    }

    /** Forgets that a hut was synced (tests, a hut rebuilt). */
    public static void resync(final IBuilding building)
    {
        SYNCED.remove(building.getColony().getID() + ":" + building.getPosition().asLong());
    }

    /**
     * The tokens a module holds for an entry (none when locked or held back by a research).
     */
    public static List<IToken<?>> held(final AbstractCraftingBuildingModule module, final Entry entry)
    {
        final IRecipeManager manager = IColonyManager.getInstance().getRecipeManager();
        final Set<String> wanted = new HashSet<>();
        for (final IRecipeStorage variant : entry.variants())
        {
            wanted.add(signature(variant));
        }
        final List<IToken<?>> tokens = new ArrayList<>();
        for (final IToken<?> token : module.getRecipes())
        {
            final IRecipeStorage storage = manager.getRecipe(token);
            if (storage != null && wanted.contains(signature(storage)))
            {
                tokens.add(token);
            }
        }
        return tokens;
    }

    /**
     * The state of an entry in this hut's module.
     */
    public static RecipeLevels.State state(final IBuilding building, final AbstractCraftingBuildingModule module, final Entry entry)
    {
        final List<IToken<?>> tokens = held(module, entry);
        int disabled = 0;
        for (final IToken<?> token : tokens)
        {
            disabled += module.isDisabled(token) ? 1 : 0;
        }
        return RecipeLevels.state(entry.level(), building.getBuildingLevel(), tokens.size(), disabled);
    }

    /**
     * What every recipe a module holds switched on makes from what, read once to ask {@link #allumee} of many entries.
     */
    static Set<String> actives(final AbstractCraftingBuildingModule module)
    {
        final IRecipeManager manager = IColonyManager.getInstance().getRecipeManager();
        final Set<String> actives = new HashSet<>();
        for (final IToken<?> token : module.getRecipes())
        {
            final IRecipeStorage storage = module.isDisabled(token) ? null : manager.getRecipe(token);
            if (storage != null)
            {
                actives.add(signature(storage));
            }
        }
        return actives;
    }

    /** Whether {@link #state} would say this entry is on, from its module's {@link #actives}. */
    static boolean allumee(final IBuilding building, final Set<String> actives, final Entry entry)
    {
        return entry.level() <= building.getBuildingLevel() && entry.variants().stream().anyMatch(variant -> actives.contains(signature(variant)));
    }

    /**
     * Switches every variant of an entry on or off; false when the crafter does not hold it.
     */
    public static boolean set(final AbstractCraftingBuildingModule module, final Entry entry, final boolean on)
    {
        final List<IToken<?>> tokens = held(module, entry);
        if (tokens.isEmpty())
        {
            return false;
        }
        final List<IToken<?>> disabled = ((AbstractCraftingBuildingModuleAccessor) module).interregne$disabledRecipes();
        for (final IToken<?> token : tokens)
        {
            if (on)
            {
                if (disabled.remove(token))
                {
                    module.handleRecipeUpdate(token);
                }
            }
            else if (!disabled.contains(token))
            {
                disabled.add(token);
            }
        }
        module.markDirty();
        return true;
    }
}
