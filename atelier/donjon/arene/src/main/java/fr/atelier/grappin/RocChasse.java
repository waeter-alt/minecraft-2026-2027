// [claude-build] La chasse du Roc des Souffles (phase 1 du combat). Il tourne au-dessus de la Couronne et attaque toutes les 3,5 s : un
// pique annonce par son ombre, une rafale qui repousse, une volee de plumes, ou une trombe qui projette en l'air ceux qui restent dans son
// cercle de vent : sans paravoile, la chute les blesse (RocTrombe), bien que la Tour coupe les chutes (RocLogique.attaque). Toutes les 4 ou 5 attaques il
// reprend son souffle, perche sur le mat le plus loin de sa cible : c'est la qu'on vient le frapper au grappin. Sans cible, il attend
// perche, sans minuterie. Ses chiffres reglables sont dans Reglages, ses calculs dans RocLogique. Rien de cet etat n'est sauvegarde :
// apres un chargement il repart en vol. Il vole sans collisions (Roc.noPhysics) : ses hauteurs de vol le gardent au-dessus du dallage.
package fr.atelier.grappin;

import java.util.EnumSet;
import java.util.HashSet;
import java.util.Set;
import java.util.UUID;

import org.joml.Vector3f;

import net.minecraft.core.particles.DustParticleOptions;
import net.minecraft.core.particles.ParticleOptions;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.network.chat.Component;
import net.minecraft.network.protocol.game.ClientboundSetSubtitleTextPacket;
import net.minecraft.network.protocol.game.ClientboundSetTitleTextPacket;
import net.minecraft.network.protocol.game.ClientboundSetTitlesAnimationPacket;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.ai.goal.Goal;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;

public class RocChasse extends Goal {
    private enum Phase { TOURNER, PIQUE, RAFALE, PLUMES, TROMBE, VERS_MAT, SOUFFLE, ATTENTE }

    private static final double RAYON_ORBITE = 15, ORBITE_BAS = 8, ORBITE_HAUT = 14;      // au-dessus du dallage
    private static final double ANCRAGE_SUR_SOL = 12;      // un ancrage est 13 blocs au-dessus du dallage : 12 au-dessus des pieds
    private static final double MARGE = 4;                 // un joueur a plus que cela hors de son arene n'est pas vise
    private static final double AU_DESSUS_DE_L_OMBRE = 12;
    private static final double PIQUE_RAYON = 2.5, PIQUE_HAUTEUR = 3;
    private static final double RAFALE_PORTEE = 16, RAFALE_DEMI_ANGLE = 30, RAFALE_APPROCHE = 12;
    private static final int RAFALE_APPROCHE_MAX = 60;     // trop loin malgre tout : il souffle quand meme
    private static final double RAFALE_LEVE = 0.2;         // sans un peu de hauteur, le frottement au sol arrete le joueur en 3 blocs
    private static final double BATTEMENT_RAYON = 6, BATTEMENT_POUSSEE = 1.0;
    private static final double ENVOL_POUSSEE = 1.4, ENVOL_HAUT = 0.5;
    private static final int BATTEMENT_DUREE = 12;         // RocAnimations.BATTEMENT dure 0,6 s
    private static final int PLUME_DECALAGE = 20;
    private static final int PLUMES_PAUSE = 10;
    private static final double SE_POSER = 1.5;
    private static final double TROMBE_RAYON = 3.5, TROMBE_HAUTEUR = 3;     // les pieds a moins de 3 blocs de son sol
    private static final DustParticleOptions OMBRE = new DustParticleOptions(new Vector3f(0.08F, 0.08F, 0.12F), 2.5F);

    private final Roc roc;
    private Phase phase = Phase.TOURNER;
    private int etape;                         // ticks depuis le debut de la phase (le premier tick vaut 1)
    private int delai = -1;                    // avant la prochaine attaque ; -1 : pas encore lu dans Reglages
    private RocLogique.Attaque precedente;
    private int attaquesDepuisSouffle;
    private LivingEntity cibleAttaque;         // la cible au debut de l'attaque : si elle change, l'attaque s'arrete
    private Vec3 point = Vec3.ZERO;            // l'ombre du pique, ou son perchoir
    private Vec3 depart = Vec3.ZERO;           // d'ou il fond
    private int mat = -1;
    private boolean pourAttendre;              // il va sur un mat attendre qu'une cible revienne, pas reprendre son souffle
    private int ailesLevees = -1;              // etape ou la rafale s'annonce
    private int battu = -1;
    private double angle = Double.NaN;
    private double sens = 1;
    private final Set<UUID> conseilles = new HashSet<>();      // les joueurs a qui il a deja montre la paravoile

