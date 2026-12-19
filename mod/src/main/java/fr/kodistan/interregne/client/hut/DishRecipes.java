package fr.kodistan.interregne.client.hut;

import com.minecolonies.api.crafting.ItemStorage;
import com.minecolonies.api.util.ItemStackUtils;
import com.minecolonies.core.colony.crafting.CustomRecipe;
import com.minecolonies.core.colony.crafting.CustomRecipeManager;
import net.minecraft.client.Minecraft;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.tags.TagKey;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.crafting.Ingredient;
import net.minecraft.world.item.crafting.RecipeHolder;
import net.minecraft.world.item.crafting.RecipeType;
import org.jetbrains.annotations.Nullable;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * Where a dish really comes from, read from what the client already holds (MineColonies' synced crafter recipes and the
 * game's recipes): the restaurant cooks what is raw (see {@code Kitchen}), the kitchen and the bakery know some recipes
 * by themselves and can be taught the game's crafting recipes their tags allow.
 */
final class DishRecipes
{
    /**
     * One way to make a thing.
     *
     * @param where   the hut block of the building that makes it
     * @param level   the hut level it asks for, 0 for any
     * @param teach   the player has to teach it to the worker
     * @param others  how many other recipes make the same thing
     */
    record Step(ItemStack out, List<ItemStack> inputs, String where, int level, boolean teach, boolean cooked, int others)
    {
    }

    /** A dish's whole chain: the steps, dish first, and what has to be brought. */
    record Card(List<Step> steps, List<ItemStack> raw)
    {
    }

    private static final String RESTAURANT = "cook";
    private static final String KITCHEN = "kitchen";
    private static final String BAKERY = "baker";

    private final Map<Item, Card> cards = new java.util.HashMap<>();
    private final Map<Item, Step> steps = new java.util.HashMap<>();

    Card card(final ItemStack dish)
    {
        return cards.computeIfAbsent(dish.getItem(), item -> {
            final DishChain<Item> chain = DishChain.of(item, next -> {
                final Step step = step(next, next == item);
                return step == null ? List.of() : step.inputs().stream().map(ItemStack::getItem).toList();
            });
            return new Card(chain.made().stream().map(steps::get).toList(),
              chain.raw().stream().filter(raw -> raw != item).map(ItemStack::new).toList());
        });
    }

    /** The hut block of a building, to show it by its icon and name. */
    static ItemStack hut(final String where)
    {
        return new ItemStack(BuiltInRegistries.ITEM.get(ResourceLocation.fromNamespaceAndPath("minecolonies", "blockhut" + where)));
    }

    @Nullable
    private Step step(final Item item, final boolean dish)
    {
        Step step = steps.get(item);
        if (step == null)
        {
            step = smelted(item);
            if (step == null)
            {
                step = known(item);
            }
            // The game's own things used as ingredients (sugar, a bowl…) are brought as they are
            if (step == null && (dish || !"minecraft".equals(BuiltInRegistries.ITEM.getKey(item).getNamespace())))
            {
                step = taught(item);
            }
            if (step != null)
            {
                steps.put(item, step);
            }
        }
        return step;
    }

    /** Cooked on the spot by the restaurant, from something it recognises as raw food. */
    @Nullable
    private static Step smelted(final Item item)
    {
        if (new ItemStack(item).getFoodProperties(null) == null)
        {
            return null;
        }
        for (final var holder : Minecraft.getInstance().level.getRecipeManager().getAllRecipesFor(RecipeType.SMELTING))
        {
            if (!holder.value().getResultItem(Minecraft.getInstance().level.registryAccess()).is(item))
            {
                continue;
            }
            for (final Ingredient ingredient : holder.value().getIngredients())
            {
                for (final ItemStack raw : ingredient.getItems())
                {
                    if (ItemStackUtils.ISCOOKABLE.test(raw))
                    {
                        return new Step(new ItemStack(item), List.of(raw.copy()), RESTAURANT, 0, false, true, 0);
                    }
                }
            }
        }
        return null;
    }

    /** A recipe the kitchen or the bakery knows by itself. */
    @Nullable
    private static Step known(final Item item)
    {
        final List<CustomRecipe> recipes = CustomRecipeManager.getInstance().getAllRecipes().entrySet().stream()
          .filter(e -> e.getKey().startsWith(KITCHEN) || e.getKey().startsWith("chef") || e.getKey().startsWith(BAKERY))
          .flatMap(e -> e.getValue().values().stream())
          .filter(r -> r.getPrimaryOutput().is(item))
          // The plainest first: lowest hut level, then by name
          .sorted(Comparator.comparingInt(CustomRecipe::getMinBuildingLevel).thenComparing(r -> r.getRecipeId().toString()))
          .toList();
        if (recipes.isEmpty())
        {
            return null;
        }
        final CustomRecipe recipe = recipes.getFirst();
        final List<ItemStack> inputs = new ArrayList<>();
        for (final ItemStorage input : recipe.getInputs())
        {
            inputs.add(input.getItemStack().copyWithCount(input.getAmount()));
        }
        return new Step(recipe.getPrimaryOutput().copy(), merged(inputs), recipe.getCrafter().startsWith(BAKERY) ? BAKERY : KITCHEN,
          recipe.getMinBuildingLevel(), false, false, recipes.size() - 1);
    }

    /** A crafting recipe of the game that the bakery or the kitchen accepts to be taught. */
    @Nullable
    private static Step taught(final Item item)
    {
        final var registries = Minecraft.getInstance().level.registryAccess();
        final List<RecipeHolder<?>> recipes = new ArrayList<>(Minecraft.getInstance().level.getRecipeManager().getAllRecipesFor(RecipeType.CRAFTING).stream()
          .filter(h -> h.value().getResultItem(registries).is(item))
          .toList());
        // Plant-based variants (soy_…) come after the plain recipe
        recipes.sort(Comparator.comparing((RecipeHolder<?> h) -> h.id().getPath().startsWith("soy_")).thenComparing(h -> h.id().toString()));
        for (final RecipeHolder<?> holder : recipes)
        {
            final List<ItemStack> inputs = new ArrayList<>();
            boolean cookIngredient = false;
            for (final Ingredient ingredient : holder.value().getIngredients())
            {
                if (ingredient.getItems().length == 0)
                {
                    continue;
                }
                // A tag's first item can be an oddity: the milk bucket stands for any milk
                final ItemStack input = Arrays.stream(ingredient.getItems()).filter(i -> i.is(Items.MILK_BUCKET) || i.is(Items.WATER_BUCKET))
                  .findFirst().orElse(ingredient.getItems()[0]).copyWithCount(1);
                cookIngredient |= input.is(tag("cook_ingredient"));
                inputs.add(input);
            }
            final ItemStack out = holder.value().getResultItem(registries).copy();
            final String where = out.is(tag("baker_product")) ? BAKERY
              : !out.is(tag("cook_product_excluded")) && (cookIngredient || out.is(tag("cook_product")) || out.getFoodProperties(null) != null) ? KITCHEN
              : null;
            if (where != null && !inputs.isEmpty())
            {
                return new Step(out, merged(inputs), where, 0, true, false, recipes.size() - 1);
            }
        }
        return null;
    }

    private static TagKey<Item> tag(final String path)
    {
        return TagKey.create(Registries.ITEM, ResourceLocation.fromNamespaceAndPath("minecolonies", path));
    }

    private static List<ItemStack> merged(final List<ItemStack> inputs)
    {
        final Map<Item, ItemStack> byItem = new LinkedHashMap<>();
        for (final ItemStack input : inputs)
        {
            final ItemStack sum = byItem.get(input.getItem());
            if (sum == null)
            {
                byItem.put(input.getItem(), input.copy());
            }
            else
            {
                sum.grow(input.getCount());
            }
        }
        return List.copyOf(byItem.values());
    }
}
