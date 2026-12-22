package fr.kodistan.interregne.client.arena;

import fr.kodistan.interregne.InterregneMod;
import fr.kodistan.interregne.arena.entity.ArenaBannerEntity;
import fr.kodistan.interregne.arena.entity.ArenaSoldier;
import fr.kodistan.interregne.arena.item.ArenaBannerItem;
import com.mojang.blaze3d.vertex.PoseStack;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.world.item.ItemDisplayContext;
import net.minecraft.world.item.ItemStack;
import software.bernie.geckolib.renderer.GeoItemRenderer;
import net.minecraft.client.renderer.culling.Frustum;
import net.minecraft.client.renderer.entity.EntityRendererProvider;
import net.minecraft.resources.ResourceLocation;
import software.bernie.geckolib.animation.AnimationState;
import software.bernie.geckolib.cache.object.GeoBone;
import software.bernie.geckolib.constant.DataTickets;
import software.bernie.geckolib.model.GeoModel;
import software.bernie.geckolib.model.data.EntityModelData;
import software.bernie.geckolib.renderer.GeoEntityRenderer;
import software.bernie.geckolib.renderer.layer.AutoGlowingGeoLayer;

/**
 * The reinforcement soldiers (mod/docs/mode-pvp.md, 5.6), drawn with the GeckoLib files of the war's troops at level 3
 * ({@code geo/entity/<troop>_3.geo.json}, {@code textures/entity/war/<troop>_3.png},
 * {@code animations/entity/<troop>.animation.json}). A renderer of our own: the war's {@code TroopModel} is bound to the
 * MineColonies raider class, which these soldiers must never be.
 */
public final class ArenaTroopRenderer<T extends ArenaSoldier> extends GeoEntityRenderer<T>
{
    /** The war troop level whose look the soldiers wear. */
    public static final int LEVEL = 3;

    private static final ResourceLocation BANNER_GEO = ResourceLocation.fromNamespaceAndPath(InterregneMod.MODID, "geo/entity/arena_banner.geo.json");
    private static final ResourceLocation BANNER_TEXTURE = ResourceLocation.fromNamespaceAndPath(InterregneMod.MODID, "textures/entity/arene/banniere.png");
    private static final ResourceLocation BANNER_ANIMATION = ResourceLocation.fromNamespaceAndPath(InterregneMod.MODID, "animations/entity/arena_banner.animation.json");

    public ArenaTroopRenderer(final EntityRendererProvider.Context context, final String troop)
    {
        super(context, new Model<>(troop));
        this.shadowRadius = 0.5F;
    }

    private static final class Model<T extends ArenaSoldier> extends GeoModel<T>
    {
        private static final float DEG = (float) (Math.PI / 180.0D);

        private final ResourceLocation model;
        private final ResourceLocation texture;
        private final ResourceLocation animations;

        Model(final String troop)
        {
            model = ResourceLocation.fromNamespaceAndPath(InterregneMod.MODID, "geo/entity/" + troop + "_" + LEVEL + ".geo.json");
            texture = ResourceLocation.fromNamespaceAndPath(InterregneMod.MODID, "textures/entity/war/" + troop + "_" + LEVEL + ".png");
            animations = ResourceLocation.fromNamespaceAndPath(InterregneMod.MODID, "animations/entity/" + troop + ".animation.json");
        }

        @Override
        public ResourceLocation getModelResource(final T animatable)
        {
            return model;
        }

        @Override
        public ResourceLocation getTextureResource(final T animatable)
        {
            return texture;
        }

        @Override
        public ResourceLocation getAnimationResource(final T animatable)
        {
            return animations;
        }

        /** The look direction on top of the animated head, so the soldier follows its target (as the war troops do). */
        @Override
        public void setCustomAnimations(final T animatable, final long instanceId, final AnimationState<T> state)
        {
            super.setCustomAnimations(animatable, instanceId, state);
            final GeoBone head = getAnimationProcessor().getBone("head");
            if (head != null)
            {
                final EntityModelData look = state.getData(DataTickets.ENTITY_MODEL_DATA);
                head.setRotX(head.getRotX() + look.headPitch() * DEG);
                head.setRotY(head.getRotY() + look.netHeadYaw() * DEG);
            }
        }
    }

    /**
     * The planted banner (Blockbench source art/arene/banniere.bbmodel, GeckoLib): about three blocks high at its own
     * size, the pommels glowing ({@code banniere_glowmask}) so that it is found from afar.
     */
    public static final class BannerRenderer extends GeoEntityRenderer<ArenaBannerEntity>
    {
        public BannerRenderer(final EntityRendererProvider.Context context)
        {
            super(context, new BannerModel());
            addRenderLayer(new AutoGlowingGeoLayer<>(this));
            this.shadowRadius = 0.4F;
        }

        @Override
        public boolean shouldRender(final ArenaBannerEntity entity, final Frustum frustum, final double x, final double y, final double z)
        {
            return entity.shouldRender(x, y, z) && frustum.isVisible(entity.getBoundingBox().expandTowards(0, 2, 0).inflate(1));
        }
    }

    /**
     * The banner item, drawn as the planted banner. The model is 46 pixels tall, its tip 3 pixels under the ground:
     * brought to one block, standing on the bottom of the item's cube, in its middle; the item model's display transforms ({@code models/item/arena_banner.json})
     * place it in hand, on the ground and in the inventory.
     */
    public static final class BannerItemRenderer extends GeoItemRenderer<ArenaBannerItem>
    {
        private static final float SCALE = 16.0F / 46.0F;
        private static final float TIP = 3.0F / 46.0F;

        public BannerItemRenderer()
        {
            super(new ItemModel());
            withScale(SCALE);
            addRenderLayer(new AutoGlowingGeoLayer<>(this));
        }

        @Override
        public void renderByItem(final ItemStack stack, final ItemDisplayContext context, final PoseStack poseStack, final MultiBufferSource buffers,
          final int light, final int overlay)
        {
            poseStack.pushPose();
            // GeckoLib draws the model from the cube's corner: brought to its middle
            poseStack.translate(0.5, TIP, 0.5);
            super.renderByItem(stack, context, poseStack, buffers, light, overlay);
            poseStack.popPose();
        }
    }

    private static final class BannerModel extends GeoModel<ArenaBannerEntity>
    {
        @Override
        public ResourceLocation getModelResource(final ArenaBannerEntity animatable)
        {
            return BANNER_GEO;
        }

        @Override
        public ResourceLocation getTextureResource(final ArenaBannerEntity animatable)
        {
            return BANNER_TEXTURE;
        }

        @Override
        public ResourceLocation getAnimationResource(final ArenaBannerEntity animatable)
        {
            return BANNER_ANIMATION;
        }
    }

    private static final class ItemModel extends GeoModel<ArenaBannerItem>
    {
        @Override
        public ResourceLocation getModelResource(final ArenaBannerItem animatable)
        {
            return BANNER_GEO;
        }

        @Override
        public ResourceLocation getTextureResource(final ArenaBannerItem animatable)
        {
            return BANNER_TEXTURE;
        }

        @Override
        public ResourceLocation getAnimationResource(final ArenaBannerItem animatable)
        {
            return BANNER_ANIMATION;
        }
    }
}
