// [claude-build] Le Gardien des Racines : golem d'arbre colossal enfonce dans la lave, au centre de la salle du boss du Temple. Il est fait de plusieurs pieces de collision
// (GolemPiece), une par point faible. Une seule est ouverte a la fois ; le reste du corps ne prend presque pas de degats. Le comportement est dans GolemComportement.
package fr.atelier.grappin;

import java.util.HashMap;
import java.util.Map;

import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.protocol.game.ClientboundGameEventPacket;
import net.minecraft.util.Mth;
import net.minecraft.network.chat.Component;
import net.minecraft.network.syncher.EntityDataAccessor;
import net.minecraft.network.syncher.EntityDataSerializers;
import net.minecraft.network.syncher.SynchedEntityData;
import net.minecraft.server.level.ServerBossEvent;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.tags.DamageTypeTags;
import net.minecraft.world.BossEvent;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.AnimationState;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.ai.attributes.AttributeSupplier;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.ai.goal.target.NearestAttackableTargetGoal;
import net.minecraft.world.entity.monster.Monster;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.entity.projectile.AbstractArrow;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.AABB;
import net.neoforged.neoforge.entity.PartEntity;

public class Golem extends Monster {
    /** Points faibles : nom, direction par rapport a l'avant du golem (degres), distance a son axe, hauteur au-dessus de la surface de la lave (blocs). */
    public static final String[] NOMS_PIECES = {"masque", "plastron", "poing", "dos_g", "dos_d"};
    public static final double[] AZIMUTS = {0, 0, -50, 150, -150};
    /** Le corps est dessine deux fois plus mince (il debordait sur les anneaux de plateformes) : le rendu et les points faibles gardent les memes proportions horizontales. */
    public static final float FACTEUR_LARGEUR = 0.75F;
    public static final double[] RAYONS = {8, 8, 7.5, 8, 8};      // les points faibles sont des bourgeons au bout de branches (voir GolemModele) : a portee d'epee de la rampe de l'arene, qui est en dehors des bras
    public static final double[] HAUTEURS = {34, 26, 40, 30, 22};
    /** Cote de la boite de collision de chaque piece : assez grande pour qu'une fleche vise sans effort, et qui depasse du corps. */
    public static final float[] TAILLES = {6, 6, 7, 6, 6};

    private static final int DUREE_EMERGENCE = 100;
    private static final double PROFONDEUR_EMERGENCE = 40;
    private static final EntityDataAccessor<Integer> PIECE_OUVERTE = SynchedEntityData.defineId(Golem.class, EntityDataSerializers.INT);
    private static final EntityDataAccessor<Boolean> DEUXIEME_PHASE = SynchedEntityData.defineId(Golem.class, EntityDataSerializers.BOOLEAN);

    private final GolemPiece[] pieces = new GolemPiece[NOMS_PIECES.length];
    private final ServerBossEvent barre = new ServerBossEvent(Component.translatable("entity.donjon.golem"),
            BossEvent.BossBarColor.GREEN, BossEvent.BossBarOverlay.NOTCHED_10);
    private double surfaceY = Double.NaN;       // hauteur de la surface de la lave, fixee a la premiere seconde ; sauvegardee
    private int emergence = 0;                  // ticks restants avant d'etre sorti de la lave (pas sauvegarde : apres un chargement il est considere sorti)
    private boolean degatsDePiece = false;

    // Animations (cote client, jouees par GolemModele) : le serveur les declenche par des evenements d'entite, sans rien changer au combat.
    static final byte EV_LANCER = 90;
    static final byte EV_DOULEUR = 91;
    static final byte EV_EMERGENCE = 92;
    static final int DUREE_MORT = 40;           // 2 s au lieu de 1 : le temps de le voir s'effondrer dans la lave
    final AnimationState repos = new AnimationState();
    final AnimationState animEmergence = new AnimationState();
    final AnimationState lancer = new AnimationState();
    final AnimationState douleur = new AnimationState();
    final AnimationState rage = new AnimationState();
    final AnimationState mort = new AnimationState();
    private boolean phase2Vue = false;          // derniere valeur de DEUXIEME_PHASE vue par le client
    final float[] ouverture = new float[NOMS_PIECES.length];   // ouverture affichee de chaque point faible (0 ferme, 1 ouvert), cote client
    float ageOuverture = -1;
    private final Map<String, Integer> debuts = new HashMap<>();   // tick de depart de chaque animation en cours (pour placer les boites)