    public RocChasse(Roc roc) {
        this.roc = roc;
        this.setFlags(EnumSet.of(Flag.MOVE, Flag.LOOK));
    }

    @Override
    public boolean canUse() {
        return roc.isAlive();
    }

    @Override
    public boolean requiresUpdateEveryTick() {
        return true;
    }

    /** Perche pour reprendre son souffle, et non pour attendre qu'une cible revienne (apres une trombe, par exemple). */
    boolean enSouffle() {
        return phase == Phase.SOUFFLE;
    }

    /** Entre deux attaques : son choix de cible peut alors passer a un joueur nettement plus proche. */
    boolean libre() {
        return phase == Phase.TOURNER;
    }

    @Override
    public void tick() {
        if (delai < 0) {
            delai = Reglages.ROC_ATTAQUE_DELAI.get();
        }
        etape++;
        LivingEntity cible = roc.getTarget();
        switch (phase) {
            case TOURNER -> tourner(cible);
            case PIQUE -> pique(cible);
            case RAFALE -> rafale(cible);
            case PLUMES -> plumes(cible);
            case TROMBE -> trombe(cible);
            case VERS_MAT -> versMat(cible);
            case SOUFFLE -> souffle(cible);
            case ATTENTE -> attente(cible);
        }
    }

    private void entrer(Phase p) {
        phase = p;
        etape = 0;
    }

    // ------------------------------------------------------------------ en vol

    private void tourner(LivingEntity cible) {
        if (cible == null) {
            allerAttendre();
            return;
        }
        double[] c = centre(cible);
        if (Double.isNaN(angle)) {
            angle = Math.atan2(roc.getZ() - c[1], roc.getX() - c[0]);
        }
        double vol = vitesse();
        angle += sens * vol * 0.8 / RAYON_ORBITE;
        double h = (ORBITE_BAS + ORBITE_HAUT) / 2 + (ORBITE_HAUT - ORBITE_BAS) / 2 * Math.sin(angle * 2);
        allerVers(new Vec3(c[0] + Math.cos(angle) * RAYON_ORBITE, sol(cible) + h, c[1] + Math.sin(angle) * RAYON_ORBITE), vol);
        cap(roc.getDeltaMovement(), 10);
        if (--delai <= 0) {
            commencer(RocLogique.attaque(roc.getRandom().nextDouble(), precedente));
        }
    }

    /** Lance une attaque sur sa cible (sans cible, rien). Les essais l'appellent pour ne pas attendre le tirage. */
    void commencer(RocLogique.Attaque attaque) {
        LivingEntity c = roc.getTarget();
        if (c == null) {
            return;
        }
        precedente = attaque;
        cibleAttaque = c;
        ailesLevees = -1;
        roc.setEtat(Roc.VOL);
        entrer(switch (attaque) {
            case PIQUE -> Phase.PIQUE;
            case RAFALE -> Phase.RAFALE;
            case PLUMES -> Phase.PLUMES;
            case TROMBE -> Phase.TROMBE;
        });
    }

    /** Sa cible est partie (morte, deconnectee, en creatif...) : l'attaque s'arrete, sans frapper dans le vide. */
    private void abandonner() {
        reprendre();
    }

    private void finAttaque() {
        attaquesDepuisSouffle++;
        LivingEntity c = roc.getTarget();
        if (c != null && roc.mats().length > 0 && RocLogique.souffle(attaquesDepuisSouffle, roc.getRandom().nextDouble())) {
            souffleSur(RocLogique.matLePlusLoin(roc.mats(), c.getX(), c.getZ()));
        } else {
            reprendre();
        }
    }

    private void reprendre() {
        roc.setEtat(Roc.VOL);
        delai = Reglages.ROC_ATTAQUE_DELAI.get();
        angle = Double.NaN;
        sens = roc.getRandom().nextBoolean() ? 1 : -1;
        entrer(Phase.TOURNER);
    }

    // ------------------------------------------------------------------ le pique

