package fr.kodistan.interregne.client.arena;

import com.mojang.blaze3d.vertex.PoseStack;
import fr.kodistan.interregne.InterregneMod;
import fr.kodistan.interregne.arena.ArenaKitParts;
import fr.kodistan.interregne.arena.entity.ArenaVendor;
import fr.kodistan.interregne.client.cite.EtiquetteVendeur;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.entity.EntityRendererProvider;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.entity.EntityType;
import software.bernie.geckolib.animatable.GeoReplacedEntity;
import software.bernie.geckolib.animatable.instance.AnimatableInstanceCache;
import software.bernie.geckolib.animation.AnimatableManager;
import software.bernie.geckolib.animation.AnimationController;
import software.bernie.geckolib.animation.AnimationState;
import software.bernie.geckolib.animation.RawAnimation;
import software.bernie.geckolib.cache.object.GeoBone;
import software.bernie.geckolib.constant.DataTickets;
import software.bernie.geckolib.model.GeoModel;
import software.bernie.geckolib.model.data.EntityModelData;
import software.bernie.geckolib.renderer.GeoReplacedEntityRenderer;
import software.bernie.geckolib.util.GeckoLibUtil;

/**
 * The counter clerk: our GeckoLib model (Blockbench source art/guichetier/guichetier.bbmodel), idle with a coin tossed
 * every few seconds, head following the nearest player. The entity stays a plain mob: GeckoLib draws it through a
 * stand-in ({@link Clerk}), which must be a {@link GeoReplacedEntity} for the animation clock to run.
 */
public class VendorRenderer extends GeoReplacedEntityRenderer<ArenaVendor, VendorRenderer.Clerk>
{
    public VendorRenderer(final EntityRendererProvider.Context context)
    {
        super(context, new Model(), new Clerk());
        this.shadowRadius = 0.5F;
    }

    @Override
    protected void renderNameTag(final ArenaVendor entity, final Component name, final PoseStack pose, final MultiBufferSource buffers, final int light, final float partialTick)
    {
        // Above the feather of the hat, which would cross the letters.
        pose.pushPose();
        pose.translate(0.0F, 0.3F, 0.0F);
        EtiquetteVendeur.dessiner(entity, name, pose, buffers, partialTick);
        pose.popPose();
    }

    public static final class Clerk implements GeoReplacedEntity
    {
        private static final RawAnimation IDLE = RawAnimation.begin().thenLoop("animation.guichetier.idle");
        private final AnimatableInstanceCache cache = GeckoLibUtil.createInstanceCache(this);

        @Override
        public EntityType<?> getReplacingEntityType()
        {
            return ArenaKitParts.VENDOR.get();
        }

        @Override
        public void registerControllers(final AnimatableManager.ControllerRegistrar controllers)
        {
            controllers.add(new AnimationController<>(this, "idle", 4, state -> state.setAndContinue(IDLE)));
        }

        @Override
        public AnimatableInstanceCache getAnimatableInstanceCache()
        {
            return cache;
        }

        @Override
        public double getTick(final Object object)
        {
            return object instanceof ArenaVendor vendor ? vendor.tickCount : 0;
        }
    }

    private static final class Model extends GeoModel<Clerk>
    {
        private static final float DEG = (float) (Math.PI / 180.0D);
        private static final ResourceLocation GEO = ResourceLocation.fromNamespaceAndPath(InterregneMod.MODID, "geo/entity/guichetier.geo.json");
        private static final ResourceLocation TEXTURE = ResourceLocation.fromNamespaceAndPath(InterregneMod.MODID, "textures/entity/guichetier.png");
        private static final ResourceLocation ANIMATION =
          ResourceLocation.fromNamespaceAndPath(InterregneMod.MODID, "animations/entity/guichetier.animation.json");

        @Override
        public ResourceLocation getModelResource(final Clerk animatable)
        {
            return GEO;
        }

        @Override
        public ResourceLocation getTextureResource(final Clerk animatable)
        {
            return TEXTURE;
        }

        @Override
        public ResourceLocation getAnimationResource(final Clerk animatable)
        {
            return ANIMATION;
        }

        @Override
        public void setCustomAnimations(final Clerk animatable, final long instanceId, final AnimationState<Clerk> state)
        {
            super.setCustomAnimations(animatable, instanceId, state);
            final GeoBone head = getAnimationProcessor().getBone("head");
            final EntityModelData look = state.getData(DataTickets.ENTITY_MODEL_DATA);
            if (head != null && look != null)
            {
                head.setRotX(head.getRotX() + look.headPitch() * DEG);
                head.setRotY(head.getRotY() + look.netHeadYaw() * DEG);
            }
        }
    }
}