    /** Le corps garde le lacet que lui donne GolemComportement.Tourner : sans cela, Minecraft le ferait deriver vers la tete. */
    @Override
    protected float tickHeadTurn(float lacet, float pas) {
        return pas;
    }

    public Golem(EntityType<? extends Golem> type, Level level) {
        super(type, level);
        for (int i = 0; i < pieces.length; i++) {
            pieces[i] = new GolemPiece(this, i);
        }
        this.setId(ENTITY_COUNTER.getAndAdd(pieces.length + 1) + 1);                    // reserve les identifiants des pieces (comme le dragon de l'Ender) : jamais partages avec une autre entite
        this.setNoGravity(true);
        this.setPersistenceRequired();
        this.getAttribute(Attributes.MAX_HEALTH).setBaseValue(Reglages.GOLEM_VIE.get());
        this.setHealth(this.getMaxHealth());
        this.xpReward = 0;
    }

    public static AttributeSupplier.Builder attributs() {
        return Monster.createMonsterAttributes()
                .add(Attributes.MAX_HEALTH, 240.0)
                .add(Attributes.KNOCKBACK_RESISTANCE, 1.0)
                .add(Attributes.FOLLOW_RANGE, 128.0);                    // il est au fond de la salle, 60 blocs sous la sortie : 64 ne suffisait pas
    }

    @Override
    protected void defineSynchedData(SynchedEntityData.Builder builder) {
        super.defineSynchedData(builder);
        builder.define(PIECE_OUVERTE, -1);
        builder.define(DEUXIEME_PHASE, false);
    }

    /** Indice de la piece ouverte, -1 si toutes sont fermees. */
    public int pieceOuverte() {
        return this.entityData.get(PIECE_OUVERTE);
    }

    public void ouvrirPiece(int indice) {
        this.entityData.set(PIECE_OUVERTE, indice);
    }

    public void fermerPieces() {
        this.entityData.set(PIECE_OUVERTE, -1);
    }

    /** Ticks restants avant qu'il soit sorti de la lave ; 0 quand il est sorti. */
    public int emergence() {
        return emergence;
    }

    public boolean deuxiemePhase() {
        return this.entityData.get(DEUXIEME_PHASE);
    }

    /** 1 ou 2 : voir SeraphinLogique.phase. */
    public int phase() {
        return SeraphinLogique.phase(this.getHealth(), this.getMaxHealth());
    }

    /** Degats sans cause : Minecraft ne les reduit pas a zero en difficulte Paisible (ceux d'un monstre le sont). */
    public DamageSource sourceDegats() {
        return this.damageSources().magic();
    }

    /** Angle (convention du lacet de Minecraft) de la direction horizontale vers `cible`. */
    public double lacetVers(Entity cible) {
        return Math.toDegrees(Math.atan2(-(cible.getX() - this.getX()), cible.getZ() - this.getZ()));
    }

    /** Angles monde des pieces, dans la convention du lacet : lacet du golem + direction de la piece. */
    public double[] anglesPieces() {
        double[] angles = new double[NOMS_PIECES.length];
        for (int i = 0; i < angles.length; i++) {
            angles[i] = this.getYRot() + AZIMUTS[i];
        }
        return angles;
    }

    public GolemPiece piece(int indice) {
        return pieces[indice];
    }

    @Override
    protected void registerGoals() {
        this.goalSelector.addGoal(1, new GolemComportement.Tourner(this));
        this.goalSelector.addGoal(2, new GolemComportement.Ouvrir(this));
        this.goalSelector.addGoal(3, new GolemComportement.Lancer(this));
        this.targetSelector.addGoal(1, new NearestAttackableTargetGoal<>(this, Player.class, 10, false, false, null));   // joueur le plus proche (la premiere cible sans ligne de vue est prise dans customServerAiStep)
    }

    // ------------------------------------------------------------------ pieces (multipart)