    private void pique(LivingEntity cible) {
        if (cible != cibleAttaque) {
            abandonner();
            return;
        }
        int annonce = Reglages.ROC_PIQUE_ANNONCE.get();
        int gel = Math.max(1, annonce - Reglages.ROC_PIQUE_FIGE.get());      // l'ombre suit sa cible jusque-la, puis se fige
        int chute = Math.max(1, annonce - gel);
        if (etape > gel + chute) {                                            // il a touche le sol le tick d'avant
            impact();
            return;
        }
        if (etape == 1) {
            roc.playSound(SoundEvents.PHANTOM_AMBIENT, 6.0F, 0.5F);           // le cri qui l'annonce
        }
        if (etape <= gel) {
            point = ombre(cible);
            allerVers(point.add(0, AU_DESSUS_DE_L_OMBRE, 0), vitesse() * 1.6);
            cap(point.subtract(roc.position()), 15);
        } else {
            if (etape == gel + 1) {
                depart = roc.position();
                roc.setEtat(Roc.PIQUE);
                roc.playSound(SoundEvents.PHANTOM_SWOOP, 6.0F, 0.5F);
            }
            Vec3 ici = depart.add(point.subtract(depart).scale((etape - gel) / (double) chute));
            roc.setDeltaMovement(ici.subtract(roc.position()));                // il fond en ligne droite et touche le sol a la fin de l'annonce
            cap(point.subtract(depart), 30);
        }
        if (etape % 2 == 0) {
            dessinerOmbre(RocLogique.rayonOmbre(Math.min(etape, annonce), annonce));
        }
    }

    /** Ou tombe son ombre : sous la cible (ramenee dans l'arene), sur le premier bloc ou la premiere eau. */
    private Vec3 ombre(LivingEntity cible) {
        Vec3 p = roc.dansLArene(cible.position());
        Vec3 haut = p.add(0, 1, 0);
        BlockHitResult sol = roc.level().clip(new ClipContext(haut, haut.add(0, -48, 0), ClipContext.Block.COLLIDER, ClipContext.Fluid.ANY, roc));
        return sol.getType() == HitResult.Type.MISS ? p : sol.getLocation();
    }

    private void dessinerOmbre(double rayon) {
        ServerLevel niveau = (ServerLevel) roc.level();
        for (ServerPlayer j : niveau.players()) {
            for (double r = 0.5; r <= rayon; r += 0.75) {
                int n = (int) Math.ceil(r * 8);
                for (int i = 0; i < n; i++) {
                    double a = i * Math.PI * 2 / n;
                    niveau.sendParticles(j, OMBRE, true, point.x + Math.cos(a) * r, point.y + 0.15, point.z + Math.sin(a) * r, 1, 0, 0, 0, 0);
                }
            }
        }
    }

    private void impact() {
        boolean touche = false;
        AABB zone = new AABB(point.x - PIQUE_RAYON, point.y - PIQUE_HAUTEUR, point.z - PIQUE_RAYON,
                point.x + PIQUE_RAYON, point.y + PIQUE_HAUTEUR, point.z + PIQUE_RAYON);
        for (Player j : roc.level().getEntitiesOfClass(Player.class, zone, roc::canAttack)) {
            Vec3 loin = new Vec3(j.getX() - point.x, 0, j.getZ() - point.z);
            if (loin.length() <= PIQUE_RAYON && Math.abs(j.getY() - point.y) <= PIQUE_HAUTEUR) {
                Vec3 dir = loin.lengthSqr() < 1.0E-4 ? new Vec3(1, 0, 0) : loin.normalize();
                j.hurt(roc.sourceDegats(), Reglages.ROC_PIQUE_DEGATS.get().floatValue());
                j.setDeltaMovement(dir.x * 1.2, 0.5, dir.z * 1.2);
                j.hurtMarked = true;
                touche = true;
            }
        }
        roc.playSound(touche ? SoundEvents.PLAYER_ATTACK_KNOCKBACK : SoundEvents.ENDER_DRAGON_FLAP, 6.0F, 0.5F);
        nuage(point.add(0, 0.3, 0), 3, 20);
        roc.setDeltaMovement(0, 0.8, 0);                                       // il remonte sans se poser
        finAttaque();
    }

    // ------------------------------------------------------------------ la rafale et les plumes

