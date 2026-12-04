// [claude-build] Le Seraphin : boss volant du donjon n°3. Un oeil entoure d'ailes qui flotte au-dessus de ses cibles (sans gravite), avec une barre de vie de boss.
// Les attaques sont dans SeraphinAttaques, les chiffres de combat dans SeraphinLogique ; ici : attributs, etat de l'oeil, barre de vie, degats.
// Invoque avec une « Perche » (Tour des Souffles, le Siege) : apres son rayon il s'y tient au lieu de descendre, et seuls les plongeons le blessent.
package fr.atelier.grappin;

import net.minecraft.core.registries.Registries;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.Tag;
import net.minecraft.network.chat.Component;
import net.minecraft.network.syncher.EntityDataAccessor;
import net.minecraft.network.syncher.EntityDataSerializers;
import net.minecraft.network.syncher.SynchedEntityData;
import net.minecraft.resources.ResourceKey;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerBossEvent;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.tags.DamageTypeTags;
import net.minecraft.world.BossEvent;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.ai.attributes.AttributeSupplier;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.ai.goal.target.NearestAttackableTargetGoal;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.entity.monster.Monster;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.damagesource.DamageType;
import net.minecraft.world.damagesource.DamageTypes;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.Vec3;

public class Seraphin extends Monster {
    /** Ses coups : data/donjon/damage_type/seraphin.json. */
    static final ResourceKey<DamageType> DEGATS = ResourceKey.create(Registries.DAMAGE_TYPE,
            ResourceLocation.fromNamespaceAndPath(Grappin.MODID, "seraphin"));
    private static final EntityDataAccessor<Boolean> OEIL_OUVERT = SynchedEntityData.defineId(Seraphin.class, EntityDataSerializers.BOOLEAN);
    private static final EntityDataAccessor<Boolean> DEUXIEME_PHASE = SynchedEntityData.defineId(Seraphin.class, EntityDataSerializers.BOOLEAN);

    private boolean aPortee = false;                  // vrai apres le tir : il descend a hauteur des joueurs pour qu'on le frappe a l'epee (pas sauvegarde)
    private Vec3 perche;                              // le Siege : ou il monte quand son oeil s'ouvre ; null = il se bat comme d'origine
    private double[] arene;                           // {x du centre, z du centre, rayon, plafond} : il n'en sort pas ; null = pas de limite
    private boolean frappe = false;                   // un plongeon vient de le toucher : Combat le lit et reprend son rythme

    private final ServerBossEvent barre = new ServerBossEvent(Component.translatable("entity.donjon.seraphin"),
            BossEvent.BossBarColor.WHITE, BossEvent.BossBarOverlay.NOTCHED_10);

    public Seraphin(EntityType<? extends Seraphin> type, Level level) {
        super(type, level);
        this.setNoGravity(true);
        this.setPersistenceRequired();                       // un boss ne disparait pas tout seul
        this.getAttribute(Attributes.MAX_HEALTH).setBaseValue(Reglages.SERAPHIN_VIE.get());
        this.setHealth(this.getMaxHealth());                 // (la sauvegarde remet la vie reelle au chargement)
        this.xpReward = 0;
    }

    public static AttributeSupplier.Builder attributs() {
        return Monster.createMonsterAttributes()
                .add(Attributes.MAX_HEALTH, 300.0)
                .add(Attributes.KNOCKBACK_RESISTANCE, 1.0)
                .add(Attributes.FLYING_SPEED, 0.6)
                .add(Attributes.FOLLOW_RANGE, 64.0);
    }

    @Override
    protected void registerGoals() {
        this.goalSelector.addGoal(1, new SeraphinAttaques.Orbite(this));
        this.goalSelector.addGoal(2, new SeraphinAttaques.Combat(this));
        this.targetSelector.addGoal(1, new NearestAttackableTargetGoal<>(this, Player.class, 10, false, false, null));   // joueur le plus proche, sans voir ni atteindre (il vole)
    }

    @Override
    protected void defineSynchedData(SynchedEntityData.Builder builder) {
        super.defineSynchedData(builder);
        builder.define(OEIL_OUVERT, false);
        builder.define(DEUXIEME_PHASE, false);
    }