    @Override
    public boolean isMultipartEntity() {
        return true;
    }

    @Override
    public PartEntity<?>[] getParts() {
        return pieces;
    }

    @Override
    public void setId(int id) {
        super.setId(id);
        for (int i = 0; i < pieces.length; i++) {
            pieces[i].setId(id + i + 1);
        }
    }

    /** Retient le tick de depart d'une animation (des deux cotes : le serveur quand il la declenche, le client quand il recoit le signal). */
    void demarrer(String animation) {
        debuts.put(animation, this.tickCount);
    }

    /** Temps ecoule de chaque animation en cours, en secondes, pour GolemSquelette (le repos tourne sauf pendant l'emergence et la mort). */
    private Map<String, Float> tempsAnimations() {
        Map<String, Float> temps = new HashMap<>();
        debuts.forEach((nom, debut) -> temps.put(nom, (this.tickCount - debut) / 20.0F));
        boolean emerge = temps.containsKey("emergence") && temps.get("emergence") < 5.0F;
        if (GolemAnimationsEtat.jouerRepos(emerge, debuts.containsKey("mort"))) {
            temps.put("repos", this.tickCount / 20.0F);
        }
        return temps;
    }

    /**
     * Les boites des points faibles suivent le dessin : meme pose que le client (GolemSquelette, genere depuis golem.bbmodel), meme regard,
     * meme passage au monde que le rendu (GolemAnimationsEtat.versMonde). Au repos, c'est exactement l'ancienne place (GolemMondeTest).
     */
    private void placerPieces() {
        Map<String, Float> temps = tempsAnimations();
        boolean mort = debuts.containsKey("mort");
        float lacetTete = mort ? 0 : GolemAnimationsEtat.lacetTete(Mth.wrapDegrees(this.yHeadRot - this.yBodyRot));
        float tangageTete = mort ? 0 : GolemAnimationsEtat.tangageTete(this.getXRot());
        for (int i = 0; i < pieces.length; i++) {
            double[] d = GolemAnimationsEtat.versMonde(GolemSquelette.SQUELETTE.point("pf" + i, temps, "tete", lacetTete, tangageTete), this.yBodyRot);
            double x = this.getX() + d[0];
            double z = this.getZ() + d[2];
            double y = this.getY() + d[1] - TAILLES[i] / 2;              // setPos pose les pieds de la boite : on retire la moitie de sa hauteur pour la centrer sur le point faible
            pieces[i].setPos(x, y, z);
            pieces[i].xo = pieces[i].xOld = x;
            pieces[i].zo = pieces[i].zOld = z;
        }
    }

    /** Appele par une piece touchee : les degats comptent pleins (facteur du point faible) si c'est la piece ouverte. */
    public boolean blesserParPiece(DamageSource source, float montant, int indice) {
        if (indice != pieceOuverte() || emergence > 0) {
            return false;
        }
        degatsDePiece = true;
        try {
            boolean touche = this.hurt(source, montant * Reglages.GOLEM_FACTEUR_POINT.get().floatValue());
            if (touche) {
                demarrer("douleur");
                this.level().broadcastEntityEvent(this, EV_DOULEUR);
                if (source.getDirectEntity() instanceof AbstractArrow && source.getEntity() instanceof ServerPlayer tireur) {
                    tireur.connection.send(new ClientboundGameEventPacket(ClientboundGameEventPacket.ARROW_HIT_PLAYER, 0.0F));   // le « ding » du PvP a l'arc
                }
            }
            return touche;
        } finally {
            degatsDePiece = false;
        }
    }

    // ------------------------------------------------------------------ degats

    @Override
    public boolean isInvulnerableTo(DamageSource source) {
        if (source.is(DamageTypeTags.IS_FIRE) || source.is(net.minecraft.world.damagesource.DamageTypes.IN_WALL)) {
            return true;                                        // il vit dans la lave : ni brulure ni etouffement (pendant l'emergence, sa tete est dans la roche)
        }
        return (emergence > 0 && !source.is(DamageTypeTags.BYPASSES_INVULNERABILITY)) || super.isInvulnerableTo(source);
    }

