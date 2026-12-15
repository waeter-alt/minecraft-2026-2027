package fr.kodistan.interregne.client.cite;

import com.mojang.blaze3d.vertex.PoseStack;
import fr.kodistan.interregne.InterregneMod;
import net.minecraft.client.model.HorseModel;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.entity.LivingEntityRenderer;
import net.minecraft.client.renderer.entity.layers.RenderLayer;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.animal.horse.Horse;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.ClientPlayerNetworkEvent;
import net.neoforged.neoforge.client.event.EntityRenderersEvent;
import net.neoforged.neoforge.event.entity.EntityLeaveLevelEvent;

import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

/**
 * Draws the stables' coats (textures/entity/cheval/&lt;coat&gt;.png, made from art/cite-ecuries/chevaux.bbmodel) over
 * the vanilla horse. The coat is opaque where the horse is and transparent on the saddle, bridle and reins, so the
 * vanilla saddle stays; the horse armour, inflated, stays in front.
 */
@EventBusSubscriber(modid = InterregneMod.MODID, value = Dist.CLIENT)
public final class RobeLayer extends RenderLayer<Horse, HorseModel<Horse>>
{
    private static final Map<Integer, String> COATS = new ConcurrentHashMap<>();

    private static final Map<String, ResourceLocation> TEXTURES = new ConcurrentHashMap<>();

    private RobeLayer(final LivingEntityRenderer<Horse, HorseModel<Horse>> parent)
    {
        super(parent);
    }

    public static void receive(final int entity, final String coat)
    {
        COATS.put(entity, coat);
    }

    /**
     * Drops the coat of an entity that never leaves a level: the stables window's preview horse, which is never added to
     * one, so {@link #onLeave} never sees it go.
     */
    public static void forget(final int entity)
    {
        COATS.remove(entity);
    }

    @org.jetbrains.annotations.Nullable
    static String coat(final int entity)
    {
        return COATS.get(entity);
    }

    @SubscribeEvent
    @SuppressWarnings("unchecked")
    public static void onLayers(final EntityRenderersEvent.AddLayers event)
    {
        final var renderer = event.getRenderer(EntityType.HORSE);
        if (renderer instanceof LivingEntityRenderer<?, ?> living)
        {
            final LivingEntityRenderer<Horse, HorseModel<Horse>> horses = (LivingEntityRenderer<Horse, HorseModel<Horse>>) living;
            horses.addLayer(new RobeLayer(horses));
        }
    }

    @SubscribeEvent
    public static void onLeave(final EntityLeaveLevelEvent event)
    {
        if (event.getLevel().isClientSide())
        {
            COATS.remove(event.getEntity().getId());
        }
    }

    @SubscribeEvent
    public static void onLogout(final ClientPlayerNetworkEvent.LoggingOut event)
    {
        COATS.clear();
    }

    @Override
    public void render(final PoseStack pose, final MultiBufferSource buffer, final int light, final Horse horse, final float limbSwing,
      final float limbSwingAmount, final float partialTick, final float ageInTicks, final float netHeadYaw, final float headPitch)
    {
        final String coat = COATS.get(horse.getId());
        if (coat == null || horse.isInvisible())
        {
            return;
        }
        final ResourceLocation texture = TEXTURES.computeIfAbsent(coat,
          c -> ResourceLocation.fromNamespaceAndPath(InterregneMod.MODID, "textures/entity/cheval/" + c + ".png"));
        renderColoredCutoutModel(getParentModel(), texture, pose, buffer, light, horse, -1);
    }
}
