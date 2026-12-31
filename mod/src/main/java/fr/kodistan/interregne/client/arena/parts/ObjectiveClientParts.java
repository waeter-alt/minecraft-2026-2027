package fr.kodistan.interregne.client.arena.parts;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.math.Axis;
import fr.kodistan.interregne.arena.ArenaObjectiveParts;
import fr.kodistan.interregne.arena.objective.ArenaCarriedEntity;
import fr.kodistan.interregne.client.arena.GimmickHudLayer;
import fr.kodistan.interregne.client.arena.ObjectiveHud;
import fr.kodistan.interregne.client.arena.accueil.Accueil;
import net.minecraft.client.renderer.LightTexture;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.culling.Frustum;
import net.minecraft.client.renderer.entity.EntityRenderer;
import net.minecraft.client.renderer.entity.EntityRendererProvider;
import net.minecraft.client.renderer.entity.ItemRenderer;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.client.renderer.texture.TextureAtlas;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.Mth;
import net.minecraft.world.item.ItemDisplayContext;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.neoforge.client.event.EntityRenderersEvent;

/**
 * Client side of the objectives: the relic on the ground, the HUD panel and the edge arrows ({@link ObjectiveHud}).
 * Called once from {@link ArenaClientParts}.
 */
public final class ObjectiveClientParts
{
    private ObjectiveClientParts()
    {
    }

    public static void register(final IEventBus modBus)
    {
        modBus.addListener(EntityRenderersEvent.RegisterRenderers.class,
          event -> event.registerEntityRenderer(ArenaObjectiveParts.CARRIED.get(), CarriedRenderer::new));
        GimmickHudLayer.add(new ObjectiveHud.Panel());
        GimmickHudLayer.add(new ObjectiveHud.Arrows());
    }

    /**
     * Provisional look: the objective's item, big, turning and bobbing, always lit; on the ground after a death it turns
     * faster and lower. The Blockbench models of the relic and the Flame come as their items' models.
     */
    static final class CarriedRenderer extends EntityRenderer<ArenaCarriedEntity>
    {
        private static final float SCALE = 1.8F;
        private final ItemRenderer items;

        CarriedRenderer(final EntityRendererProvider.Context context)
        {
            super(context);
            items = context.getItemRenderer();
            shadowRadius = 0.4F;
        }

        /** The welcome's film plays its own relic: this one would glow through the character. */
        @Override
        public boolean shouldRender(final ArenaCarriedEntity entity, final Frustum frustum, final double x, final double y, final double z)
        {
            return !Accueil.enCours() && super.shouldRender(entity, frustum, x, y, z);
        }

        @Override
        public void render(final ArenaCarriedEntity entity, final float yaw, final float partialTick, final PoseStack pose,
                           final MultiBufferSource buffers, final int light)
        {
            final float time = entity.tickCount + partialTick;
            final boolean dropped = entity.dropped();
            pose.pushPose();
            pose.translate(0, (dropped ? 0.2 : 0.5) + Mth.sin(time / 8F) * 0.12, 0);
            pose.mulPose(Axis.YP.rotationDegrees(time * (dropped ? 12F : 4F)));
            pose.scale(SCALE, SCALE, SCALE);
            items.renderStatic(entity.item(), ItemDisplayContext.GROUND, LightTexture.FULL_BRIGHT, OverlayTexture.NO_OVERLAY, pose, buffers,
              entity.level(), entity.getId());
            pose.popPose();
            super.render(entity, yaw, partialTick, pose, buffers, light);
        }

        @Override
        public ResourceLocation getTextureLocation(final ArenaCarriedEntity entity)
        {
            return TextureAtlas.LOCATION_BLOCKS;
        }
    }
}