    private void rafale(LivingEntity cible) {
        if (cible != cibleAttaque) {
            abandonner();
            return;
        }
        cap(cible.position().subtract(roc.position()), 15);
        if (ailesLevees < 0) {
            if (roc.distanceTo(cible) > RAFALE_APPROCHE && etape < RAFALE_APPROCHE_MAX) {
                Vec3 dePlat = new Vec3(roc.getX() - cible.getX(), 0, roc.getZ() - cible.getZ());
                dePlat = dePlat.lengthSqr() < 1.0E-4 ? new Vec3(1, 0, 0) : dePlat.normalize();
                allerVers(cible.position().add(dePlat.scale(9)).add(0, 6, 0), vitesse() * 1.3);
                return;
            }
            ailesLevees = etape;
            roc.setEtat(Roc.RAFALE);
            roc.playSound(SoundEvents.ENDER_DRAGON_FLAP, 6.0F, 0.6F);
        }
        roc.setDeltaMovement(roc.getDeltaMovement().scale(0.6));               // il se tient en l'air, ailes levees
        if (etape - ailesLevees >= Reglages.ROC_RAFALE_PREVIENT.get()) {
            souffler(cible);
            finAttaque();
        }
    }

    /** Un cone de 60° et 16 blocs vers sa cible : chaque joueur dedans est blesse et repousse loin de lui. */
    private void souffler(LivingEntity cible) {
        Vec3 o = roc.getEyePosition();
        Vec3 axe = cible.getBoundingBox().getCenter().subtract(o).normalize();
        double cos = Math.cos(Math.toRadians(RAFALE_DEMI_ANGLE));
        double poussee = Reglages.ROC_RAFALE_POUSSEE.get();
        roc.playSound(SoundEvents.ENDER_DRAGON_FLAP, 8.0F, 0.5F);
        for (Player j : roc.level().getEntitiesOfClass(Player.class, new AABB(o, o).inflate(RAFALE_PORTEE), roc::canAttack)) {
            Vec3 vers = j.getBoundingBox().getCenter().subtract(o);
            if (vers.length() > RAFALE_PORTEE || vers.normalize().dot(axe) < cos) {
                continue;
            }
            Vec3 loin = new Vec3(j.getX() - roc.getX(), 0, j.getZ() - roc.getZ());
            loin = loin.lengthSqr() < 1.0E-4 ? new Vec3(axe.x, 0, axe.z).normalize() : loin.normalize();
            j.hurt(roc.sourceDegats(), Reglages.ROC_RAFALE_DEGATS.get().floatValue());
            j.setDeltaMovement(loin.x * poussee, RAFALE_LEVE, loin.z * poussee);
            j.hurtMarked = true;
        }
        for (double d = 2; d <= RAFALE_PORTEE; d += 2) {
            nuage(o.add(axe.scale(d)), d * Math.tan(Math.toRadians(RAFALE_DEMI_ANGLE)) / 2, 4);
        }
    }

    private void plumes(LivingEntity cible) {
        if (cible != cibleAttaque) {
            abandonner();
            return;
        }
        cap(cible.position().subtract(roc.position()), 20);
        roc.setDeltaMovement(roc.getDeltaMovement().scale(0.8));
        if (etape == 1) {
            roc.playSound(SoundEvents.ENDER_DRAGON_FLAP, 6.0F, 0.8F);
            Vec3 vers = cible.getBoundingBox().getCenter().subtract(roc.getEyePosition()).normalize();
            for (double deg : SeraphinLogique.anglesEventail(5, 40)) {
                roc.level().addFreshEntity(new PlumeRoc(roc.level(), roc, vers.yRot((float) Math.toRadians(deg))));
            }
        }
        if (etape >= PLUMES_PAUSE) {
            finAttaque();
        }
    }

    // ------------------------------------------------------------------ la trombe

    /** Un cercle de vent se dessine sous sa cible, la suit, puis se fige ; a la fin de l'annonce, ceux qui y sont restes partent en l'air. */
    private void trombe(LivingEntity cible) {
        if (cible != cibleAttaque) {
            abandonner();
            return;
        }
        int annonce = Reglages.ROC_TROMBE_ANNONCE.get();
        int gel = Math.max(1, annonce - Reglages.ROC_TROMBE_FIGE.get());
        if (etape == 1) {
            roc.setEtat(Roc.RAFALE);                                           // ailes levees, comme avant la rafale
            roc.playSound(SoundEvents.BREEZE_CHARGE, 6.0F, 0.6F);
        }
        if (etape <= gel) {
            point = ombre(cible);
        }
        roc.setDeltaMovement(roc.getDeltaMovement().scale(0.6));               // il se tient en l'air
        cap(point.subtract(roc.position()), 15);
        if (etape >= annonce) {
            projeter();
            finAttaque();
            return;
        }
        if (etape % 2 == 0) {
            dessinerTrombe(etape > gel);
        }
    }

