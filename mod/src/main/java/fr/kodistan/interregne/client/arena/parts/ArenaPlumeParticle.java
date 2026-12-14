package fr.kodistan.interregne.client.arena.parts;

import fr.kodistan.interregne.InterregneMod;
import fr.kodistan.interregne.arena.ArenaPlumeOptions;
import fr.kodistan.interregne.arena.ArenaPlumeParts;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.particle.Particle;
import net.minecraft.client.particle.ParticleProvider;
import net.minecraft.client.particle.ParticleRenderType;
import net.minecraft.client.particle.SpriteSet;
import net.minecraft.client.particle.TextureSheetParticle;
import net.minecraft.client.renderer.LightTexture;
import net.minecraft.world.phys.AABB;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.RegisterParticleProvidersEvent;

/**
 * A puff of a plume ({@code interregne:arena_plume}, retours 3): campfire smoke, coloured, nearly opaque, lit at full
 * brightness, rising at its first speed without slowing (a ceiling stops it), growing and fading out over its last third.
 */
public class ArenaPlumeParticle extends TextureSheetParticle
{
    private static final float ALPHA = 0.95F;

    private final float size;
    private final float spin;

    protected ArenaPlumeParticle(final ClientLevel level, final double x, final double y, final double z, final double xd, final double yd,
      final double zd, final ArenaPlumeOptions options)
    {
        super(level, x, y, z);
        this.xd = xd;
        this.yd = yd;
        this.zd = zd;
        size = options.size();
        quadSize = size / 2;
        setSize(0.3F, 0.3F);
        lifetime = Math.max(1, options.life());
        friction = 1F;
        gravity = 0;
        hasPhysics = true;
        setColor((options.color() >> 16 & 0xFF) / 255F, (options.color() >> 8 & 0xFF) / 255F, (options.color() & 0xFF) / 255F);
        alpha = ALPHA;
        roll = random.nextFloat() * (float) Math.PI * 2;
        oRoll = roll;
        spin = (random.nextFloat() - 0.5F) * 0.05F;
    }

    @Override
    public void tick()
    {
        oRoll = roll;
        roll += spin;
        super.tick();
        final float left = (lifetime - age) / (float) lifetime;
        alpha = ALPHA * Math.min(1F, Math.max(0F, left * 3F));
    }

    @Override
    public float getQuadSize(final float partialTicks)
    {
        return quadSize * (1F + 0.5F * Math.min(1F, (age + partialTicks) / lifetime));
    }

    @Override
    protected int getLightColor(final float partialTick)
    {
        return LightTexture.FULL_BRIGHT;
    }

    @Override
    public ParticleRenderType getRenderType()
    {
        return ParticleRenderType.PARTICLE_SHEET_TRANSLUCENT;
    }

    @Override
    public AABB getRenderBoundingBox(final float partialTicks)
    {
        return getBoundingBox().inflate(size);
    }

    public static class Provider implements ParticleProvider<ArenaPlumeOptions>
    {
        private final SpriteSet sprites;

        public Provider(final SpriteSet sprites)
        {
            this.sprites = sprites;
        }

        @Override
        public Particle createParticle(final ArenaPlumeOptions options, final ClientLevel level, final double x, final double y, final double z,
          final double xd, final double yd, final double zd)
        {
            final ArenaPlumeParticle particle = new ArenaPlumeParticle(level, x, y, z, xd, yd, zd, options);
            particle.pickSprite(sprites);
            return particle;
        }
    }

    @EventBusSubscriber(modid = InterregneMod.MODID, bus = EventBusSubscriber.Bus.MOD, value = Dist.CLIENT)
    public static final class Registration
    {
        private Registration()
        {
        }

        @SubscribeEvent
        public static void onProviders(final RegisterParticleProvidersEvent event)
        {
            event.registerSpriteSet(ArenaPlumeParts.PLUME, Provider::new);
        }
    }
}
