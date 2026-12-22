package fr.kodistan.interregne.dev.gametest;

import com.minecolonies.api.crafting.IGenericRecipe;
import com.minecolonies.core.colony.buildings.workerbuildings.BuildingFarmer;
import fr.kodistan.interregne.InterregneMod;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

import java.util.List;

/** JEI lit ces recettes : plus aucune ligne « Biomes » depuis la suppression du climat (FarmerCropRecipesMixin). */
@GameTestHolder(InterregneMod.MODID)
@PrefixGameTestTemplate(false)
public final class FermeSansBiomesTests
{
    @GameTest(template = "empty", batch = "fermeSansBiomes", timeoutTicks = 100)
    public static void recettesDeCultureSansBiomes(final GameTestHelper helper)
    {
        final List<IGenericRecipe> recettes = new BuildingFarmer.CraftingModule(null).getAdditionalRecipesForDisplayPurposesOnly(helper.getLevel());
        helper.assertTrue(!recettes.isEmpty(), "aucune recette de culture affichée : le test ne prouve rien");
        for (final IGenericRecipe recette : recettes)
        {
            final var lignes = recette.getRestrictions().get();
            helper.assertTrue(lignes.isEmpty(), "ligne de restriction (Biomes ?) encore affichée : " + lignes);
        }
        helper.succeed();
    }
}
