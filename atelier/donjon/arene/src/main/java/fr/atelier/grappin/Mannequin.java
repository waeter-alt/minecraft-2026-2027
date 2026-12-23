// [claude-build] Le Mannequin d'armes : mini-boss de la Cour d'Armes du donjon TUTO. Un mannequin d'entrainement de paille plante sur un pieu
// ferre (modele : art/donjon_tuto/mannequin_armes.bbmodel), epee de bois et targe ; il sautille et frappe. Les regles sont dans MannequinLogique.
// Invoque par le datapack avec ses refuges : Perches:[x,y,z, x,y,z, ...] (les perchoirs), Fond:[x,y,z] (le fond du bassin), Retour:[x,y,z]
// (ou il revient au sol). Sans refuges il se bat comme un monstre ordinaire. Perche, il tire des traits de paille ; au fond, il fait des remous.
package fr.atelier.grappin;

import java.util.ArrayList;
import java.util.List;

import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.Tag;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerBossEvent;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.world.BossEvent;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.AnimationState;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.ai.attributes.AttributeSupplier;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.ai.goal.LookAtPlayerGoal;
import net.minecraft.world.entity.ai.goal.MeleeAttackGoal;
import net.minecraft.world.entity.ai.goal.RandomLookAroundGoal;
import net.minecraft.world.entity.ai.goal.WaterAvoidingRandomStrollGoal;
import net.minecraft.world.entity.ai.goal.target.HurtByTargetGoal;
import net.minecraft.world.entity.ai.goal.target.NearestAttackableTargetGoal;
import net.minecraft.world.entity.monster.Monster;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.entity.projectile.Arrow;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.Vec3;

public class Mannequin extends Monster {
    static final byte EV_BOND = 92;
    static final String CINE = "cine";

    final AnimationState repos = new AnimationState();
    final AnimationState bond = new AnimationState();

    private final List<Vec3> perches = new ArrayList<>();
    private Vec3 fond;
    private Vec3 retour;
    private int etat = MannequinLogique.SOL;
    private int fuites = 0;
    private int perche = -1;
    private Vec3 poste;
    private double degatsRefuge = 0;
    private int minuteur = 0;

    private final ServerBossEvent barre = new ServerBossEvent(Component.translatable("entity.donjon.mannequin_armes"),
            BossEvent.BossBarColor.YELLOW, BossEvent.BossBarOverlay.NOTCHED_6);

    public Mannequin(EntityType<? extends Monster> type, Level niveau) {
        super(type, niveau);
        this.setCanPickUpLoot(false);
        this.setPersistenceRequired();
    }

    public static AttributeSupplier.Builder attributs() {
        return Monster.createMonsterAttributes().add(Attributes.MAX_HEALTH, MannequinLogique.VIE)
                .add(Attributes.ATTACK_DAMAGE, MannequinLogique.DEGATS).add(Attributes.ATTACK_KNOCKBACK, MannequinLogique.RECUL)
                .add(Attributes.MOVEMENT_SPEED, 0.3).add(Attributes.ARMOR, 2.0).add(Attributes.KNOCKBACK_RESISTANCE, 0.5)
                .add(Attributes.FOLLOW_RANGE, 32.0);
    }

    @Override
    protected void registerGoals() {
        this.goalSelector.addGoal(2, new MeleeAttackGoal(this, 1.2, false));
        this.goalSelector.addGoal(5, new WaterAvoidingRandomStrollGoal(this, 0.8));
        this.goalSelector.addGoal(6, new LookAtPlayerGoal(this, Player.class, 12.0F));
        this.goalSelector.addGoal(7, new RandomLookAroundGoal(this));
        this.targetSelector.addGoal(1, new HurtByTargetGoal(this));
        this.targetSelector.addGoal(2, new NearestAttackableTargetGoal<>(this, Player.class, false));
    }

    public int etat() {
        return etat;
    }

    public int fuites() {
        return fuites;
    }

    @Override
    public boolean hurt(DamageSource source, float degats) {
        if (this.level().isClientSide || this.isInvulnerableTo(source)) {
            return super.hurt(source, degats);
        }
        Entity auteur = source.getEntity();
        if (auteur instanceof LivingEntity vivant && !source.is(net.minecraft.tags.DamageTypeTags.BYPASSES_INVULNERABILITY)) {
            boolean dePres = source.getDirectEntity() == auteur;
            if (!MannequinLogique.blesse(etat, vivant.isInWater(), dePres)) {
                this.playSound(SoundEvents.SHIELD_BLOCK, 1.0F, 1.2F);
                return false;
            }
        }
        float avant = this.getHealth();
        boolean touche = super.hurt(source, degats);
        if (!touche) {
            return false;
        }
        float apres = this.getHealth();
        if (etat == MannequinLogique.SOL) {
            if (MannequinLogique.doitFuir(avant, apres, this.getMaxHealth(), fuites)) {
                fuir();
            }
        } else {
            degatsRefuge += degats;                             // le coup porte, avant son armure : 8 de degats annonces suffisent
            if (degatsRefuge >= MannequinLogique.DEGATS_POUR_REVENIR && apres > 0) {
                revenir();
            }
        }
        return true;
    }

