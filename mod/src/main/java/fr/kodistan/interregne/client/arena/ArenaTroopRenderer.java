package fr.kodistan.interregne.client.arena;

import fr.kodistan.interregne.InterregneMod;
import fr.kodistan.interregne.arena.entity.ArenaBannerEntity;
import fr.kodistan.interregne.arena.entity.ArenaSoldier;
import net.minecraft.client.renderer.culling.Frustum;
import net.minecraft.client.renderer.entity.EntityRendererProvider;
import net.minecraft.resources.ResourceLocation;
import software.bernie.geckolib.animation.AnimationState;
import software.bernie.geckolib.cache.object.GeoBone;
import software.bernie.geckolib.constant.DataTickets;
import software.bernie.geckolib.model.GeoModel;
import software.bernie.geckolib.model.data.EntityModelData;
import software.bernie.geckolib.renderer.GeoEntityRenderer;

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
     * The planted banner, provisional (the Blockbench model of its own is for later): the war's gonfanon at a quarter
     * of its size, so about three blocks high.
     */
    public static final class BannerRenderer extends GeoEntityRenderer<ArenaBannerEntity>
    {
        private static final float SCALE = 0.25F;

        public BannerRenderer(final EntityRendererProvider.Context context)
        {
            super(context, new BannerModel());
            withScale(SCALE);
            this.shadowRadius = 0.4F;
        }

        @Override
        public boolean shouldRender(final ArenaBannerEntity entity, final Frustum frustum, final double x, final double y, final double z)
        {
            return entity.shouldRender(x, y, z) && frustum.isVisible(entity.getBoundingBox().expandTowards(0, 2, 0).inflate(1));
        }
    }

    private static final class BannerModel extends GeoModel<ArenaBannerEntity>
    {
        private static final ResourceLocation GEO = ResourceLocation.fromNamespaceAndPath(InterregneMod.MODID, "geo/entity/etendard_siege.geo.json");
        private static final ResourceLocation TEXTURE = ResourceLocation.fromNamespaceAndPath(InterregneMod.MODID, "textures/entity/war/etendard_siege.png");
        private static final ResourceLocation ANIMATION = ResourceLocation.fromNamespaceAndPath(InterregneMod.MODID, "animations/entity/etendard_siege.animation.json");

        @Override
        public ResourceLocation getModelResource(final ArenaBannerEntity animatable)
        {
            return GEO;
        }

        @Override
        public ResourceLocation getTextureResource(final ArenaBannerEntity animatable)
        {
            return TEXTURE;
        }

        @Override
        public ResourceLocation getAnimationResource(final ArenaBannerEntity animatable)
        {
            return ANIMATION;
        }
    }
}
