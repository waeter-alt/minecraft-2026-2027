// [claude-build] Un grain de poussiere ou une brindille aspire a l'entree d'un courant d'air (client) : petit, plus lent que les filets, il
// tremble un peu en montant ; il s'efface vite une fois sorti du courant.
package fr.atelier.grappin;

import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.particle.Particle;
import net.minecraft.client.particle.ParticleProvider;
import net.minecraft.client.particle.ParticleRenderType;
import net.minecraft.client.particle.SpriteSet;
import net.minecraft.client.particle.TextureSheetParticle;
import net.minecraft.core.BlockPos;
import net.minecraft.core.particles.SimpleParticleType;

public class PoussiereVent extends TextureSheetParticle {
    private static final int SORTIE = 6;

    private final double vx;
    private final double vy;
    private final double vz;
    private int dehors = -1;

    protected PoussiereVent(ClientLevel niveau, double x, double y, double z, double vx, double vy, double vz, SpriteSet images) {
        super(niveau, x, y, z);
        this.vx = vx;
        this.vy = vy;
        this.vz = vz;
        xd = vx;
        yd = vy;
        zd = vz;
        quadSize = 0.03f + 0.025f * random.nextFloat();
        lifetime = 30 + random.nextInt(16);
        gravity = 0;
        friction = 1;
        hasPhysics = false;
        pickSprite(images);
    }

    @Override
    public ParticleRenderType getRenderType() {
        return ParticleRenderType.PARTICLE_SHEET_TRANSLUCENT;
    }

    @Override
    public void tick() {
        double t = 0.03;
        xd = vx + (random.nextDouble() - 0.5) * t;
        yd = vy + (random.nextDouble() - 0.5) * t;
        zd = vz + (random.nextDouble() - 0.5) * t;
        super.tick();
        if (dehors < 0 && !(level.getBlockState(BlockPos.containing(x, y, z)).getBlock() instanceof CourantAir)) {
            dehors = 0;
        } else if (dehors >= 0) {
            alpha = Math.max(0, 1 - (float) ++dehors / SORTIE);
            if (dehors >= SORTIE) {
                remove();
            }
        }
    }

    public static class Fournisseur implements ParticleProvider<SimpleParticleType> {
        private final SpriteSet images;

        public Fournisseur(SpriteSet images) {
            this.images = images;
        }

        @Override
        public Particle createParticle(SimpleParticleType type, ClientLevel niveau, double x, double y, double z, double vx, double vy, double vz) {
            return new PoussiereVent(niveau, x, y, z, vx, vy, vz, images);
        }
    }
}