    /** Il bondit vers son refuge (perchoir tire au sort, ou fond du bassin) : nuage de paille au depart et a l'arrivee. */
    void fuir() {
        int refuge = MannequinLogique.refuge(fuites);
        fuites++;
        Vec3 cible = null;
        if (refuge == MannequinLogique.FOND && fond != null) {
            cible = fond;
        } else if (!perches.isEmpty()) {
            refuge = MannequinLogique.PERCHE;
            perche = MannequinLogique.perchoir(perches.size(), perche, this.getRandom().nextDouble());
            cible = perches.get(perche);
        }
        if (cible == null) {
            return;
        }
        if (retour == null) {
            retour = this.position();
        }
        sauter(cible);
        etat = refuge;
        poste = cible;
        degatsRefuge = 0;
        minuteur = 20;
    }

    void revenir() {
        sauter(retour != null ? retour : this.position());
        etat = MannequinLogique.SOL;
        poste = null;
        degatsRefuge = 0;
    }

    private void sauter(Vec3 cible) {
        if (this.level() instanceof ServerLevel niveau) {
            niveau.sendParticles(ParticleTypes.POOF, getX(), getY() + 1.0, getZ(), 20, 0.4, 0.8, 0.4, 0.05);
            niveau.sendParticles(ParticleTypes.POOF, cible.x, cible.y + 1.0, cible.z, 20, 0.4, 0.8, 0.4, 0.05);
        }
        this.level().broadcastEntityEvent(this, EV_BOND);
        this.getNavigation().stop();
        this.setDeltaMovement(Vec3.ZERO);
        this.teleportTo(cible.x, cible.y, cible.z);
        this.playSound(SoundEvents.GOAT_LONG_JUMP, 1.5F, 0.8F);
    }

    @Override
    public void tick() {
        super.tick();
        if (this.level().isClientSide) {
            repos.startIfStopped(this.tickCount);
            return;
        }
        this.setAirSupply(this.getMaxAirSupply());              // il ne se noie pas au fond du bassin
        if (poste == null) {
            return;
        }
        this.setDeltaMovement(Vec3.ZERO);                       // dans son refuge il ne bouge plus : ni marche, ni chute, ni courant
        this.setPos(poste.x, poste.y, poste.z);
        this.getNavigation().stop();
        this.fallDistance = 0;
        LivingEntity cible = this.getTarget();
        if (cible != null) {
            this.getLookControl().setLookAt(cible, 30.0F, 30.0F);
        }
        if (--minuteur > 0) {
            return;
        }
        if (etat == MannequinLogique.PERCHE) {
            minuteur = MannequinLogique.CADENCE_TIR;
            if (cible != null && canAttack(cible) && this.distanceTo(cible) < 32) {
                tirer(cible);
            }
        } else if (etat == MannequinLogique.FOND) {
            minuteur = MannequinLogique.CADENCE_REMOUS;
            remous();
        }
    }

    private void tirer(LivingEntity cible) {
        Arrow trait = new Arrow(this.level(), this, new net.minecraft.world.item.ItemStack(net.minecraft.world.item.Items.ARROW), null);
        trait.pickup = net.minecraft.world.entity.projectile.AbstractArrow.Pickup.DISALLOWED;
        trait.setBaseDamage(1.5);
        double dx = cible.getX() - this.getX();
        double dy = cible.getY(0.4) - trait.getY();
        double dz = cible.getZ() - this.getZ();
        trait.shoot(dx, dy + Math.sqrt(dx * dx + dz * dz) * 0.15, dz, 1.4F, 4.0F);
        this.level().addFreshEntity(trait);
        this.playSound(SoundEvents.SKELETON_SHOOT, 1.0F, 1.4F);
        this.swing(net.minecraft.world.InteractionHand.MAIN_HAND);
    }

    /** Au fond du bassin : un remous qui repousse et blesse les nageurs proches. */
    private void remous() {
        if (!(this.level() instanceof ServerLevel niveau)) {
            return;
        }
        niveau.sendParticles(ParticleTypes.BUBBLE_COLUMN_UP, getX(), getY() + 1, getZ(), 40, 1.5, 1.0, 1.5, 0.1);
        this.playSound(SoundEvents.BUBBLE_COLUMN_WHIRLPOOL_INSIDE, 2.0F, 0.8F);
        for (Player joueur : niveau.getEntitiesOfClass(Player.class, this.getBoundingBox().inflate(MannequinLogique.PORTEE_REMOUS))) {
            if (canAttack(joueur) && joueur.isInWater()) {
                joueur.hurt(this.damageSources().mobAttack(this), (float) MannequinLogique.DEGATS_REMOUS);
                Vec3 loin = joueur.position().subtract(this.position()).multiply(1, 0, 1).normalize().scale(0.8).add(0, 0.5, 0);
                joueur.push(loin.x, loin.y, loin.z);
                joueur.hurtMarked = true;
            }
        }
    }

