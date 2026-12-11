// [claude-build] L'anguille des conduites du secteur A (Donjon de la Station) : longue, sombre, aux yeux jaunes (modele :
// atelier/modeles/station/anguille.bbmodel). Elle guette dans les conduites et les filtres, jaillit sur qui nage devant, mord, se replie
// deux secondes, puis revient. Un monstre d'eau : elle ne cherche ses chemins que dans l'eau, n'en sort donc pas, et respire dessous.
package fr.atelier.grappin;

import java.util.EnumSet;

import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.util.Mth;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.ai.attributes.AttributeSupplier;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.ai.control.MoveControl;
import net.minecraft.world.entity.ai.goal.Goal;
import net.minecraft.world.entity.ai.goal.MeleeAttackGoal;
import net.minecraft.world.entity.ai.goal.RandomSwimmingGoal;
import net.minecraft.world.entity.ai.goal.target.HurtByTargetGoal;
import net.minecraft.world.entity.ai.goal.target.NearestAttackableTargetGoal;
import net.minecraft.world.entity.ai.navigation.PathNavigation;
import net.minecraft.world.entity.ai.navigation.WaterBoundPathNavigation;
import net.minecraft.world.entity.monster.Monster;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.pathfinder.PathType;
import net.minecraft.world.phys.Vec3;

public class Anguille extends Monster {
    private int repli;

    public Anguille(EntityType<? extends Monster> type, Level niveau) {
        super(type, niveau);
        this.moveControl = new Nage(this);
        this.setPathfindingMalus(PathType.WATER, 0.0F);
        this.setCanPickUpLoot(false);
    }

    public static AttributeSupplier.Builder attributs() {
        return Monster.createMonsterAttributes().add(Attributes.MAX_HEALTH, AnguilleLogique.VIE).add(Attributes.ATTACK_DAMAGE, AnguilleLogique.DEGATS)
                .add(Attributes.MOVEMENT_SPEED, AnguilleLogique.VITESSE).add(Attributes.FOLLOW_RANGE, 16.0);
    }

    @Override
    protected void registerGoals() {
        this.goalSelector.addGoal(1, new Repli());
        this.goalSelector.addGoal(2, new MeleeAttackGoal(this, 1.3, true) {
            @Override
            public boolean canUse() {
                return repli == 0 && mob.getTarget() != null && mob.getTarget().isInWater() && super.canUse();
            }

            @Override
            public boolean canContinueToUse() {
                return repli == 0 && mob.getTarget() != null && mob.getTarget().isInWater() && super.canContinueToUse();
            }
        });
        this.goalSelector.addGoal(5, new RandomSwimmingGoal(this, 0.6, 40));
        this.targetSelector.addGoal(1, new HurtByTargetGoal(this));
        this.targetSelector.addGoal(2, new NearestAttackableTargetGoal<>(this, Player.class, 10, true, false, p -> p.isInWater()));
    }

    @Override
    protected PathNavigation createNavigation(Level niveau) {
        return new WaterBoundPathNavigation(this, niveau);
    }

    public boolean enRepli() {
        return repli > 0;
    }

    @Override
    public boolean doHurtTarget(Entity cible) {
        boolean touche = super.doHurtTarget(cible);
        if (touche) {
            repli = AnguilleLogique.REPLI_TICKS;
        }
        return touche;
    }

    @Override
    public void aiStep() {
        super.aiStep();
        if (repli > 0) {
            repli--;
        }
    }

    @Override
    public void travel(Vec3 deplacement) {
        if (this.isControlledByLocalInstance() && this.isInWater()) {
            this.moveRelative(0.1F, deplacement);
            this.move(net.minecraft.world.entity.MoverType.SELF, this.getDeltaMovement());
            this.setDeltaMovement(this.getDeltaMovement().scale(0.9));
        } else {
            super.travel(deplacement);
        }
    }

    @Override
    public boolean isPushedByFluid() {
        return false;
    }

    @Override
    public boolean removeWhenFarAway(double distance) {
        return false;
    }

    @Override
    protected SoundEvent getAmbientSound() {
        return isInWater() ? SoundEvents.GUARDIAN_AMBIENT : SoundEvents.GUARDIAN_AMBIENT_LAND;
    }

    @Override
    protected SoundEvent getHurtSound(DamageSource source) {
        return SoundEvents.GUARDIAN_HURT;
    }

    @Override
    protected SoundEvent getDeathSound() {
        return SoundEvents.GUARDIAN_DEATH;
    }

    /** Apres une morsure : file a l'oppose de sa proie, dans l'eau, le temps du repli. */
    private class Repli extends Goal {
        Repli() {
            setFlags(EnumSet.of(Flag.MOVE));
        }

        @Override
        public boolean canUse() {
            return repli > 0 && getTarget() != null;
        }

        @Override
        public void tick() {
            LivingEntity proie = getTarget();
            if (proie == null || getNavigation().isInProgress() && tickCount % 10 != 0) {
                return;
            }
            Vec3 fuite = position().subtract(proie.position()).normalize().scale(6).add(position());
            getNavigation().moveTo(fuite.x, fuite.y, fuite.z, 1.4);
        }
    }

    /** La nage : comme le gardien, tout droit vers le point vise, le corps tourne vers lui et pique ou remonte. */
    private static class Nage extends MoveControl {
        private final Anguille a;

        Nage(Anguille a) {
            super(a);
            this.a = a;
        }

        @Override
        public void tick() {
            if (this.operation == Operation.MOVE_TO && !a.getNavigation().isDone() && a.isInWater()) {
                Vec3 v = new Vec3(wantedX - a.getX(), wantedY - a.getY(), wantedZ - a.getZ());
                double d = v.length();
                if (d < 1.0E-4) {
                    a.setSpeed(0);
                    return;
                }
                v = v.scale(1 / d);
                float lacet = (float) (Mth.atan2(v.z, v.x) * 180.0F / (float) Math.PI) - 90.0F;
                a.setYRot(rotlerp(a.getYRot(), lacet, 90.0F));
                a.yBodyRot = a.getYRot();
                float vitesse = (float) (speedModifier * a.getAttributeValue(Attributes.MOVEMENT_SPEED));
                a.setSpeed(Mth.lerp(0.125F, a.getSpeed(), vitesse));
                a.setDeltaMovement(a.getDeltaMovement().add(0, a.getSpeed() * v.y * 0.1, 0));
                a.setXRot(rotlerp(a.getXRot(), (float) (-Mth.atan2(v.y, Math.sqrt(v.x * v.x + v.z * v.z)) * 180 / Math.PI), 10));
            } else {
                a.setSpeed(0);
                if (!a.isInWater()) {
                    super.tick();
                }
            }
        }
    }
}
