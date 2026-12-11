package fr.kodistan.interregne.client.arena.parts;

import fr.kodistan.interregne.arena.ArenaSmokeOptions;
import fr.kodistan.interregne.arena.entity.ArenaSmokeCloud;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.particle.Particle;
import net.minecraft.client.particle.ParticleProvider;
import net.minecraft.client.particle.ParticleRenderType;
import net.minecraft.client.particle.SpriteSet;
import net.minecraft.client.particle.TextureSheetParticle;
import net.minecraft.world.phys.AABB;
import org.jetbrains.annotations.Nullable;

/**
 * A puff of the smoke bomb's cloud ({@code interregne:arena_smoke}, retours 2, conception 2.2): a big grey square, nearly
 * opaque, turning slowly. It flies out from the cloud's centre, stops where it was aimed, and lasts the life its options
 * give, fading out over the last {@link ArenaSmokeCloud#FADE_TICKS}. Tied to its cloud, it fades at once when the cloud
 * is gone from this client (arena closed, cloud killed, out of tracking).
 */
public class ArenaSmokeParticle extends TextureSheetParticle
{
    private static final float ALPHA = 0.92F;
    private static final int GONE_FADE_TICKS = 10;

    private final float size;
    private final float spin;
    private int glide = Integer.MAX_VALUE;
    @Nullable
    private ArenaSmokeCloud cloud;

    protected ArenaSmokeParticle(final ClientLevel level, final double x, final double y, final double z, final double xd, final double yd,
      final double zd, final ArenaSmokeOptions options)
    {
        super(level, x, y, z);
        this.xd = xd;
        this.yd = yd;
        this.zd = zd;
        size = options.size();
        quadSize = size / 2;
        setSize(0.3F, 0.3F);
        lifetime = Math.max(1, options.life());
        friction = ArenaSmokeCloud.PUFF_FRICTION;
        gravity = 0;
        hasPhysics = true;
        final float grey = 0.6F + random.nextFloat() * 0.12F;
        setColor(grey, grey, grey * 1.02F);
        alpha = ALPHA;
        roll = random.nextFloat() * (float) Math.PI * 2;
        oRoll = roll;
        spin = (random.nextFloat() - 0.5F) * 0.03F;
    }

    /** Called by the cloud's emitter: the puff stops after {@code glide} ticks (0: it does not move) and follows its cloud. */
    void tie(final ArenaSmokeCloud cloud, final int glide)
    {
        this.cloud = cloud;
        this.glide = glide;
    }

    @Override
    public void tick()
    {
        if (age >= glide)
        {
            xd = 0;
            yd = 0;
            zd = 0;
        }
        if (cloud != null && cloud.isRemoved() && lifetime - age > GONE_FADE_TICKS)
        {
            lifetime = age + GONE_FADE_TICKS;
        }
        oRoll = roll;
        roll += spin;
        super.tick();
        final int left = lifetime - age;
        alpha = ALPHA * Math.min(1F, Math.max(0F, left / (float) ArenaSmokeCloud.FADE_TICKS));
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

    public static class Provider implements ParticleProvider<ArenaSmokeOptions>
    {
        private final SpriteSet sprites;

        public Provider(final SpriteSet sprites)
        {
            this.sprites = sprites;
        }

        @Override
        public Particle createParticle(final ArenaSmokeOptions options, final ClientLevel level, final double x, final double y, final double z,
          final double xd, final double yd, final double zd)
        {
            final ArenaSmokeParticle particle = new ArenaSmokeParticle(level, x, y, z, xd, yd, zd, options);
            particle.pickSprite(sprites);
            return particle;
        }
    }
}
