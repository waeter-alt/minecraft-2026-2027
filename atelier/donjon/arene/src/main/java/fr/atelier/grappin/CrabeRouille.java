// [claude-build] Le crabe de rouille de la halle haute (secteur B du Donjon de la Station) : gros comme un chien, couvert de rouille et de
// vert-de-gris (modele : atelier/modeles/station/crabe_rouille.bbmodel). Il court de cote sur les passerelles, pince fort et repousse ;
// sa carapace encaisse les coups de face, son dos non. Ne brule pas, ne ramasse rien, ne tient rien.
package fr.atelier.grappin;

import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.ai.attributes.AttributeSupplier;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.ai.goal.FloatGoal;
import net.minecraft.world.entity.ai.goal.LookAtPlayerGoal;
import net.minecraft.world.entity.ai.goal.MeleeAttackGoal;
import net.minecraft.world.entity.ai.goal.RandomLookAroundGoal;
import net.minecraft.world.entity.ai.goal.WaterAvoidingRandomStrollGoal;
import net.minecraft.world.entity.ai.goal.target.HurtByTargetGoal;
import net.minecraft.world.entity.ai.goal.target.NearestAttackableTargetGoal;
import net.minecraft.world.entity.monster.Monster;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.core.BlockPos;
import net.minecraft.world.phys.Vec3;

public class CrabeRouille extends Monster {
    public CrabeRouille(EntityType<? extends Monster> type, Level niveau) {
        super(type, niveau);
        this.setCanPickUpLoot(false);
    }

    public static AttributeSupplier.Builder attributs() {
        return Monster.createMonsterAttributes().add(Attributes.MAX_HEALTH, CrabeRouilleLogique.VIE)
                .add(Attributes.ATTACK_DAMAGE, CrabeRouilleLogique.DEGATS).add(Attributes.ATTACK_KNOCKBACK, CrabeRouilleLogique.RECUL)
                .add(Attributes.MOVEMENT_SPEED, 0.27).add(Attributes.ARMOR, 4.0).add(Attributes.KNOCKBACK_RESISTANCE, 0.6)
                .add(Attributes.FOLLOW_RANGE, 24.0);
    }

    @Override
    protected void registerGoals() {
        this.goalSelector.addGoal(0, new FloatGoal(this));
        this.goalSelector.addGoal(2, new MeleeAttackGoal(this, 1.2, false));
        this.goalSelector.addGoal(5, new WaterAvoidingRandomStrollGoal(this, 0.8));
        this.goalSelector.addGoal(6, new LookAtPlayerGoal(this, Player.class, 8.0F));
        this.goalSelector.addGoal(7, new RandomLookAroundGoal(this));
        this.targetSelector.addGoal(1, new HurtByTargetGoal(this));
        this.targetSelector.addGoal(2, new NearestAttackableTargetGoal<>(this, Player.class, true));
    }

    /** Le multiplicateur de degats pour un coup venu de `source` (une position du monde). */
    public double facteurDegats(Vec3 source) {
        Vec3 vers = source.subtract(position()).multiply(1, 0, 1);
        if (vers.lengthSqr() < 1.0E-6) {
            return 1.0;
        }
        Vec3 regard = Vec3.directionFromRotation(0, yBodyRot);
        return CrabeRouilleLogique.facteur(regard.dot(vers.normalize()));
    }

    @Override
    public boolean hurt(DamageSource source, float degats) {
        Vec3 d = source.getSourcePosition();
        if (d != null && !source.is(net.minecraft.tags.DamageTypeTags.BYPASSES_ARMOR)) {
            degats *= (float) facteurDegats(d);
        }
        return super.hurt(source, degats);
    }

    @Override
    public boolean removeWhenFarAway(double distance) {
        return false;
    }

    @Override
    protected SoundEvent getAmbientSound() {
        return SoundEvents.ARMADILLO_AMBIENT;
    }

    @Override
    protected SoundEvent getHurtSound(DamageSource source) {
        return SoundEvents.ARMADILLO_HURT;
    }

    @Override
    protected SoundEvent getDeathSound() {
        return SoundEvents.ARMADILLO_DEATH;
    }

    @Override
    protected void playStepSound(BlockPos pos, BlockState bloc) {
        playSound(SoundEvents.ARMADILLO_STEP, 0.15F, 1.3F);
    }
}