    @Override
    public boolean doHurtTarget(Entity cible) {
        boolean touche = super.doHurtTarget(cible);
        if (touche) {
            this.playSound(SoundEvents.PLAYER_ATTACK_SWEEP, 1.0F, 0.8F);
        }
        return touche;
    }

    @Override
    public boolean canAttack(LivingEntity cible) {
        return super.canAttack(cible)
                && !(cible instanceof Player joueur && (joueur.isCreative() || joueur.isSpectator() || joueur.getTags().contains(CINE)));
    }

    @Override
    public boolean causeFallDamage(float distance, float multiplicateur, DamageSource source) {
        return false;
    }

    @Override
    public boolean removeWhenFarAway(double distanceCarree) {
        return false;
    }

    @Override
    public boolean requiresCustomPersistence() {
        return true;
    }

    @Override
    public boolean shouldDespawnInPeaceful() {
        return false;
    }

    @Override
    public void handleEntityEvent(byte id) {
        if (id == EV_BOND) {
            bond.start(this.tickCount);
        } else {
            super.handleEntityEvent(id);
        }
    }

    // ------------------------------------------------------------------ barre de boss

    @Override
    protected void customServerAiStep() {
        super.customServerAiStep();
        barre.setProgress(this.getHealth() / this.getMaxHealth());
    }

    @Override
    public void startSeenByPlayer(ServerPlayer joueur) {
        super.startSeenByPlayer(joueur);
        barre.addPlayer(joueur);
    }

    @Override
    public void stopSeenByPlayer(ServerPlayer joueur) {
        super.stopSeenByPlayer(joueur);
        barre.removePlayer(joueur);
    }

    @Override
    public void setCustomName(Component nom) {
        super.setCustomName(nom);
        barre.setName(this.getDisplayName());
    }

    // ------------------------------------------------------------------ sauvegarde

    @Override
    public void addAdditionalSaveData(CompoundTag donnees) {
        super.addAdditionalSaveData(donnees);
        ListTag liste = new ListTag();
        for (Vec3 p : perches) {
            liste.addAll(this.newDoubleList(p.x, p.y, p.z));
        }
        donnees.put("Perches", liste);
        if (fond != null) {
            donnees.put("Fond", this.newDoubleList(fond.x, fond.y, fond.z));
        }
        if (retour != null) {
            donnees.put("Retour", this.newDoubleList(retour.x, retour.y, retour.z));
        }
        donnees.putInt("Etat", etat);
        donnees.putInt("Fuites", fuites);
        donnees.putInt("Perchoir", perche);
        donnees.putDouble("DegatsRefuge", degatsRefuge);
    }

    @Override
    public void readAdditionalSaveData(CompoundTag donnees) {
        super.readAdditionalSaveData(donnees);
        perches.clear();
        ListTag liste = donnees.getList("Perches", Tag.TAG_DOUBLE);
        for (int i = 0; i + 2 < liste.size(); i += 3) {
            perches.add(new Vec3(liste.getDouble(i), liste.getDouble(i + 1), liste.getDouble(i + 2)));
        }
        fond = point(donnees, "Fond");
        retour = point(donnees, "Retour");
        etat = donnees.getInt("Etat");
        fuites = donnees.getInt("Fuites");
        perche = donnees.contains("Perchoir") ? donnees.getInt("Perchoir") : -1;
        degatsRefuge = donnees.getDouble("DegatsRefuge");
        poste = etat == MannequinLogique.FOND ? fond : etat == MannequinLogique.PERCHE && perche >= 0 && perche < perches.size() ? perches.get(perche) : null;
        if (poste == null) {
            etat = MannequinLogique.SOL;
        }
        if (this.hasCustomName()) {
            barre.setName(this.getDisplayName());
        }
    }

    static Vec3 point(CompoundTag donnees, String cle) {
        ListTag l = donnees.getList(cle, Tag.TAG_DOUBLE);
        return l.size() == 3 ? new Vec3(l.getDouble(0), l.getDouble(1), l.getDouble(2)) : null;
    }

    @Override
    protected SoundEvent getAmbientSound() {
        return SoundEvents.ARMOR_STAND_HIT;
    }

    @Override
    protected SoundEvent getHurtSound(DamageSource source) {
        return SoundEvents.ARMOR_STAND_BREAK;
    }

    @Override
    protected SoundEvent getDeathSound() {
        return SoundEvents.ARMOR_STAND_FALL;
    }
}
