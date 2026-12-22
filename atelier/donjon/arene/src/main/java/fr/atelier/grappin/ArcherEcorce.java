// [claude-build] L'archer d'ecorce du Donjon Suspendu : un squelette (meme combat, meme IA, memes attributs) a l'apparence du donjon
// (modele : atelier/modeles/donjon/archer_ecorce.bbmodel, l'arc de racine est dans le modele). Il garde un arc en main, invisible, sans
// lequel le squelette ne tire pas, et qui ne tombe jamais ; il ne brule pas au soleil et ne devient pas vagabond dans la neige poudreuse.
package fr.atelier.grappin;

import net.minecraft.sounds.SoundEvent;
import net.minecraft.world.damagesource.DamageSource;
import javax.annotation.Nullable;

import net.minecraft.world.DifficultyInstance;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.MobSpawnType;
import net.minecraft.world.entity.SpawnGroupData;
import net.minecraft.world.entity.ai.attributes.AttributeSupplier;
import net.minecraft.world.entity.monster.AbstractSkeleton;
import net.minecraft.world.entity.monster.Skeleton;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.ServerLevelAccessor;

public class ArcherEcorce extends Skeleton {
    public ArcherEcorce(EntityType<? extends Skeleton> type, Level niveau) {
        super(type, niveau);
        // Des la creation : le donjon l'invoque avec des donnees ({Tags:[...]}), et /summon saute alors finalizeSpawn. Un arc deja
        // sauvegarde (HandItems) remplace celui-ci au chargement.
        setItemSlot(EquipmentSlot.MAINHAND, new ItemStack(Items.BOW));
        setDropChance(EquipmentSlot.MAINHAND, 0.0F);
    }

    public static AttributeSupplier.Builder attributs() {
        return AbstractSkeleton.createAttributes();
    }

    @Override
    public SpawnGroupData finalizeSpawn(ServerLevelAccessor niveau, DifficultyInstance difficulte, MobSpawnType raison,
                                        @Nullable SpawnGroupData donnees) {
        SpawnGroupData resultat = super.finalizeSpawn(niveau, difficulte, raison, donnees);
        if (!getMainHandItem().is(Items.BOW)) {
            setItemSlot(EquipmentSlot.MAINHAND, new ItemStack(Items.BOW));
            reassessWeaponGoal();
        }
        setDropChance(EquipmentSlot.MAINHAND, 0.0F);
        return resultat;
    }

    /** Pour les GameTests : la chance que l'arc tombe a la mort (toujours 0). */
    float chanceArcTombe() {
        return getEquipmentDropChance(EquipmentSlot.MAINHAND);
    }

    @Override
    protected boolean isSunBurnTick() {
        return false;
    }

    @Override
    public boolean isFreezeConverting() {
        return false;
    }

    // Ses propres bruitages (BruitagesRacines), plus ceux du squelette vanilla.
    @Override
    protected SoundEvent getAmbientSound() {
        return BruitagesRacines.ARCHER_CLIQUETTE.get();
    }

    @Override
    protected SoundEvent getHurtSound(DamageSource source) {
        return BruitagesRacines.ARCHER_TOUCHE.get();
    }

    @Override
    protected SoundEvent getDeathSound() {
        return BruitagesRacines.ARCHER_MORT.get();
    }

    @Override
    protected SoundEvent getStepSound() {
        return BruitagesRacines.ARCHER_PAS.get();
    }
}
