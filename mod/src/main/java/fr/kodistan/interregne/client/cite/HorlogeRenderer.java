package fr.kodistan.interregne.client.cite;

import fr.kodistan.interregne.InterregneMod;
import fr.kodistan.interregne.cite.eglise.Aiguilles;
import fr.kodistan.interregne.cite.eglise.HorlogeBlockEntity;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.phys.AABB;
import software.bernie.geckolib.animation.AnimationState;
import software.bernie.geckolib.cache.object.GeoBone;
import software.bernie.geckolib.model.GeoModel;
import software.bernie.geckolib.renderer.GeoBlockRenderer;

/**
 * The city clocks (GeckoLib): bones {@code aiguille_heures} and {@code aiguille_minutes} turn with the day time, read at
 * each frame and interpolated on time ({@link Aiguilles}); the lantern clock's geo also holds its dial. The bell-tower
 * clock is seen from the whole city (256 blocks), the lantern's from 128; their render box covers the hands, which
 * overhang the block.
 */
public final class HorlogeRenderer extends GeoBlockRenderer<HorlogeBlockEntity>
{
    /**
     * Sign of a clockwise turn seen from the front, for a bone rotation about z. To check in game on the first capture
     * (two different hours): if the hands run backward, flip it.
     */
    static final float SENS = -1F;

    private final boolean clocher;

    public HorlogeRenderer(final boolean clocher)
    {
        super(new Model(clocher ? "horloge_clocher" : "horloge_lanternon"));
        this.clocher = clocher;
    }

    @Override
    public int getViewDistance()
    {
        return clocher ? 256 : 128;
    }

    @Override
    public AABB getRenderBoundingBox(final HorlogeBlockEntity clock)
    {
        return new AABB(clock.getBlockPos()).inflate(clocher ? 6 : 3);
    }

    private static final class Model extends GeoModel<HorlogeBlockEntity>
    {
        private final ResourceLocation geo;
        private final ResourceLocation texture;
        private final ResourceLocation animation;

        private Model(final String id)
        {
            this.geo = ResourceLocation.fromNamespaceAndPath(InterregneMod.MODID, "geo/block/" + id + ".geo.json");
            this.texture = ResourceLocation.fromNamespaceAndPath(InterregneMod.MODID, "textures/block/" + id + ".png");
            this.animation = ResourceLocation.fromNamespaceAndPath(InterregneMod.MODID, "animations/block/" + id + ".animation.json");
        }

        @Override
        public ResourceLocation getModelResource(final HorlogeBlockEntity clock)
        {
            return geo;
        }

        @Override
        public ResourceLocation getTextureResource(final HorlogeBlockEntity clock)
        {
            return texture;
        }

        @Override
        public ResourceLocation getAnimationResource(final HorlogeBlockEntity clock)
        {
            // never read: a clock has no animation controller, its hands are turned below
            return animation;
        }

        @Override
        public void setCustomAnimations(final HorlogeBlockEntity clock, final long instanceId, final AnimationState<HorlogeBlockEntity> state)
        {
            if (clock.getLevel() == null)
            {
                return;
            }
            final double[] angles = Aiguilles.angles(clock.getLevel().getDayTime() + (double) state.getPartialTick());
            turn("aiguille_heures", angles[0]);
            turn("aiguille_minutes", angles[1]);
        }

        private void turn(final String bone, final double degrees)
        {
            final GeoBone b = getAnimationProcessor().getBone(bone);
            if (b != null)
            {
                b.setRotZ(SENS * (float) Math.toRadians(degrees));
            }
        }
    }
}
