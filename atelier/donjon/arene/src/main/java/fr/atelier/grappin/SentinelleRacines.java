// [claude-build] La sentinelle de racines du Donjon Suspendu : un zombie (meme combat, meme IA, memes attributs) a l'apparence du donjon
// (modele : atelier/modeles/donjon/sentinelle_racines.bbmodel). Elle reste elle-meme : jamais bebe ni jockey, pas de renforts, ne brule
// pas au soleil et ne se noie pas en noye.
package fr.atelier.grappin;

import net.minecraft.sounds.SoundEvent;
import net.minecraft.world.damagesource.DamageSource;
import javax.annotation.Nullable;

import net.minecraft.world.DifficultyInstance;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.MobSpawnType;
import net.minecraft.world.entity.SpawnGroupData;
import net.minecraft.world.entity.ai.attributes.AttributeInstance;
import net.minecraft.world.entity.ai.attributes.AttributeSupplier;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.monster.Zombie;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.ServerLevelAccessor;

public class SentinelleRacines extends Zombie {
    public SentinelleRacines(EntityType<? extends Zombie> type, Level niveau) {
        super(type, niveau);
    }

    public static AttributeSupplier.Builder attributs() {
        return Zombie.createAttributes().add(Attributes.SPAWN_REINFORCEMENTS_CHANCE, 0.0);
    }

    @Override
    public SpawnGroupData finalizeSpawn(ServerLevelAccessor niveau, DifficultyInstance difficulte, MobSpawnType raison,
                                        @Nullable SpawnGroupData donnees) {
        SpawnGroupData resultat = super.finalizeSpawn(niveau, difficulte, raison, new Zombie.ZombieGroupData(false, false));
        sansRenforts();
        return resultat;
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

    // Ses propres bruitages (BruitagesRacines), plus ceux du zombie vanilla.
    @Override
    protected SoundEvent getAmbientSound() {
        return BruitagesRacines.SENTINELLE_GEMIT.get();
    }

    @Override
    protected SoundEvent getHurtSound(DamageSource source) {
        return BruitagesRacines.SENTINELLE_TOUCHEE.get();
    }

    @Override
    protected SoundEvent getDeathSound() {
        return BruitagesRacines.SENTINELLE_MORT.get();
    }

    @Override
    protected SoundEvent getStepSound() {
        return BruitagesRacines.SENTINELLE_PAS.get();
    }
}
