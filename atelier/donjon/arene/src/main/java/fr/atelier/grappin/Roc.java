// [claude-build] Le Roc des Souffles : boss final de la Tour des Souffles (donjon n°3), un grand oiseau de 18 blocs d'envergure qui vole
// sans gravite dans l'arene de la Couronne et se pose sur ses mats pour reprendre son souffle. Ici : attributs, etat synchronise (que le
// modele anime), donnees posees par la Couronne (arene, mats), pieces de collision des ailes, degats, barre de boss, laisse. Son
// comportement est dans RocChasse, ses chiffres dans RocLogique. Tout ce qui fait des degats le blesse en entier (Luca, 5/12), sauf le decor.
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
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.BossEvent;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.damagesource.DamageType;
import net.minecraft.world.damagesource.DamageTypes;
import net.minecraft.world.entity.AnimationState;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.ai.attributes.AttributeSupplier;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.monster.Monster;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.entity.PartEntity;

public class Roc extends Monster {
    /** Ses coups et ses plumes : data/donjon/damage_type/roc.json. */
    static final ResourceKey<DamageType> DEGATS = ResourceKey.create(Registries.DAMAGE_TYPE,
            ResourceLocation.fromNamespaceAndPath(Grappin.MODID, "roc"));
    /** Fonctions executees a sa mort : le datapack de la Tour les declare dans le tag donjon:roc_mort. */
    private static final ResourceLocation TAG_MORT = ResourceLocation.fromNamespaceAndPath(Grappin.MODID, "roc_mort");

    public static final byte VOL = 0, PIQUE = 1, RAFALE = 2, PERCHE = 3, BATTEMENT = 4;
    /** L'etiquette des joueurs en cinematique : il ne les vise pas (son arrivee, au datapack de la Tour). */
    static final String CINE = "cine";
    private static final EntityDataAccessor<Byte> ETAT = SynchedEntityData.defineId(Roc.class, EntityDataSerializers.BYTE);

    // Client : en VOL il bat des ailes trois fois, puis plane un cycle de PLANE. Le battement reprend a 0,3 s de son cycle, la ou sa pose
    // est la plus proche de celle du vol plane (sinon les ailes sautent de 30° a chaque changement).
    private static final int BATTU = 72, CYCLE_VOL = BATTU + 80, DEPHASAGE = 6;

    public final AnimationState vol = new AnimationState(), plane = new AnimationState(), pique = new AnimationState(),
            rafale = new AnimationState(), perche = new AnimationState(), battement = new AnimationState();
    private int volDepuis;

    private final RocPiece[] pieces = new RocPiece[6];
    private double[] arene;                           // {x du centre, z du centre, rayon, plafond} ; null = pas de limite
    private double[][] mats = new double[0][];        // les ancrages des mats de la Couronne {x, y, z} ; vide si absents
    private int coupsAuPerchoir;                      // coups recus depuis qu'il s'est pose (pas sauvegarde)
    private Player dernierFrappeur;                   // le dernier joueur qui l'a frappe au perchoir : il le projette en s'envolant

    private final ServerBossEvent barre = new ServerBossEvent(Component.translatable("entity.donjon.roc"),
            BossEvent.BossBarColor.BLUE, BossEvent.BossBarOverlay.NOTCHED_10);

    public Roc(EntityType<? extends Roc> type, Level level) {
        super(type, level);
        for (int i = 0; i < pieces.length; i++) {
            pieces[i] = new RocPiece(this, i);
        }
        this.setId(ENTITY_COUNTER.getAndAdd(pieces.length + 1) + 1);       // reserve les identifiants des pieces (comme le dragon de l'Ender)
        this.setNoGravity(true);
        // Sans collisions : perche a 1,5 bloc de l'axe d'un mat, sa boite de 4 blocs chevauche le poteau, et son vol coupe les hunes.
        // Ses hauteurs de vol le gardent au-dessus du dallage ; il ne pousse personne et rien ne le pousse.
        this.noPhysics = true;
        this.setPersistenceRequired();
        this.xpReward = 0;
        this.placerPieces(false);
    }

    public static AttributeSupplier.Builder attributs() {
        return Monster.createMonsterAttributes()
                .add(Attributes.MAX_HEALTH, 400.0)
                .add(Attributes.KNOCKBACK_RESISTANCE, 1.0)
                .add(Attributes.FLYING_SPEED, 0.7)
                .add(Attributes.FOLLOW_RANGE, 64.0);
    }