    /** Un anneau qui tourne et trois bras en spirale ; une fois fige, des bourrasques sur l'anneau. */
    private void dessinerTrombe(boolean fige) {
        ServerLevel niveau = (ServerLevel) roc.level();
        double tour = etape * 0.3;
        for (ServerPlayer j : niveau.players()) {
            for (int i = 0; i < 28; i++) {
                double a = tour + i * Math.PI * 2 / 28;
                niveau.sendParticles(j, ParticleTypes.CLOUD, true, point.x + Math.cos(a) * TROMBE_RAYON, point.y + 0.2, point.z + Math.sin(a) * TROMBE_RAYON, 1, 0, 0, 0, 0);
            }
            for (int bras = 0; bras < 3; bras++) {
                for (double r = 0.6; r < TROMBE_RAYON; r += 0.7) {
                    double a = tour + bras * Math.PI * 2 / 3 + r * 0.9;
                    niveau.sendParticles(j, ParticleTypes.CLOUD, true, point.x + Math.cos(a) * r, point.y + 0.2, point.z + Math.sin(a) * r, 1, 0, 0, 0, 0);
                }
            }
            if (fige && etape % 6 == 0) {
                for (int i = 0; i < 6; i++) {
                    double a = tour + i * Math.PI / 3;
                    niveau.sendParticles(j, ParticleTypes.SMALL_GUST, true, point.x + Math.cos(a) * TROMBE_RAYON, point.y + 0.5, point.z + Math.sin(a) * TROMBE_RAYON, 1, 0, 0, 0, 0);
                }
            }
        }
    }

    /** Chaque joueur reste dans le cercle part tout droit vers le haut ; la premiere fois, on lui rappelle sa paravoile. */
    private void projeter() {
        double elan = Reglages.ROC_TROMBE_ELAN.get();
        AABB zone = new AABB(point.x - TROMBE_RAYON, point.y - 1, point.z - TROMBE_RAYON, point.x + TROMBE_RAYON, point.y + TROMBE_HAUTEUR, point.z + TROMBE_RAYON);
        for (Player j : roc.level().getEntitiesOfClass(Player.class, zone, roc::canAttack)) {
            if (Math.hypot(j.getX() - point.x, j.getZ() - point.z) > TROMBE_RAYON) {
                continue;
            }
            RocTrombe.lancer(j, elan);
            if (j instanceof ServerPlayer sp && conseilles.add(sp.getUUID())) {
                sp.connection.send(new ClientboundSetTitlesAnimationPacket(5, 40, 10));
                sp.connection.send(new ClientboundSetSubtitleTextPacket(Component.translatable("entity.donjon.roc.trombe")));
                sp.connection.send(new ClientboundSetTitleTextPacket(Component.empty()));
            }
        }
        roc.playSound(SoundEvents.BREEZE_WIND_CHARGE_BURST.value(), 8.0F, 0.6F);
        ((ServerLevel) roc.level()).sendParticles(ParticleTypes.GUST_EMITTER_LARGE, point.x, point.y + 0.5, point.z, 1, 0, 0, 0, 0);
        for (double h = 0; h <= 12; h += 1.5) {
            nuage(point.add(0, h, 0), 1.2, 8);
        }
    }

    // ------------------------------------------------------------------ le souffle, sur un mat

    /** Va reprendre son souffle sur le mat n°`mat`, du cote oppose a sa cible. Les essais l'appellent pour choisir le mat. */
    void souffleSur(int mat) {
        double[][] mats = roc.mats();
        if (mat < 0 || mat >= mats.length) {
            return;
        }
        LivingEntity c = roc.getTarget();
        double[] depuis = c != null ? new double[] {c.getX(), c.getZ()} : centre(null);
        double[] p = RocLogique.perchoir(mats[mat], depuis[0], depuis[1]);
        this.mat = mat;
        this.point = new Vec3(p[0], p[1], p[2]);
        this.pourAttendre = false;
        this.attaquesDepuisSouffle = 0;
        roc.setEtat(Roc.VOL);
        entrer(Phase.VERS_MAT);
    }

