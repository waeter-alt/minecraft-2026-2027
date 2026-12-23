// [claude-build] Le Precepteur : boss du donjon TUTO. Un automate de pierre blonde aux bras de cuivre, les jambes prises dans les racines, une
// voile d'azur au dos et trois yeux, un par lecon (modele : art/donjon_tuto/precepteur.bbmodel). Les regles sont dans PrecepteurLogique.
// Il ne marche pas : il se tient a son poste, un par phase, que le datapack lui donne a l'invocation : Postes:[x,y,z, x,y,z, x,y,z]
// (le sommet du pilier, le fond du puits, le ciel au-dessus des courants). Endormi:1b le tient immobile et invulnerable (sa presentation) ;
// le datapack le reveille par data merge. Il ecrit sa phase (Phase) : le datapack la lit pour lever les courants. A sa mort, l'etiquette de
// fonctions donjon:precepteur_mort est appelee.
package fr.atelier.grappin;

import java.util.ArrayList;
import java.util.List;

import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.Tag;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerBossEvent;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.util.Mth;
import net.minecraft.world.BossEvent;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.AnimationState;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.ai.attributes.AttributeSupplier;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.monster.Monster;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.entity.projectile.EvokerFangs;
import net.minecraft.world.entity.projectile.windcharge.WindCharge;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.Vec3;

public class Precepteur extends Monster {
    static final byte EV_FRAPPE = 93, EV_LANCE = 94, EV_REVEIL = 95;
    private static final ResourceLocation TAG_MORT = ResourceLocation.fromNamespaceAndPath(Grappin.MODID, "precepteur_mort");

    final AnimationState repos = new AnimationState();
    final AnimationState frappe = new AnimationState();
    final AnimationState lance = new AnimationState();
    final AnimationState reveil = new AnimationState();

    private final List<Vec3> postes = new ArrayList<>();
    private int phase = 1;
    private boolean endormi = false;
    private int minuteur = 40;

    private final ServerBossEvent barre = new ServerBossEvent(Component.translatable("entity.donjon.precepteur"),
            BossEvent.BossBarColor.GREEN, BossEvent.BossBarOverlay.NOTCHED_12);

    public Precepteur(EntityType<? extends Monster> type, Level niveau) {
        super(type, niveau);
        this.setNoGravity(true);
        this.setPersistenceRequired();
        this.setCanPickUpLoot(false);
    }

    public static AttributeSupplier.Builder attributs() {
        return Monster.createMonsterAttributes().add(Attributes.MAX_HEALTH, PrecepteurLogique.VIE)
                .add(Attributes.ATTACK_DAMAGE, 6.0).add(Attributes.ARMOR, PrecepteurLogique.ARMURE)
                .add(Attributes.KNOCKBACK_RESISTANCE, 1.0).add(Attributes.MOVEMENT_SPEED, 0.0).add(Attributes.FOLLOW_RANGE, 40.0);
    }

    @Override
    protected void registerGoals() {
        // aucun : il ne marche pas, il se tient a son poste et attaque depuis la (tick)
    }

    public int phase() {
        return phase;
    }

    public boolean endormi() {
        return endormi;
    }

    @Override
    public boolean hurt(DamageSource source, float degats) {
        if (this.level().isClientSide || source.is(net.minecraft.tags.DamageTypeTags.BYPASSES_INVULNERABILITY)) {
            return super.hurt(source, degats);
        }
        if (endormi) {
            return false;
        }
        Entity auteur = source.getEntity();
        if (!(auteur instanceof LivingEntity vivant)) {
            return false;                                     // ni chute, ni feu, ni noyade : seuls les coups des joueurs comptent
        }
        boolean dePres = source.getDirectEntity() == auteur;
        if (!PrecepteurLogique.blesse(phase, vivant.isInWater(), vivant.onGround(), dePres)) {
            this.playSound(SoundEvents.ANVIL_LAND, 0.6F, 1.6F);
            return false;
        }
        float vrais = (float) PrecepteurLogique.borner(this.getHealth(), degats, this.getMaxHealth());
        if (vrais <= 0) {
            return false;
        }
        double plancher = PrecepteurLogique.plancher(phase, this.getMaxHealth());
        boolean touche = super.hurt(source, vrais);
        if (touche && this.isAlive() && plancher > 0 && this.getHealth() < plancher + 0.01) {
            this.setHealth((float) plancher);                 // un reste d'arrondi ne doit pas laisser la phase a un cheveu de sa fin
        }
        if (touche && this.isAlive()) {
            int nouvelle = PrecepteurLogique.phase(this.getHealth() - 0.001, this.getMaxHealth());
            if (nouvelle != phase) {
                changerDePhase(nouvelle);
            }
        }
        return touche;
    }

