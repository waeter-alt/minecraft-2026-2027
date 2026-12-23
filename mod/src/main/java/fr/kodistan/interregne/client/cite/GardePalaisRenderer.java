package fr.kodistan.interregne.client.cite;

import fr.kodistan.interregne.InterregneMod;
import fr.kodistan.interregne.cite.shop.ShopEntities;
import fr.kodistan.interregne.cite.shop.ShopkeeperEntity;
import net.minecraft.client.renderer.entity.EntityRendererProvider;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.entity.EntityType;
import software.bernie.geckolib.animatable.GeoReplacedEntity;
import software.bernie.geckolib.animatable.instance.AnimatableInstanceCache;
import software.bernie.geckolib.animation.AnimatableManager;
import software.bernie.geckolib.animation.AnimationController;
import software.bernie.geckolib.animation.AnimationState;
import software.bernie.geckolib.animation.PlayState;
import software.bernie.geckolib.animation.RawAnimation;
import software.bernie.geckolib.model.GeoModel;
import software.bernie.geckolib.renderer.GeoReplacedEntityRenderer;
import software.bernie.geckolib.util.GeckoLibUtil;

/**
 * The palace guards (role {@link #ROLE}): a city NPC drawn with its own Blockbench model (art/garde_palais) instead of a
 * player skin. Closed helm, halberd planted at its side, it does not turn its head: only a slow breath moves it.
 */
public final class GardePalaisRenderer extends GeoReplacedEntityRenderer<ShopkeeperEntity, GardePalaisRenderer.Garde>
{
    public static final String ROLE = fr.kodistan.interregne.cite.palais.GardesPalais.ROLE;
    /** A head taller than the players who climb the stairs. */
    private static final float ECHELLE = 1.12F;

    GardePalaisRenderer(final EntityRendererProvider.Context context)
    {
        super(context, new Modele(), new Garde());
        this.shadowRadius = 0.55F;
        withScale(ECHELLE);
    }

    /** Nothing written over a guard, not even under the crosshair (the shop renderers' rule for the anonymous NPCs). */
    @Override
    public boolean shouldShowName(final ShopkeeperEntity entity)
    {
        return false;
    }

    /**
     * Must be a {@link GeoReplacedEntity}: GeckoLib only feeds the entity's tick to the animation clock for those.
     */
    public static final class Garde implements GeoReplacedEntity
    {
        private static final RawAnimation IDLE = RawAnimation.begin().thenLoop("animation.garde_palais.idle");
        private final AnimatableInstanceCache cache = GeckoLibUtil.createInstanceCache(this);

        @Override
        public EntityType<?> getReplacingEntityType()
        {
            return ShopEntities.VENDEUR.get();
        }

        @Override
        public void registerControllers(final AnimatableManager.ControllerRegistrar controllers)
        {
            controllers.add(new AnimationController<>(this, "souffle", 0, this::souffle));
        }

        private PlayState souffle(final AnimationState<Garde> state)
        {
            return state.setAndContinue(IDLE);
        }

        @Override
        public AnimatableInstanceCache getAnimatableInstanceCache()
        {
            return cache;
        }

        @Override
        public double getTick(final Object object)
        {
            return object instanceof ShopkeeperEntity entity ? entity.tickCount : 0;
        }
    }

    private static final class Modele extends GeoModel<Garde>
    {
        private static final ResourceLocation GEO = ResourceLocation.fromNamespaceAndPath(InterregneMod.MODID, "geo/entity/garde_palais.geo.json");
        private static final ResourceLocation TEXTURE = ResourceLocation.fromNamespaceAndPath(InterregneMod.MODID, "textures/entity/garde_palais.png");
        private static final ResourceLocation ANIMATIONS = ResourceLocation.fromNamespaceAndPath(InterregneMod.MODID, "animations/entity/garde_palais.animation.json");

        @Override
        public ResourceLocation getModelResource(final Garde animatable)
        {
            return GEO;
        }

        @Override
        public ResourceLocation getTextureResource(final Garde animatable)
        {
            return TEXTURE;
        }

        @Override
        public ResourceLocation getAnimationResource(final Garde animatable)
        {
            return ANIMATIONS;
        }
    }
}