    /** Sans cible : se poser sur le mat le plus proche, du cote exterieur, et attendre. Sans mats, il plane sur place. */
    private void allerAttendre() {
        double[][] mats = roc.mats();
        if (mats.length == 0) {
            roc.setDeltaMovement(roc.getDeltaMovement().scale(0.8));
            return;
        }
        int proche = 0;
        for (int i = 1; i < mats.length; i++) {
            if (Math.hypot(mats[i][0] - roc.getX(), mats[i][2] - roc.getZ()) < Math.hypot(mats[proche][0] - roc.getX(), mats[proche][2] - roc.getZ())) {
                proche = i;
            }
        }
        double[] c = centre(null);
        double[] p = RocLogique.perchoir(mats[proche], c[0], c[1]);
        this.mat = proche;
        this.point = new Vec3(p[0], p[1], p[2]);
        this.pourAttendre = true;
        roc.setEtat(Roc.VOL);
        entrer(Phase.VERS_MAT);
    }

    private void versMat(LivingEntity cible) {
        if (pourAttendre && cible != null) {
            reprendre();
            return;
        }
        Vec3 vers = point.subtract(roc.position());
        if (vers.length() <= SE_POSER) {
            roc.setPos(point.x, point.y, point.z);
            roc.setDeltaMovement(Vec3.ZERO);
            roc.setEtat(Roc.PERCHE);
            roc.remettreCoupsAuPerchoir();
            roc.playSound(SoundEvents.ENDER_DRAGON_FLAP, 5.0F, 0.5F);
            battu = -1;
            entrer(pourAttendre ? Phase.ATTENTE : Phase.SOUFFLE);
            tenir();
            return;
        }
        double vmax = vitesse() * 1.3;
        Vec3 voulu = vers.length() > vmax ? vers.normalize().scale(vmax) : vers;
        roc.setDeltaMovement(roc.getDeltaMovement().scale(0.7).add(voulu.scale(0.3)));
        cap(vers, 15);
    }

    /** Perche : il ne bouge plus, tourne vers l'axe du mat (vers ceux qui arrivent au grappin). */
    private void tenir() {
        roc.setPos(point.x, point.y, point.z);
        roc.setDeltaMovement(Vec3.ZERO);
        double[] m = roc.mats()[mat];
        cap(new Vec3(m[0] - point.x, 0, m[2] - point.z), 180);
    }

    private void souffle(LivingEntity cible) {
        tenir();
        if (roc.coupsAuPerchoir() >= Reglages.ROC_SOUFFLE_COUPS.get()) {
            envol();
            return;
        }
        if (etape >= Reglages.ROC_SOUFFLE_DUREE.get()) {
            if (cible == null) {
                roc.setEtat(Roc.PERCHE);                                       // personne : il reste la, sans minuterie
                entrer(Phase.ATTENTE);
            } else {
                envol();
            }
            return;
        }
        int rythme = Reglages.ROC_SOUFFLE_BATTEMENT.get();
        if (roc.etat() == Roc.BATTEMENT && etape - battu >= BATTEMENT_DUREE) {
            roc.setEtat(Roc.PERCHE);
        }
        if (etape % rythme == 0) {
            battement();
        }
        if (etape % rythme == PLUME_DECALAGE % rythme) {
            plumeAuSol(cible);
        }
    }

    /** Un battement d'ailes : chaque joueur a 6 blocs de l'axe du mat est repousse a l'horizontale (de la hune, il tombe). */
    private void battement() {
        battu = etape;
        roc.setEtat(Roc.BATTEMENT);
        roc.playSound(SoundEvents.ENDER_DRAGON_FLAP, 6.0F, 0.6F);
        double[] m = roc.mats()[mat];
        AABB zone = new AABB(m[0] - BATTEMENT_RAYON, point.y - 16, m[2] - BATTEMENT_RAYON, m[0] + BATTEMENT_RAYON, point.y + 6, m[2] + BATTEMENT_RAYON);
        for (Player j : roc.level().getEntitiesOfClass(Player.class, zone, roc::canAttack)) {
            Vec3 dehors = new Vec3(j.getX() - m[0], 0, j.getZ() - m[2]);
            if (dehors.length() > BATTEMENT_RAYON) {
                continue;
            }
            dehors = dehors.lengthSqr() < 1.0E-4 ? new Vec3(1, 0, 0) : dehors.normalize();
            j.setDeltaMovement(dehors.x * BATTEMENT_POUSSEE, j.getDeltaMovement().y, dehors.z * BATTEMENT_POUSSEE);
            j.hurtMarked = true;
        }
        nuage(new Vec3(m[0], point.y + 1, m[2]), 3, 24);
    }