    void changerDePhase(int nouvelle) {
        phase = nouvelle;
        minuteur = 60;
        barre.setColor(nouvelle == 1 ? BossEvent.BossBarColor.GREEN : nouvelle == 2 ? BossEvent.BossBarColor.YELLOW : BossEvent.BossBarColor.BLUE);
        Vec3 p = poste();
        if (this.level() instanceof ServerLevel niveau) {
            niveau.sendParticles(ParticleTypes.CLOUD, getX(), getY() + 2, getZ(), 40, 0.8, 1.5, 0.8, 0.05);
            if (p != null) {
                niveau.sendParticles(ParticleTypes.CLOUD, p.x, p.y + 2, p.z, 40, 0.8, 1.5, 0.8, 0.05);
            }
        }
        if (p != null) {
            this.teleportTo(p.x, p.y, p.z);
        }
        this.level().broadcastEntityEvent(this, EV_LANCE);
        this.playSound(SoundEvents.WARDEN_SONIC_CHARGE, 3.0F, 0.7F);
    }

    /** Le poste de la phase en cours ; null s'il n'en a pas (invoque sans Postes). */
    Vec3 poste() {
        return phase - 1 < postes.size() ? postes.get(phase - 1) : null;
    }

    @Override
    public void tick() {
        super.tick();
        if (this.level().isClientSide) {
            repos.startIfStopped(this.tickCount);
            return;
        }
        Vec3 p = poste();
        if (p != null) {
            this.setPos(p.x, p.y, p.z);
        }
        this.setDeltaMovement(Vec3.ZERO);
        this.fallDistance = 0;
        if (this.isInWater()) {
            this.setAirSupply(this.getMaxAirSupply());
        }
        if (endormi) {
            return;
        }
        Player cible = this.level().getNearestPlayer(this, PrecepteurLogique.PORTEE_ATTAQUES);
        if (cible != null && !canAttack(cible)) {
            cible = null;
        }
        if (cible != null) {
            double dx = cible.getX() - getX(), dz = cible.getZ() - getZ();
            float lacet = (float) (Mth.atan2(dz, dx) * (180F / Math.PI)) - 90F;
            this.setYRot(lacet);
            this.yBodyRot = lacet;
            this.yHeadRot = lacet;
        }
        barre.setProgress(this.getHealth() / this.getMaxHealth());
        if (--minuteur > 0 || cible == null) {
            return;
        }
        switch (phase) {
            case 1 -> {
                minuteur = PrecepteurLogique.CADENCE_RACINES;
                racines();
            }
            case 2 -> {
                minuteur = PrecepteurLogique.CADENCE_REMOUS;
                remous();
            }
            default -> {
                minuteur = PrecepteurLogique.CADENCE_RAFALE;
                rafale(cible);
            }
        }
    }

    /** Racines : des crocs sortent du sol sous chaque joueur au sol de l'arene (ils voient les crocs pointer avant la morsure). */
    private void racines() {
        this.level().broadcastEntityEvent(this, EV_FRAPPE);
        this.playSound(SoundEvents.EVOKER_PREPARE_ATTACK, 2.0F, 0.6F);
        for (Player j : joueursVises()) {
            if (!j.onGround()) {
                continue;
            }
            for (int k = 0; k < 3; k++) {
                double a = k * Math.PI * 2 / 3 + this.getRandom().nextDouble();
                EvokerFangs croc = new EvokerFangs(this.level(), j.getX() + Math.cos(a) * 0.9, j.getY(), j.getZ() + Math.sin(a) * 0.9,
                        (float) a, 14 + k * 3, this);
                this.level().addFreshEntity(croc);
            }
        }
    }

    /** Eaux : un remous qui repousse et blesse les nageurs proches. */
    private void remous() {
        if (!(this.level() instanceof ServerLevel niveau)) {
            return;
        }
        this.level().broadcastEntityEvent(this, EV_FRAPPE);
        niveau.sendParticles(ParticleTypes.BUBBLE_COLUMN_UP, getX(), getY() + 1, getZ(), 60, 2.0, 1.5, 2.0, 0.15);
        this.playSound(SoundEvents.BUBBLE_COLUMN_WHIRLPOOL_INSIDE, 3.0F, 0.6F);
        for (Player j : joueursVises()) {
            if (j.isInWater() && j.distanceTo(this) < PrecepteurLogique.PORTEE_REMOUS) {
                j.hurt(this.damageSources().mobAttack(this), (float) PrecepteurLogique.DEGATS_REMOUS);
                Vec3 loin = j.position().subtract(this.position()).multiply(1, 0, 1).normalize().scale(0.9).add(0, 0.4, 0);
                j.push(loin.x, loin.y, loin.z);
                j.hurtMarked = true;
            }
        }
    }

