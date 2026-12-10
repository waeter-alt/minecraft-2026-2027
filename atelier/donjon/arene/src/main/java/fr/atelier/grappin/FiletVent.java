// [claude-build] Un filet de vent (client) : un trait blanc fin, couche le long du courant qui l'emporte et ouvert vers la camera, si bien
// qu'un courant de travers se lit couche et une montee debout (une particule ordinaire fait toujours face a la camera : un trait y resterait
// debout a l'ecran). Il apparait en fondu, ondule a peine (FiletVentCalcul) et s'efface vite des qu'il sort du courant, au lieu de traverser
// le mur ou le plafond qui le borde.
package fr.atelier.grappin;

import com.mojang.blaze3d.vertex.VertexConsumer;

import org.joml.Vector3f;

import net.minecraft.client.Camera;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.particle.Particle;
import net.minecraft.client.particle.ParticleProvider;
import net.minecraft.client.particle.ParticleRenderType;
import net.minecraft.client.particle.SpriteSet;
import net.minecraft.client.particle.TextureSheetParticle;
import net.minecraft.client.renderer.LightTexture;
import net.minecraft.core.BlockPos;
import net.minecraft.core.particles.SimpleParticleType;
import net.minecraft.util.Mth;
import net.minecraft.world.phys.Vec3;

public class FiletVent extends TextureSheetParticle {
    private static final float DEMI_LARGEUR = 0.06f;
    private static final int SORTIE = 4;                  // ticks pour s'effacer une fois hors du courant

    private final Vector3f sens;
    private final Vector3f cote;                          // l'axe de l'ondulation, en travers du courant
    private final float demiLongueur;
    private final float phase;
    private int dehors = -1;

    protected FiletVent(ClientLevel niveau, double x, double y, double z, double vx, double vy, double vz, SpriteSet images) {
        super(niveau, x, y, z);
        xd = vx;
        yd = vy;
        zd = vz;
        double v = Math.sqrt(vx * vx + vy * vy + vz * vz);
        sens = v > 1e-6 ? new Vector3f((float) (vx / v), (float) (vy / v), (float) (vz / v)) : new Vector3f(0, 1, 0);
        Vector3f autre = Math.abs(sens.y) > 0.9f ? new Vector3f(1, 0, 0) : new Vector3f(0, 1, 0);
        cote = sens.cross(autre, new Vector3f()).normalize();
        demiLongueur = (float) FiletVentCalcul.longueurA(v) / 2;
        phase = random.nextFloat() * Mth.TWO_PI;
        quadSize = demiLongueur;                          // la boite de rendu doit couvrir tout le trait
        lifetime = 18 + random.nextInt(9);
        gravity = 0;
        friction = 1;
        hasPhysics = false;
        float bleu = 0.9f + 0.1f * random.nextFloat();
        setColor(0.9f * bleu, 0.95f * bleu, 1.0f);
        alpha = 0;
        pickSprite(images);
    }

    @Override
    public ParticleRenderType getRenderType() {
        return ParticleRenderType.PARTICLE_SHEET_TRANSLUCENT;
    }

    @Override
    public void tick() {
        super.tick();
        if (dehors < 0 && !(level.getBlockState(BlockPos.containing(x, y, z)).getBlock() instanceof CourantAir)) {
            dehors = 0;
        } else if (dehors >= 0 && ++dehors >= SORTIE) {
            remove();
        }
    }

    /** Assez de lumiere pour qu'un filet se voie dans une salle sombre, sans briller comme une etincelle. */
    @Override
    protected int getLightColor(float partialTick) {
        int c = super.getLightColor(partialTick);
        return LightTexture.pack(Math.max(LightTexture.block(c), 12), LightTexture.sky(c));
    }

    @Override
    public void render(VertexConsumer tampon, Camera camera, float partialTick) {
        Vec3 oeil = camera.getPosition();
        float age = this.age + partialTick;
        float e = FiletVentCalcul.ecart(age, phase);
        Vector3f p = new Vector3f((float) (Mth.lerp(partialTick, xo, x) - oeil.x), (float) (Mth.lerp(partialTick, yo, y) - oeil.y),
                (float) (Mth.lerp(partialTick, zo, z) - oeil.z)).add(cote.x * e, cote.y * e, cote.z * e);
        Vector3f largeur = sens.cross(new Vector3f(p).negate(), new Vector3f());          // en travers du trait, face a l'oeil
        if (largeur.lengthSquared() < 1e-6f) {
            largeur.set(cote);
        }
        largeur.normalize(DEMI_LARGEUR);
        Vector3f longueur = new Vector3f(sens).mul(demiLongueur);
        float a = FiletVentCalcul.opacite(age, lifetime) * (dehors < 0 ? 1 : Math.max(0, 1 - (dehors + partialTick) / SORTIE));
        int lumiere = getLightColor(partialTick);
        Vector3f[] coins = {
                new Vector3f(p).sub(longueur).sub(largeur), new Vector3f(p).sub(longueur).add(largeur),
                new Vector3f(p).add(longueur).add(largeur), new Vector3f(p).add(longueur).sub(largeur)};
        float[][] uv = {{getU0(), getV1()}, {getU1(), getV1()}, {getU1(), getV0()}, {getU0(), getV0()}};
        for (int face = 0; face < 2; face++) {            // les deux faces : on peut le regarder de n'importe quel cote
            for (int k = 0; k < 4; k++) {
                int i = face == 0 ? k : 3 - k;
                tampon.addVertex(coins[i].x, coins[i].y, coins[i].z).setUv(uv[i][0], uv[i][1]).setColor(rCol, gCol, bCol, a).setLight(lumiere);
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
            return new FiletVent(niveau, x, y, z, vx, vy, vz, images);
        }
    }
}
