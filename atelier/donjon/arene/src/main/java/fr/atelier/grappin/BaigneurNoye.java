// [claude-build] Le baigneur noye du Hall des Bassins (Donjon de la Station) : un ancien nageur au bonnet et aux lunettes, la peau gonflee
// d'eau (modele : atelier/modeles/station/baigneur_noye.bbmodel). Un zombie (meme IA) qui reste lui-meme : jamais bebe ni jockey, pas de
// renforts ni d'objet en main, ne brule pas au soleil, ne se change pas en noye. Plus solide, il agrippe : son coup ralentit un instant.
package fr.atelier.grappin;

import javax.annotation.Nullable;

import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.util.RandomSource;
import net.minecraft.world.DifficultyInstance;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.MobSpawnType;
import net.minecraft.world.entity.SpawnGroupData;
import net.minecraft.world.entity.ai.attributes.AttributeInstance;
import net.minecraft.world.entity.ai.attributes.AttributeSupplier;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.monster.Zombie;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.ServerLevelAccessor;

public class BaigneurNoye extends Zombie {
    public BaigneurNoye(EntityType<? extends Zombie> type, Level niveau) {
        super(type, niveau);
    }

    public static AttributeSupplier.Builder attributs() {
        return Zombie.createAttributes().add(Attributes.SPAWN_REINFORCEMENTS_CHANCE, 0.0)
                .add(Attributes.MAX_HEALTH, BaigneurNoyeLogique.VIE).add(Attributes.ATTACK_DAMAGE, BaigneurNoyeLogique.DEGATS);
    }

    @Override
    public SpawnGroupData finalizeSpawn(ServerLevelAccessor niveau, DifficultyInstance difficulte, MobSpawnType raison,
                                        @Nullable SpawnGroupData donnees) {
        SpawnGroupData resultat = super.finalizeSpawn(niveau, difficulte, raison, new Zombie.ZombieGroupData(false, false));
        sansRenforts();
        setCanPickUpLoot(false);
        return resultat;
    }

    @Override
    protected void populateDefaultEquipmentSlots(RandomSource alea, DifficultyInstance difficulte) {
    }

    @Override
    protected void randomizeReinforcementsChance() {
        sansRenforts();
    }

    private void sansRenforts() {
        AttributeInstance renforts = getAttribute(Attributes.SPAWN_REINFORCEMENTS_CHANCE);
        if (renforts != null) {
            renforts.removeModifiers();
            renforts.setBaseValue(0.0);
        }
    }

    @Override
    public boolean doHurtTarget(Entity cible) {
        boolean touche = super.doHurtTarget(cible);
        if (touche && cible instanceof LivingEntity vivant) {
            vivant.addEffect(new MobEffectInstance(MobEffects.MOVEMENT_SLOWDOWN, BaigneurNoyeLogique.RALENTI_TICKS,
                    BaigneurNoyeLogique.RALENTI_AMPLIFICATEUR), this);
        }
        return touche;
    }

    @Override
    public void setBaby(boolean bebe) {
        super.setBaby(false);
    }

    @Override
    public boolean isBaby() {
        return false;
    }

    @Override
    protected boolean isSunSensitive() {
        return false;
    }

    @Override
    protected boolean convertsInWater() {
        return false;
    }

    @Override
    protected SoundEvent getAmbientSound() {
        return SoundEvents.DROWNED_AMBIENT;
    }

    @Override
    protected SoundEvent getHurtSound(DamageSource source) {
        return SoundEvents.DROWNED_HURT;
    }

    @Override
    protected SoundEvent getDeathSound() {
        return SoundEvents.DROWNED_DEATH;
    }

    @Override
    protected SoundEvent getStepSound() {
        return SoundEvents.DROWNED_STEP;
    }
}