    /** Vents : une rafale (charge de vent) vers le joueur le plus proche. */
    private void rafale(Player cible) {
        this.level().broadcastEntityEvent(this, EV_LANCE);
        Vec3 depart = this.position().add(0, 2.5, 0);
        Vec3 vers = cible.getEyePosition().subtract(depart).normalize();
        WindCharge charge = new WindCharge(this.level(), depart.x + vers.x * 1.5, depart.y + vers.y * 1.5, depart.z + vers.z * 1.5, vers);
        charge.setOwner(this);
        charge.shoot(vers.x, vers.y, vers.z, 1.2F, 2.0F);
        this.level().addFreshEntity(charge);
        this.playSound(SoundEvents.BREEZE_SHOOT, 2.0F, 0.7F);
    }

    private List<Player> joueursVises() {
        return this.level().getEntitiesOfClass(Player.class, this.getBoundingBox().inflate(PrecepteurLogique.PORTEE_ATTAQUES), this::canAttack);
    }

    @Override
    public boolean canAttack(LivingEntity cible) {
        return cible.canBeSeenAsEnemy()
                && !(cible instanceof Player joueur && (joueur.isCreative() || joueur.isSpectator() || joueur.getTags().contains(Mannequin.CINE)));
    }

    @Override
    public void die(DamageSource source) {
        super.die(source);
        if (this.level() instanceof ServerLevel niveau) {
            var serveur = niveau.getServer();
            var origine = serveur.createCommandSourceStack().withLevel(niveau).withPosition(this.position()).withSuppressedOutput();
            for (var fonction : serveur.getFunctions().getTag(TAG_MORT)) {
                serveur.getFunctions().execute(fonction, origine);
            }
        }
    }

    @Override
    public boolean isPushable() {
        return false;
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
        switch (id) {
            case EV_FRAPPE -> frappe.start(this.tickCount);
            case EV_LANCE -> lance.start(this.tickCount);
            case EV_REVEIL -> reveil.start(this.tickCount);
            default -> super.handleEntityEvent(id);
        }
    }

    // ------------------------------------------------------------------ barre de boss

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
        for (Vec3 p : postes) {
            liste.addAll(this.newDoubleList(p.x, p.y, p.z));
        }
        donnees.put("Postes", liste);
        donnees.putInt("Phase", phase);
        donnees.putBoolean("Endormi", endormi);
    }

    @Override
    public void readAdditionalSaveData(CompoundTag donnees) {
        super.readAdditionalSaveData(donnees);
        postes.clear();
        ListTag liste = donnees.getList("Postes", Tag.TAG_DOUBLE);
        for (int i = 0; i + 2 < liste.size(); i += 3) {
            postes.add(new Vec3(liste.getDouble(i), liste.getDouble(i + 1), liste.getDouble(i + 2)));
        }
        if (donnees.contains("Phase")) {
            phase = Mth.clamp(donnees.getInt("Phase"), 1, 3);
        }
        boolean etaitEndormi = endormi;
        endormi = donnees.getBoolean("Endormi");
        if (etaitEndormi && !endormi && !this.level().isClientSide) {
            this.level().broadcastEntityEvent(this, EV_REVEIL);
            this.playSound(SoundEvents.WARDEN_ROAR, 3.0F, 1.2F);
            minuteur = 40;
        }
        this.setNoGravity(true);
        if (this.hasCustomName()) {
            barre.setName(this.getDisplayName());
        }
        barre.setColor(phase == 1 ? BossEvent.BossBarColor.GREEN : phase == 2 ? BossEvent.BossBarColor.YELLOW : BossEvent.BossBarColor.BLUE);
    }

    @Override
    protected SoundEvent getAmbientSound() {
        return SoundEvents.IRON_GOLEM_STEP;
    }

    @Override
    protected SoundEvent getHurtSound(DamageSource source) {
        return SoundEvents.IRON_GOLEM_HURT;
    }

    @Override
    protected SoundEvent getDeathSound() {
        return SoundEvents.IRON_GOLEM_DEATH;
    }
}