    @Override
    public boolean isPushedByFluid() {
        return false;                                           // la lave ne le pousse pas
    }

    @Override
    public boolean fireImmune() {
        return true;
    }

    @Override
    public boolean hurt(DamageSource source, float montant) {
        if (degatsDePiece || source.is(DamageTypeTags.BYPASSES_INVULNERABILITY)) {
            return super.hurt(source, montant);                 // piece ouverte, ou /kill : pas de reduction
        }
        Entity projectile = source.getDirectEntity();
        if (projectile != null && this.level() instanceof net.minecraft.server.level.ServerLevel niveau) {     // on entend et on voit que le coup a touche le bois, pas un point faible
            niveau.sendParticles(net.minecraft.core.particles.ParticleTypes.CRIT, projectile.getX(), projectile.getY(), projectile.getZ(), 8, 0.3, 0.3, 0.3, 0.2);
            this.level().playSound(null, projectile.getX(), projectile.getY(), projectile.getZ(), net.minecraft.sounds.SoundEvents.WOOD_HIT, net.minecraft.sounds.SoundSource.HOSTILE, 2.0F, 0.6F);
        }
        return super.hurt(source, (float) (montant * GolemLogique.facteurDegats(false, 1.0, Reglages.GOLEM_FACTEUR_CORPS.get())));
    }