    public boolean oeilOuvert() {
        return this.entityData.get(OEIL_OUVERT);
    }

    public void setOeilOuvert(boolean ouvert) {
        this.entityData.set(OEIL_OUVERT, ouvert);
    }

    public boolean aPortee() {
        return aPortee;
    }

    public void setAPortee(boolean valeur) {
        this.aPortee = valeur;
    }

    public Vec3 perche() {
        return perche;
    }

    /** Vrai une fois apres chaque plongeon qui l'a touche. */
    public boolean consommerPlongeon() {
        boolean f = frappe;
        frappe = false;
        return f;
    }

    @Override
    public void addAdditionalSaveData(CompoundTag donnees) {
        super.addAdditionalSaveData(donnees);
        if (perche != null) {
            donnees.put("Perche", this.newDoubleList(perche.x, perche.y, perche.z));
        }
        if (arene != null) {
            donnees.put("Arene", this.newDoubleList(arene));
        }
    }

    @Override
    public void readAdditionalSaveData(CompoundTag donnees) {
        super.readAdditionalSaveData(donnees);
        this.setNoGravity(true);       // /summon relit NoGravity dans les donnees (faux s'il manque) : sans cela il tombe
        ListTag liste = donnees.getList("Perche", Tag.TAG_DOUBLE);
        this.perche = liste.size() == 3 ? new Vec3(liste.getDouble(0), liste.getDouble(1), liste.getDouble(2)) : null;
        ListTag a = donnees.getList("Arene", Tag.TAG_DOUBLE);
        this.arene = a.size() == 4 ? new double[] {a.getDouble(0), a.getDouble(1), a.getDouble(2), a.getDouble(3)} : null;
    }

    /** Ramene son prochain pas dans l'arene, quel que soit le deplacement choisi ; deja dehors, il revient a sa vitesse de vol. */
    private void resterDansLArene() {
        Vec3 ici = position(), suivant = ici.add(getDeltaMovement());
        double[] b = SeraphinLogique.dansLArene(suivant.x, suivant.y, suivant.z, arene[0], arene[1], arene[2], arene[3]);
        if (b[0] != suivant.x || b[1] != suivant.y || b[2] != suivant.z) {
            Vec3 v = new Vec3(b[0] - ici.x, b[1] - ici.y, b[2] - ici.z);
            double max = getAttributeValue(Attributes.FLYING_SPEED) * 1.3;
            setDeltaMovement(v.length() > max ? v.normalize().scale(max) : v);
        }
    }

    /** Vrai des que la phase 2 a commence (donnee synchronisee : le rendu s'en sert pour changer d'aspect). */
    public boolean deuxiemePhase() {
        return this.entityData.get(DEUXIEME_PHASE);
    }

    /** 1 ou 2 : voir SeraphinLogique.phase. */
    public int phase() {
        return SeraphinLogique.phase(this.getHealth(), this.getMaxHealth());
    }

    /** Dans les mondes de donjon (Paisible) un monstre n'attaque normalement pas les joueurs : le boss, lui, combat a toutes les difficultes. */
    @Override
    public boolean canAttack(net.minecraft.world.entity.LivingEntity cible) {
        return cible.canBeSeenAsEnemy();
    }

    /** Un type a lui, sans cause : l'armure compte, et aucune difficulte ne les change (ceux d'un monstre tombent a zero en Paisible). */
    public DamageSource sourceDegats() {
        return this.damageSources().source(DEGATS);
    }

    /** Un monstre invoque par /summon perd son drapeau « persistant » (Mob le relit depuis ses donnees) : sans cela il disparait tout seul, inactif ou loin des joueurs. */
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
    public boolean hurt(DamageSource source, float amount) {
        if (perche != null && !source.is(DamageTypeTags.BYPASSES_INVULNERABILITY)) {      // /kill et le vide passent toujours
            return blesseAuSiege(source);
        }
        return super.hurt(source, (float) (amount * SeraphinLogique.facteurDegats(oeilOuvert(), Reglages.AILES_FERMEES.get())));
    }