    /** Une plume sur un joueur reste au sol (pieds plus d'un bloc sous la hune) : sa cible d'abord, sinon le plus proche. */
    private void plumeAuSol(LivingEntity cible) {
        double hune = point.y;
        Player vise = cible instanceof Player p && p.getY() < hune - 1 ? p : null;
        if (vise == null) {
            double meilleur = Double.MAX_VALUE;
            for (Player p : roc.level().getEntitiesOfClass(Player.class, roc.getBoundingBox().inflate(40), this::visable)) {
                if (p.getY() < hune - 1 && p.distanceToSqr(roc) < meilleur) {
                    meilleur = p.distanceToSqr(roc);
                    vise = p;
                }
            }
        }
        if (vise != null) {
            roc.playSound(SoundEvents.ENDER_DRAGON_FLAP, 3.0F, 1.0F);
            roc.level().addFreshEntity(new PlumeRoc(roc.level(), roc, vise.getBoundingBox().getCenter().subtract(roc.getEyePosition())));
        }
    }

    /**
     * Il quitte son mat. Le dernier qui l'a frappe, s'il est encore pres du mat, est projete loin de l'axe (il retombe de la hune). Si
     * personne ne l'a frappe, il repart avec une rafale sur sa cible.
     */
    private void envol() {
        roc.playSound(SoundEvents.PHANTOM_AMBIENT, 6.0F, 0.6F);
        double[] m = roc.mats()[mat];
        Player frappeur = roc.dernierFrappeur();
        if (frappeur != null && frappeur.isAlive() && Math.hypot(frappeur.getX() - m[0], frappeur.getZ() - m[2]) <= BATTEMENT_RAYON) {
            Vec3 dehors = new Vec3(frappeur.getX() - m[0], 0, frappeur.getZ() - m[2]);
            dehors = dehors.lengthSqr() < 1.0E-4 ? new Vec3(m[0] - point.x, 0, m[2] - point.z).normalize() : dehors.normalize();
            frappeur.setDeltaMovement(dehors.x * ENVOL_POUSSEE, ENVOL_HAUT, dehors.z * ENVOL_POUSSEE);
            frappeur.hurtMarked = true;
        }
        boolean personne = roc.coupsAuPerchoir() == 0;
        roc.remettreCoupsAuPerchoir();
        roc.setDeltaMovement(0, 0.6, 0);
        if (personne && roc.getTarget() != null) {
            commencer(RocLogique.Attaque.RAFALE);
        } else {
            reprendre();
        }
    }

    private void attente(LivingEntity cible) {
        tenir();
        if (cible != null) {
            roc.playSound(SoundEvents.PHANTOM_AMBIENT, 6.0F, 0.6F);
            roc.setDeltaMovement(0, 0.6, 0);
            reprendre();
        }
    }

    // ------------------------------------------------------------------ outils

    private double vitesse() {
        return roc.getAttributeValue(Attributes.FLYING_SPEED);
    }

    /** Le centre de son arene {x, z} ; sans arene, sa cible, ou lui-meme. */
    private double[] centre(LivingEntity cible) {
        double[] a = roc.arene();
        if (a != null) {
            return new double[] {a[0], a[1]};
        }
        return cible != null ? new double[] {cible.getX(), cible.getZ()} : new double[] {roc.getX(), roc.getZ()};
    }

    /** La hauteur des pieds sur le dallage de la Couronne, d'apres ses mats ; sans mats, celle de sa cible. */
    private double sol(LivingEntity cible) {
        double[][] mats = roc.mats();
        if (mats.length > 0) {
            return mats[0][1] - ANCRAGE_SUR_SOL;
        }
        return cible != null ? cible.getY() : roc.getY() - (ORBITE_BAS + ORBITE_HAUT) / 2;
    }