    private RocChasse chasse;                         // cree par registerGoals, que le constructeur de Mob appelle avant ceux de Roc

    @Override
    protected void registerGoals() {
        this.chasse = new RocChasse(this);
        this.goalSelector.addGoal(1, chasse);
        this.targetSelector.addGoal(1, new RocChasse.Cible(this, chasse));
    }

    RocChasse chasse() {
        return chasse;
    }

    @Override
    protected void defineSynchedData(SynchedEntityData.Builder builder) {
        super.defineSynchedData(builder);
        builder.define(ETAT, VOL);
    }

    public byte etat() {
        return this.entityData.get(ETAT);
    }

    public void setEtat(byte etat) {
        this.entityData.set(ETAT, etat);
    }

    @Override
    public void tick() {
        super.tick();
        // Corps et tete suivent son cap (yRot, synchronise) : chaque cote recalcule yBodyRot a sa facon, et le serveur juge un coup
        // d'epee sur sa propre copie des pieces. Sans cela, client et serveur placeraient les ailes differemment.
        this.yBodyRot = this.yHeadRot = this.getYRot();
        placerPieces(etat() == PERCHE);
        if (this.level().isClientSide) {
            animer();
        }
    }

    private void animer() {
        byte e = etat();
        if (e == VOL) {
            if (!vol.isStarted() && !plane.isStarted()) {
                volDepuis = tickCount;
            }
            if (Math.floorMod(tickCount - volDepuis, CYCLE_VOL) < BATTU) {
                plane.stop();
                if (!vol.isStarted()) {
                    vol.start(tickCount - DEPHASAGE);
                }
            } else {
                vol.stop();
                plane.startIfStopped(tickCount);
            }
        } else {
            vol.stop();
            plane.stop();
        }
        pique.animateWhen(e == PIQUE, tickCount);
        rafale.animateWhen(e == RAFALE, tickCount);
        perche.animateWhen(e == PERCHE, tickCount);
        battement.animateWhen(e == BATTEMENT, tickCount);
    }

    // ------------------------------------------------------------------ pieces (multipart)

    public RocPiece[] pieces() {
        return pieces;
    }

    /** Pose les six pieces autour de ses pieds, tournees comme son corps (le rendu le tourne de yBodyRot). */
    public void placerPieces(boolean replie) {
        double[][] decalees = RocLogique.piecesDecalees(this.yBodyRot, replie);
        for (int i = 0; i < pieces.length; i++) {
            RocPiece p = pieces[i];
            double[] d = decalees[i];
            double x = p.getX(), y = p.getY(), z = p.getZ();
            p.setTaille((float) d[3], (float) d[4]);
            p.setPos(this.getX() + d[0], this.getY() + d[1], this.getZ() + d[2]);
            p.xo = p.xOld = x;
            p.yo = p.yOld = y;
            p.zo = p.zOld = z;
        }
    }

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

    // ------------------------------------------------------------------ donnees de la Couronne

    public double[][] mats() {
        return mats;
    }

    public double[] arene() {
        return arene;
    }

    /** Le point de son arene (cylindre ferme par son plafond) le plus proche de p. */
    public Vec3 dansLArene(Vec3 p) {
        if (arene == null) {
            return p;
        }
        double[] b = SeraphinLogique.dansLArene(p.x, p.y, p.z, arene[0], arene[1], arene[2], arene[3]);
        return new Vec3(b[0], b[1], b[2]);
    }

    @Override
    public void addAdditionalSaveData(CompoundTag donnees) {
        super.addAdditionalSaveData(donnees);
        if (arene != null) {
            donnees.put("Arene", this.newDoubleList(arene));
        }
        if (mats.length > 0) {
            double[] plats = new double[mats.length * 3];
            for (int i = 0; i < mats.length; i++) {
                System.arraycopy(mats[i], 0, plats, i * 3, 3);
            }
            donnees.put("Mats", this.newDoubleList(plats));
        }
    }

