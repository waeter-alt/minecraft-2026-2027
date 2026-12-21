package fr.kodistan.interregne.mixin;

import com.minecolonies.api.crafting.GenericRecipe;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Redirect;

import net.minecraft.network.chat.Component;

import java.util.List;
import java.util.function.Supplier;

/**
 * The farmer's crop recipes (what JEI lists) carry a "Biomes" restriction line. No vegetable asks for a biome any more
 * (see {@link MinecoloniesCropBlockMixin}), so the recipe is built without its restrictions.
 */
@Mixin(targets = "com.minecolonies.core.colony.buildings.workerbuildings.BuildingFarmer$CraftingModule", remap = false)
public abstract class FarmerCropRecipesMixin
{
    @Redirect(method = "getAdditionalRecipesForDisplayPurposesOnly",
      at = @At(value = "INVOKE", target = "Lcom/minecolonies/api/crafting/GenericRecipe$Builder;withRestrictions(Ljava/util/function/Supplier;)Lcom/minecolonies/api/crafting/GenericRecipe$Builder;"))
    private GenericRecipe.Builder interregne$noBiomeRestriction(final GenericRecipe.Builder builder, final Supplier<List<Component>> restrictions)
    {
        return builder;
    }
}