    /** Se dirige vers `but` : acceleration proportionnelle a la distance, vitesse plafonnee a `vmax` (comme le Seraphin). */
    private void allerVers(Vec3 but, double vmax) {
        Vec3 v = roc.getDeltaMovement().scale(0.85).add(but.subtract(roc.position()).scale(0.02));
        roc.setDeltaMovement(v.length() > vmax ? v.normalize().scale(vmax) : v);
    }

    /** Tourne son cap (yRot ; Roc.tick y cale le corps et la tete) vers `dir`, d'au plus `max` degres par tick. */
    private void cap(Vec3 dir, float max) {
        if (dir.x * dir.x + dir.z * dir.z < 1.0E-4) {
            return;
        }
        float voulu = (float) (Mth.atan2(dir.z, dir.x) * (180.0 / Math.PI)) - 90.0F;
        roc.setYRot(Mth.approachDegrees(roc.getYRot(), voulu, max));
    }

    private void nuage(Vec3 c, double rayon, int n) {
        ParticleOptions p = ParticleTypes.CLOUD;
        ServerLevel niveau = (ServerLevel) roc.level();
        for (int i = 0; i < n; i++) {
            double a = i * Math.PI * 2 / n;
            niveau.sendParticles(p, c.x + Math.cos(a) * rayon, c.y, c.z + Math.sin(a) * rayon, 1, 0, 0, 0, 0.05);
        }
    }

    // ------------------------------------------------------------------ le choix de cible

    /** Vrai si `e` peut etre sa cible : Roc.canAttack (vivant, ni creatif, ni spectateur, ni en cinematique), pas projete, dans sa Couronne. */
    boolean visable(LivingEntity e) {
        if (!e.isAlive() || !roc.canAttack(e) || e instanceof Player p && RocTrombe.enLAir(p)) {
            return false;
        }
        double[] a = roc.arene();
        if (a == null) {
            return e.distanceToSqr(roc) <= Mth.square(roc.getAttributeValue(Attributes.FOLLOW_RANGE));
        }
        return Math.hypot(e.getX() - a[0], e.getZ() - a[1]) <= a[2] + MARGE && e.getY() <= a[3] + MARGE
                && (roc.mats().length == 0 || e.getY() >= sol(null) - MARGE);
    }

    Player plusProche() {
        double[] a = roc.arene();
        AABB zone = a == null ? roc.getBoundingBox().inflate(roc.getAttributeValue(Attributes.FOLLOW_RANGE))
                : new AABB(a[0] - a[2] - MARGE, a[3] - 80, a[1] - a[2] - MARGE, a[0] + a[2] + MARGE, a[3] + MARGE, a[1] + a[2] + MARGE);
        Player proche = null;
        for (Player p : roc.level().getEntitiesOfClass(Player.class, zone, this::visable)) {
            if (proche == null || p.distanceToSqr(roc) < proche.distanceToSqr(roc)) {
                proche = p;
            }
        }
        return proche;
    }

    /**
     * Son choix de cible. Pas le NearestAttackableTargetGoal du Seraphin : celui-ci ne cherche les joueurs que dans level.players() (ou
     * les joueurs factices des essais n'entrent jamais) et ne voit qu'a 4 blocs en hauteur, alors qu'il vole 8 a 14 blocs au-dessus.
     */
    static final class Cible extends Goal {
        private final Roc roc;
        private final RocChasse chasse;

        Cible(Roc roc, RocChasse chasse) {
            this.roc = roc;
            this.chasse = chasse;
            this.setFlags(EnumSet.of(Flag.TARGET));
        }

        @Override
        public boolean canUse() {
            return roc.isAlive();
        }

        @Override
        public boolean requiresUpdateEveryTick() {
            return true;
        }

        @Override
        public void tick() {
            LivingEntity c = roc.getTarget();
            if (c != null && !chasse.visable(c)) {
                roc.setTarget(null);
                c = null;
            }
            if (c == null || (roc.tickCount % 40 == 0 && chasse.libre())) {    // avec plusieurs joueurs : un joueur nettement plus proche
                Player p = chasse.plusProche();
                if (p != null && p != c && (c == null || p.distanceToSqr(roc) < c.distanceToSqr(roc) * 0.64)) {
                    roc.setTarget(p);
                }
            }
        }
    }
}