    @Override
    public void readAdditionalSaveData(CompoundTag donnees) {
        super.readAdditionalSaveData(donnees);
        this.setNoGravity(true);       // /summon relit NoGravity dans les donnees (faux s'il manque) : sans cela il tombe
        ListTag a = donnees.getList("Arene", Tag.TAG_DOUBLE);
        this.arene = a.size() == 4 ? new double[] {a.getDouble(0), a.getDouble(1), a.getDouble(2), a.getDouble(3)} : null;
        ListTag m = donnees.getList("Mats", Tag.TAG_DOUBLE);
        this.mats = new double[m.size() / 3][];
        for (int i = 0; i < mats.length; i++) {
            mats[i] = new double[] {m.getDouble(i * 3), m.getDouble(i * 3 + 1), m.getDouble(i * 3 + 2)};
        }
    }

    // ------------------------------------------------------------------ degats

    /** Un type a lui, sans cause : l'armure compte, et aucune difficulte ne les change (ceux d'un monstre tombent a zero en Paisible). */
    public DamageSource sourceDegats() {
        return this.damageSources().source(DEGATS);
    }

    @Override
    public boolean hurt(DamageSource source, float montant) {
        if (source.is(DamageTypes.IN_WALL) || source.is(DamageTypes.DROWN) || source.is(DamageTypes.CRAMMING) || source.is(DamageTypes.FALL)) {
            return false;                              // un mat, le plafond ou une chute ne l'usent pas tout seuls
        }
        boolean blesse = super.hurt(source, montant);
        if (blesse && (etat() == PERCHE || etat() == BATTEMENT)) {      // il bat des ailes sans quitter son mat : le coup compte aussi
            coupsAuPerchoir++;
            if (source.getEntity() instanceof Player joueur) {
                dernierFrappeur = joueur;
            }
        }
        return blesse;
    }

    public int coupsAuPerchoir() {
        return coupsAuPerchoir;
    }

    public void remettreCoupsAuPerchoir() {
        coupsAuPerchoir = 0;
        dernierFrappeur = null;
    }

    Player dernierFrappeur() {
        return dernierFrappeur;
    }

    @Override
    public boolean causeFallDamage(float distance, float multiplicateur, DamageSource source) {
        return false;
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

    // ------------------------------------------------------------------ un boss : persistant, combat a toutes les difficultes

    /**
     * Dans les mondes de donjon (Paisible) un monstre n'attaque normalement pas les joueurs : le boss, lui, combat a toutes les difficultes.
     * Il laisse les joueurs en creatif, en spectateur et ceux d'une cinematique (etiquette cine), meme sans l'invulnerabilite du creatif.
     */
    @Override
    public boolean canAttack(LivingEntity cible) {
        return cible.canBeSeenAsEnemy()
                && !(cible instanceof Player joueur && (joueur.isCreative() || joueur.isSpectator() || joueur.getTags().contains(CINE)));
    }

    /** Un monstre invoque par /summon perd son drapeau « persistant » (Mob le relit depuis ses donnees) : sans cela il disparait tout seul. */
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

    // ------------------------------------------------------------------ barre de boss et rendu

    ServerBossEvent barre() {
        return barre;
    }

    @Override
    protected void customServerAiStep() {
        super.customServerAiStep();
        if (arene != null) {                                 // apres les deplacements choisis par ses goals, avant qu'il bouge
            resterDansLArene();
        }
        this.barre.setProgress(this.getHealth() / this.getMaxHealth());
    }

    /** Sa laisse (comme le Seraphin) : ramene son prochain pas dans l'arene ; deja dehors (une explosion), il revient a sa vitesse de vol. */
    private void resterDansLArene() {
        Vec3 ici = position(), suivant = ici.add(getDeltaMovement());
        double[] b = SeraphinLogique.dansLArene(suivant.x, suivant.y, suivant.z, arene[0], arene[1], arene[2], arene[3]);
        if (b[0] != suivant.x || b[1] != suivant.y || b[2] != suivant.z) {
            Vec3 v = new Vec3(b[0] - ici.x, b[1] - ici.y, b[2] - ici.z);
            double max = getAttributeValue(Attributes.FLYING_SPEED) * 1.3;
            setDeltaMovement(v.length() > max ? v.normalize().scale(max) : v);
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
    public AABB getBoundingBoxForCulling() {
        return super.getBoundingBoxForCulling().inflate(12.0);         // 18 blocs d'envergure pour une boite de 4 blocs
    }
}
