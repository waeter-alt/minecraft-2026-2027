// [claude-build] Une plume du Roc des Souffles : projectile leger sans gravite, qui blesse les joueurs (jamais le Roc ni ses pieces) et
// disparait au premier bloc ou apres 5 s. Pas de modele : une traînee de particules aux couleurs de ses trois pennes.
package fr.atelier.grappin;

import org.joml.Vector3f;

import net.minecraft.core.particles.DustParticleOptions;
import net.minecraft.core.particles.ParticleOptions;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.entity.projectile.AbstractHurtingProjectile;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.EntityHitResult;
import net.minecraft.world.phys.Vec3;

public class PlumeRoc extends AbstractHurtingProjectile {
    private static final DustParticleOptions[] PENNES = {                           // azur #5ab4ea, cuivre #d9813e, orage #8f5bc9
            new DustParticleOptions(new Vector3f(0.353F, 0.706F, 0.918F), 1.6F),
            new DustParticleOptions(new Vector3f(0.851F, 0.506F, 0.243F), 1.6F),
            new DustParticleOptions(new Vector3f(0.561F, 0.357F, 0.788F), 1.6F)};
    private static final double VITESSE = 1.2;
    private static final int DUREE_MAX = 100;

    public PlumeRoc(EntityType<? extends PlumeRoc> type, Level level) {
        super(type, level);
    }

    public PlumeRoc(Level level, Roc tireur, Vec3 direction) {
        super(Grappin.PLUME_ROC.get(), tireur, direction.normalize().scale(VITESSE), level);
        this.setPos(tireur.getX(), tireur.getEyeY(), tireur.getZ());
        this.accelerationPower = 0;                                  // sans cela le constructeur vanilla ignore la vitesse et la plume accelere a chaque tick
        this.setDeltaMovement(direction.normalize().scale(VITESSE));
    }

    @Override
    public void tick() {
        super.tick();
        if (!this.level().isClientSide && this.tickCount > DUREE_MAX) {
            this.discard();
        }
    }

    @Override
    protected boolean canHitEntity(Entity cible) {
        return !(cible instanceof Roc) && !(cible instanceof RocPiece) && !(cible instanceof PlumeRoc) && super.canHitEntity(cible);
    }

    @Override
    protected void onHitEntity(EntityHitResult resultat) {
        super.onHitEntity(resultat);
        if (!this.level().isClientSide && resultat.getEntity() instanceof Player joueur) {
            joueur.hurt(this.damageSources().source(Roc.DEGATS), Reglages.ROC_PLUME_DEGATS.get().floatValue());   // meme si son tireur est mort
            this.discard();
        }
    }

    @Override
    protected void onHitBlock(BlockHitResult resultat) {
        super.onHitBlock(resultat);
        if (!this.level().isClientSide) {
            this.discard();
        }
    }

    @Override
    protected ParticleOptions getTrailParticle() {
        return PENNES[Math.floorMod(this.getId(), PENNES.length)];
    }

    @Override
    protected boolean shouldBurn() {
        return false;
    }

    @Override
    protected float getInertia() {
        return 1.0F;
    }
}