    /** Le Siege : un plongeon retire une part fixe et referme l'oeil ; tout le reste (fleches, coups au sol, second coup) rebondit. */
    private boolean blesseAuSiege(DamageSource source) {
        Entity direct = source.getDirectEntity();
        float degats = SeraphinLogique.degatsSiege(source.is(DamageTypes.PLAYER_ATTACK) && direct instanceof Player,
                direct != null && !direct.onGround(), oeilOuvert(), getMaxHealth(), Reglages.PLONGEONS.get());
        if (degats <= 0 || !super.hurt(source, degats)) {
            if (direct != null) {
                this.playSound(SoundEvents.SHIELD_BLOCK, 1.5F, 0.7F);
            }
            return false;
        }
        setOeilOuvert(false);
        frappe = true;
        this.playSound(SoundEvents.PLAYER_ATTACK_CRIT, 4.0F, 0.6F);
        return true;
    }

    /** Fonctions executees a la mort du boss : un monde (datapack) les declare dans le tag donjon:seraphin_mort, comme le donjon n°3 pour ouvrir sa sortie. */
    private static final net.minecraft.resources.ResourceLocation TAG_MORT = net.minecraft.resources.ResourceLocation.fromNamespaceAndPath(Grappin.MODID, "seraphin_mort");

    @Override
    public void die(DamageSource source) {
        super.die(source);
        if (this.level() instanceof net.minecraft.server.level.ServerLevel niveau) {
            var serveur = niveau.getServer();
            var origine = serveur.createCommandSourceStack().withLevel(niveau).withPosition(this.position()).withSuppressedOutput();
            for (var fonction : serveur.getFunctions().getTag(TAG_MORT)) {
                serveur.getFunctions().execute(fonction, origine);
            }
        }
    }

    @Override
    protected void customServerAiStep() {
        super.customServerAiStep();
        if (arene != null) {                                 // apres les deplacements choisis par ses goals, avant qu'il bouge
            resterDansLArene();
        }
        if (this.tickCount % 40 == 0 && this.getTarget() != null) {           // avec plusieurs joueurs : il passe sur un joueur nettement plus proche que sa cible
            Player proche = this.level().getNearestPlayer(this.getX(), this.getY(), this.getZ(), 64.0, e -> e instanceof Player p && p.isAlive() && !p.isCreative() && !p.isSpectator());
            if (proche != null && proche != this.getTarget() && proche.distanceToSqr(this) < this.getTarget().distanceToSqr(this) * 0.64) {
                this.setTarget(proche);
            }
        }
        this.barre.setProgress(this.getHealth() / this.getMaxHealth());
        if (phase() == 2 && !deuxiemePhase()) {
            this.entityData.set(DEUXIEME_PHASE, true);
            this.barre.setColor(BossEvent.BossBarColor.RED);
            if (this.tickCount > 20 && this.level() instanceof net.minecraft.server.level.ServerLevel niveau) {      // annonce, sauf au chargement d'un boss deja blesse
                this.playSound(net.minecraft.sounds.SoundEvents.ENDER_DRAGON_GROWL, 6.0F, 0.8F);
                niveau.sendParticles(net.minecraft.core.particles.ParticleTypes.EXPLOSION_EMITTER, getX(), getY() + 1.5, getZ(), 1, 0, 0, 0, 0);
                for (ServerPlayer j : niveau.getPlayers(p -> p.distanceToSqr(this) < 80 * 80)) {
                    j.displayClientMessage(Component.translatable("entity.donjon.seraphin.phase2"), true);
                }
            }
        }
    }

    @Override
    public void startSeenByPlayer(ServerPlayer joueur) {
        super.startSeenByPlayer(joueur);
        this.barre.addPlayer(joueur);
    }

    @Override
    public void stopSeenByPlayer(ServerPlayer joueur) {
        super.stopSeenByPlayer(joueur);
        this.barre.removePlayer(joueur);
    }

    @Override
    public void remove(Entity.RemovalReason raison) {
        this.barre.removeAllPlayers();                       // jamais de barre fantome quand le boss meurt ou est supprime
        super.remove(raison);
    }

    @Override
    public net.minecraft.world.phys.AABB getBoundingBoxForCulling() {
        return super.getBoundingBoxForCulling().inflate(4.0);          // les ailes depassent largement la boite de 3 x 3 blocs
    }

    @Override
    public boolean causeFallDamage(float distance, float multiplicateur, DamageSource source) {
        return false;
    }
}