    @Override
    public boolean canAttack(LivingEntity cible) {
        return cible.canBeSeenAsEnemy();                       // il combat a toutes les difficultes, Paisible comprise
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
    public boolean causeFallDamage(float distance, float multiplicateur, DamageSource source) {
        return false;
    }

    @Override
    public AABB getBoundingBoxForCulling() {
        return super.getBoundingBoxForCulling().inflate(16.0);
    }

    // ------------------------------------------------------------------ vie, emergence, barre de boss

    @Override
    public void aiStep() {
        super.aiStep();
        if (!this.level().isClientSide) {
            if (Double.isNaN(surfaceY)) {                       // premiere seconde : il part sous la lave et en emerge
                surfaceY = this.getY();
                emergence = DUREE_EMERGENCE;
                demarrer("emergence");
                this.level().broadcastEntityEvent(this, EV_EMERGENCE);
            }
            if (emergence > 0) {
                emergence--;
                this.setPos(this.getX(), surfaceY - PROFONDEUR_EMERGENCE * emergence / DUREE_EMERGENCE, this.getZ());
            } else if (Math.abs(this.getY() - surfaceY) > 1.0E-3) {
                this.setPos(this.getX(), surfaceY, this.getZ());   // apres un chargement : il est directement sorti
            }
        }
        placerPieces();
    }

    @Override
    protected void customServerAiStep() {
        super.customServerAiStep();
        this.barre.setProgress(this.getHealth() / this.getMaxHealth());
        if (this.tickCount % 40 == 0) {                                       // sans ligne de vue : premiere cible, puis, avec plusieurs joueurs, passage sur un joueur nettement plus proche
            Player proche = this.level().getNearestPlayer(this.getX(), this.getY(), this.getZ(), 128.0, e -> e instanceof Player p && p.isAlive() && !p.isCreative() && !p.isSpectator());
            if (proche != null && (this.getTarget() == null || (proche != this.getTarget() && proche.distanceToSqr(this) < this.getTarget().distanceToSqr(this) * 0.64))) {
                this.setTarget(proche);
            }
        }
        if (phase() == 2 && !deuxiemePhase()) {
            this.entityData.set(DEUXIEME_PHASE, true);
            if (GolemAnimationsEtat.jouerRage(false, true, this.tickCount)) {
                demarrer("rage");
            }
            this.barre.setColor(BossEvent.BossBarColor.RED);
            if (this.tickCount > 20 && this.level() instanceof net.minecraft.server.level.ServerLevel niveau) {     // annonce, sauf au chargement d'un boss deja blesse
                this.playSound(net.minecraft.sounds.SoundEvents.ENDER_DRAGON_GROWL, 6.0F, 0.6F);
                for (ServerPlayer j : niveau.getPlayers(p -> p.distanceToSqr(this) < 80 * 80)) {
                    j.displayClientMessage(Component.translatable("entity.donjon.golem.phase2"), true);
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

    /** Fonctions executees a la mort du boss : un monde (datapack) les declare dans le tag donjon:golem_mort, comme le temple pour ouvrir sa sortie. */
    private static final net.minecraft.resources.ResourceLocation TAG_MORT = net.minecraft.resources.ResourceLocation.fromNamespaceAndPath(Grappin.MODID, "golem_mort");

    // ------------------------------------------------------------------ animations

    @Override
    public void handleEntityEvent(byte id) {
        switch (id) {
            case EV_LANCER -> {
                lancer.start(this.tickCount);
                demarrer("lancer");
            }
            case EV_DOULEUR -> {
                douleur.start(this.tickCount);
                demarrer("douleur");
            }
            case EV_EMERGENCE -> {
                animEmergence.start(this.tickCount);
                demarrer("emergence");
            }
            case 3 -> {                                         // mort (envoye par LivingEntity.die)
                mort.start(this.tickCount);
                demarrer("mort");
                super.handleEntityEvent(id);
            }
            default -> super.handleEntityEvent(id);
        }
    }

    @Override
    public void onSyncedDataUpdated(EntityDataAccessor<?> donnee) {
        super.onSyncedDataUpdated(donnee);
        if (DEUXIEME_PHASE.equals(donnee) && this.level().isClientSide) {
            boolean phase2 = deuxiemePhase();
            if (GolemAnimationsEtat.jouerRage(phase2Vue, phase2, this.tickCount)) {
                rage.start(this.tickCount);
                demarrer("rage");
            }
            phase2Vue = phase2;
        }
    }

    @Override
    public void tick() {
        super.tick();
        if (this.level().isClientSide) {
            boolean emergeEncore = animEmergence.isStarted() && animEmergence.getAccumulatedTime() < 5000;
            repos.animateWhen(GolemAnimationsEtat.jouerRepos(emergeEncore, this.deathTime > 0), this.tickCount);
        }
    }

    /** Comme LivingEntity.tickDeath, mais le corps reste DUREE_MORT ticks (l'etiquette de mort part toujours dans die()). */
    @Override
    protected void tickDeath() {
        ++this.deathTime;
        if (this.deathTime >= DUREE_MORT && !this.level().isClientSide() && !this.isRemoved()) {
            this.level().broadcastEntityEvent(this, (byte) 60);
            this.remove(Entity.RemovalReason.KILLED);
        }
    }

    @Override
    public void die(DamageSource source) {
        super.die(source);
        demarrer("mort");
        this.barre.setProgress(0.0F);
        if (this.dead && this.level() instanceof net.minecraft.server.level.ServerLevel niveau) {      // une mort annulee par un autre mod n'ouvre pas la sortie
            var serveur = niveau.getServer();
            var origine = serveur.createCommandSourceStack().withLevel(niveau).withPosition(this.position()).withSuppressedOutput();
            for (var fonction : serveur.getFunctions().getTag(TAG_MORT)) {
                serveur.getFunctions().execute(fonction, origine);
            }
        }
    }

    /**
     * /kill (la remise a zero du donjon) l'enleve tout de suite, comme le dragon de l'Ender ; vaincu au combat, il garde son effondrement. Dans une zone
     * endormie, son corps attendrait le retour des joueurs pour s'effondrer devant eux, avec sa barre.
     */
    @Override
    public void kill() {
        super.kill();
        if (!this.isRemoved()) {
            this.remove(Entity.RemovalReason.KILLED);
        }
    }

    @Override
    public void remove(Entity.RemovalReason raison) {
        this.barre.removeAllPlayers();                         // jamais de barre fantome quand le boss meurt ou est supprime
        super.remove(raison);
    }

    @Override
    public void addAdditionalSaveData(CompoundTag tag) {
        super.addAdditionalSaveData(tag);
        if (!Double.isNaN(surfaceY)) {
            tag.putDouble("SurfaceY", surfaceY);
        }
    }

    @Override
    public void readAdditionalSaveData(CompoundTag tag) {
        super.readAdditionalSaveData(tag);
        if (tag.contains("SurfaceY")) {
            surfaceY = tag.getDouble("SurfaceY");
        }
    }
}
