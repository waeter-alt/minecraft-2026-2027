package fr.kodistan.interregne.client;

import com.ldtteam.structurize.items.ModItems;
import fr.kodistan.interregne.InterregneMod;
import net.minecraft.client.resources.model.BakedModel;
import net.minecraft.client.resources.model.ModelBakery;
import net.minecraft.client.resources.model.ModelResourceLocation;
import net.minecraft.resources.ResourceLocation;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.ModelEvent;

import java.util.Map;

/**
 * Structurize's build tool wears our « Sceptre de bâtisseur » model everywhere it is drawn. Swapped once the models are
 * baked rather than by a file under assets/structurize: which mod's file wins a shared path is not fixed.
 */
@EventBusSubscriber(modid = InterregneMod.MODID, value = Dist.CLIENT)
public final class SceptreModele
{
    private static final ModelResourceLocation SCEPTRE =
      ModelResourceLocation.standalone(ResourceLocation.fromNamespaceAndPath(InterregneMod.MODID, "item/sceptre_batisseur"));

    private SceptreModele()
    {
    }

    @SubscribeEvent
    public static void onRegister(final ModelEvent.RegisterAdditional event)
    {
        event.register(SCEPTRE);
    }

    @SubscribeEvent
    public static void onBaked(final ModelEvent.ModifyBakingResult event)
    {
        final Map<ModelResourceLocation, BakedModel> models = event.getModels();
        final BakedModel sceptre = models.get(SCEPTRE);
        if (sceptre == null || sceptre == models.get(ModelBakery.MISSING_MODEL_VARIANT))
        {
            InterregneMod.LOGGER.warn("Sceptre de bâtisseur : modèle {} absent, l'objet garde celui de Structurize", SCEPTRE.id());
            return;
        }
        models.put(ModelResourceLocation.inventory(ModItems.buildTool.getId()), sceptre);
    }
}
