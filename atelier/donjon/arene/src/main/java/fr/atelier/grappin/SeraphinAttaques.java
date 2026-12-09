// [claude-build] Le comportement du Seraphin : il tourne autour de sa cible (Orbite), puis enchaine rayon de l'oeil, volee de plumes et balayage d'ailes (Combat).
// Dans la Tour des Souffles (avec une Perche) il va deux fois plus vite, et ne se laisse frapper au sol que si son plongeon manque.
// Les durees et les chiffres viennent de Reglages et de SeraphinLogique ; l'etat de combat n'est pas sauvegarde : apres un chargement il repart oeil ferme.
package fr.atelier.grappin;

import java.util.EnumSet;
import java.util.List;

import com.mojang.logging.LogUtils;
import org.joml.Vector3f;
import org.slf4j.Logger;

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
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.ai.goal.Goal;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;

public final class SeraphinAttaques {
    private SeraphinAttaques() {
    }

    private static final Logger LOG = LogUtils.getLogger();
    private static final DustParticleOptions OR = new DustParticleOptions(new Vector3f(1.0F, 0.85F, 0.3F), 2.5F);
    private static final double RAYON_ORBITE = 12.0;
    private static final double HAUTEUR_ORBITE = 9.0;
    private static final double PORTEE_BALAYAGE = 6.0;
    private static final double PORTEE_RAYON = 48.0;
    private static final int RECHARGE_BASE = 90;
    private static final int RECHARGE_TOUR = 45;        // le Siege : deux fois plus presse
    private static final int RECHARGE_BALAYAGE = 100;
    private static final int RECHARGE_BALAYAGE_TOUR = 60;
    private static final int PREMIER_PLONGEON = 100;
    private static final double RAYON_PIQUE = 3.0;      // le cercle que son plongeon marque au sol
    private static final int MONTEE_PIQUE = 30;         // le temps qu'il prend de la hauteur, le cercle suivant sa cible
    private static final double HAUTEUR_PIQUE = 14.0;
    private static final double VITESSE_PIQUE = 1.25;
    private static final int CHUTE_MAX = 30;            // accroche en route : il percute quand meme
    private static final DustParticleOptions ROUGE = new DustParticleOptions(new Vector3f(1.0F, 0.15F, 0.1F), 2.0F);
    private static final double HAUTEUR_POSE = 0.9;     // pose, il flotte : son dessin descend 2,4 blocs sous son oeil
    private static final double ANNEAU = PORTEE_BALAYAGE + 1.5;    // jusqu'ou porte son coup d'aile : le cercle annonce

    /** Distance d'un point a un segment. */
    static double distanceAuSegment(Vec3 p, Vec3 a, Vec3 b) {
        Vec3 ab = b.subtract(a);
        double l2 = ab.lengthSqr();
        double t = l2 == 0 ? 0 : Math.max(0, Math.min(1, p.subtract(a).dot(ab) / l2));
        return p.distanceTo(a.add(ab.scale(t)));
    }

    /** Ou il s'ecrase sous p : juste au-dessus du sol ou de l'eau, p fut-il en l'air (en planant, sur un mat). */
    static Vec3 auSol(Seraphin boss, Vec3 p) {
        Vec3 haut = new Vec3(p.x, Math.max(boss.perche().y, p.y + 3), p.z);
        BlockHitResult sol = boss.level().clip(new ClipContext(haut, haut.add(0, -48, 0), ClipContext.Block.COLLIDER, ClipContext.Fluid.ANY, boss));
        return new Vec3(p.x, (sol.getType() == HitResult.Type.MISS ? p.y : sol.getLocation().y) + HAUTEUR_POSE, p.z);
    }

    /** Les déplacements du Seraphin : il en change toutes les 5 a 8 s (orbite, vague, montee, plongeon). Dans la Tour, c'est Combat qui decide de ses plongeons. */
    public static class Orbite extends Goal {
        private enum Mode { ORBITE, VAGUE, MONTEE, PLONGEON }

        private final Seraphin boss;
        private double angle;
        private double sens = 1;
        private Mode mode = Mode.ORBITE;
        private int duree = 100;
        private int etape = 0;              // minuteur du plongeon
        private boolean contact = false;    // le plongeon a deja touche sa cible
        private Vec3 marque = Vec3.ZERO;    // le Siege : le centre du cercle ou son plongeon va tomber

        public Orbite(Seraphin boss) {
            this.boss = boss;
            this.angle = boss.getRandom().nextDouble() * Math.PI * 2;
            this.setFlags(EnumSet.of(Flag.MOVE, Flag.LOOK));
        }

        @Override
        public boolean canUse() {
            LivingEntity c = boss.getTarget();
            return c != null && c.isAlive();
        }

        @Override
        public boolean requiresUpdateEveryTick() {
            return true;
        }

        private void choisirMode() {
            boolean p2 = boss.phase() == 2;
            int[] poids = p2 ? new int[] {15, 35, 15, 35} : new int[] {40, 30, 20, 10};       // orbite, vague, montee, plongeon
            if (boss.perche() != null) {
                poids[3] = 0;                   // le Siege : ses plongeons viennent de Combat
            }
            int tirage = boss.getRandom().nextInt(poids[0] + poids[1] + poids[2] + poids[3]);
            int i = 0;
            while (i < 3 && (tirage -= poids[i]) >= 0) {
                i++;
            }
            commencer(Mode.values()[i]);
        }

        private void commencer(Mode choisi) {
            mode = choisi;
            duree = 100 + boss.getRandom().nextInt(60);
            sens = boss.getRandom().nextBoolean() ? 1 : -1;
            etape = 0;
            contact = false;
            LOG.info("[Seraphin] deplacement : {}", mode);
        }

        @Override
        public void stop() {
            if (boss.perche() != null) {
                etape = 0;
                mode = Mode.ORBITE;
            }
        }

        /** Le Siege : il monte, un cercle suit sa cible puis se fige, et il fond dessus. Dedans on est touche ; dehors il s'ecrase et reste sonne. */
        private void pique(LivingEntity cible, double vol) {
            int fin = MONTEE_PIQUE + Reglages.PLONGEON_FIGE.get();
            duree = 100;                                    // aucun autre deplacement ne le coupe
            if (etape <= MONTEE_PIQUE) {
                marque = auSol(boss, boss.dansLArene(cible.position()));
            }
            if (etape == MONTEE_PIQUE + 1) {
                boss.playSound(SoundEvents.PHANTOM_SWOOP, 4.0F, 0.6F);
            }
            cercle(etape > MONTEE_PIQUE);
            Vec3 vers = marque.subtract(boss.position());
            if (etape <= fin) {
                allerVers(marque.add(0, HAUTEUR_PIQUE, 0), vol * 1.6);
            } else if (vers.length() > VITESSE_PIQUE && etape < fin + CHUTE_MAX) {
                boss.setDeltaMovement(vers.normalize().scale(VITESSE_PIQUE));
            } else {
                percuter();
            }
        }

        /** Blanc tant qu'il suit, rouge une fois fige ; force, pour se voir quel que soit le reglage des particules. */
        private void cercle(boolean fige) {
            if (etape % (fige ? 2 : 4) != 0) {
                return;
            }
            ServerLevel niveau = (ServerLevel) boss.level();
            ParticleOptions trait = fige ? ROUGE : ParticleTypes.CLOUD;
            for (ServerPlayer j : niveau.players()) {
                for (int i = 0; i < 32; i++) {
                    double a = i * Math.PI * 2 / 32;
                    niveau.sendParticles(j, trait, true, marque.x + Math.cos(a) * RAYON_PIQUE, marque.y - HAUTEUR_POSE + 0.2,
                            marque.z + Math.sin(a) * RAYON_PIQUE, 1, 0, 0, 0, 0);
                }
            }
        }

        private void percuter() {
            boolean touche = false;
            AABB colonne = new AABB(marque.x - RAYON_PIQUE, marque.y - 2, marque.z - RAYON_PIQUE, marque.x + RAYON_PIQUE, marque.y + 20, marque.z + RAYON_PIQUE);
            for (Player j : boss.level().getEntitiesOfClass(Player.class, colonne, p -> p.isAlive() && !p.isSpectator() && !p.isCreative())) {
                Vec3 loin = new Vec3(j.getX() - marque.x, 0, j.getZ() - marque.z);
                if (loin.length() <= RAYON_PIQUE) {
                    Vec3 dir = loin.lengthSqr() < 1.0E-4 ? new Vec3(1, 0, 0) : loin.normalize();
                    j.hurt(boss.sourceDegats(), Reglages.BALAYAGE_DEGATS.get().floatValue());
                    j.setDeltaMovement(dir.x * 1.4, 0.6, dir.z * 1.4);
                    j.hurtMarked = true;
                    touche = true;
                }
            }
            boss.playSound(touche ? SoundEvents.ENDER_DRAGON_FLAP : SoundEvents.ANVIL_LAND, 4.0F, 0.6F);
            LOG.info("[Seraphin] plongeon : {}", touche ? "touche" : "manque");
            if (!touche) {
                boss.finirLePlongeon(marque);
            }
            boss.setDeltaMovement(Vec3.ZERO);
            mode = Mode.ORBITE;
            duree = 60;
            etape = 0;
        }

        /** Se dirige vers `point` : acceleration proportionnelle a la distance, vitesse plafonnee a `vmax`. */
        private void allerVers(Vec3 point, double vmax) {
            Vec3 v = boss.getDeltaMovement().scale(0.85).add(point.subtract(boss.position()).scale(0.02));
            boss.setDeltaMovement(v.length() > vmax ? v.normalize().scale(vmax) : v);
        }

        @Override
        public void tick() {
            LivingEntity cible = boss.getTarget();
            if (cible == null) {
                return;
            }
            double vol = boss.getAttributeValue(Attributes.FLYING_SPEED);
            if (boss.commencerPlongeonDemande()) {
                commencer(Mode.PLONGEON);
            }
            if (boss.ailesLevees()) {                                      // il prepare son coup d'aile : il s'immobilise
                boss.setDeltaMovement(boss.getDeltaMovement().scale(0.6));
                etape = 0;
            } else if (boss.atterrissage() != null) {                       // le Siege : il se pose et n'en bouge plus
                Vec3 v = boss.atterrissage().subtract(boss.position()).scale(0.2);
                boss.setDeltaMovement(v.lengthSqr() < 0.001 ? Vec3.ZERO : v.length() > 1.0 ? v.normalize() : v);
                etape = 0;
            } else if (boss.perche() != null && boss.oeilOuvert()) {   // le Siege, pendant la charge : a sa perche (sans la depasser)
                Vec3 v = boss.perche().subtract(boss.position()).scale(0.12);
                boss.setDeltaMovement(v.length() > vol * 1.2 ? v.normalize().scale(vol * 1.2) : v);
                etape = 0;
            } else if (boss.aPortee()) {                            // apres le tir : il descend a hauteur du joueur, a 3 blocs, pour qu'on le frappe a l'epee
                Vec3 loin = boss.position().subtract(cible.position());
                Vec3 dir = new Vec3(loin.x, 0, loin.z);
                dir = dir.lengthSqr() < 1.0E-4 ? new Vec3(1, 0, 0) : dir.normalize();
                allerVers(cible.position().add(dir.scale(3.2)).add(0, -0.2, 0), vol * 1.2);
                etape = 0;
            } else if (boss.oeilOuvert()) {                         // pendant la charge du rayon : il garde ses distances, au-dessus et en face
                Vec3 loin = boss.position().subtract(cible.position());
                Vec3 dir = new Vec3(loin.x, 0, loin.z);
                dir = dir.lengthSqr() < 1.0E-4 ? new Vec3(1, 0, 0) : dir.normalize();
                allerVers(cible.position().add(dir.scale(9)).add(0, 4.5, 0), vol * 0.6);
                etape = 0;
            } else {
                if (--duree <= 0) {
                    choisirMode();
                }
                switch (mode) {
                    case ORBITE -> {
                        angle += 0.02 * sens;
                        allerVers(cible.position().add(Math.cos(angle) * 12, 9, Math.sin(angle) * 12), vol);
                    }
                    case VAGUE -> {                                 // le rayon et l'altitude ondulent : il ne cesse de monter, descendre et se rapprocher
                        angle += 0.045 * sens;
                        double r = 14 + 5 * Math.sin(angle * 1.5);
                        double h = 9 + 6 * Math.sin(angle * 2.3);
                        allerVers(cible.position().add(Math.cos(angle) * r, h, Math.sin(angle) * r), vol * 1.3);
                    }
                    case MONTEE -> {                                // haut dans le ciel, petit cercle : de la, les volees tombent sur les joueurs
                        angle += 0.03 * sens;
                        allerVers(cible.position().add(Math.cos(angle) * 7, 20, Math.sin(angle) * 7), vol * 1.1);
                    }
                    case PLONGEON -> {
                        etape++;
                        if (boss.perche() != null) {
                            pique(cible, vol);
                        } else if (etape < 30) {                    // il prend de la hauteur au-dessus du joueur
                            allerVers(cible.position().add(0, 18, 0), vol * 1.3);
                        } else if (etape < 55) {                    // puis fonce sur lui
                            Vec3 vers = cible.getBoundingBox().getCenter().subtract(boss.position());
                            boss.setDeltaMovement(vers.normalize().scale(1.25));
                            if (!contact && vers.length() < 3.5) {
                                contact = true;
                                boss.playSound(SoundEvents.ENDER_DRAGON_FLAP, 4.0F, 0.6F);
                                if (cible instanceof Player j && !j.isCreative() && !j.isSpectator()) {
                                    Vec3 dir = new Vec3(vers.x, 0, vers.z);
                                    dir = dir.lengthSqr() < 1.0E-4 ? new Vec3(1, 0, 0) : dir.normalize();
                                    j.hurt(boss.sourceDegats(), Reglages.BALAYAGE_DEGATS.get().floatValue());
                                    j.setDeltaMovement(dir.x * 1.4, 0.6, dir.z * 1.4);
                                    j.hurtMarked = true;
                                }
                            }
                        } else {
                            mode = Mode.ORBITE;                     // il repart en orbite
                            duree = 60;
                            etape = 0;
                        }
                    }
                }
            }
            boss.setEnPlongeon(etape > 0);
            Vec3 vers = cible.getBoundingBox().getCenter().subtract(boss.getEyePosition());
            float lacet = (float) (Math.toDegrees(Math.atan2(vers.z, vers.x)) - 90.0);
            float tangage = (float) -Math.toDegrees(Math.atan2(vers.y, Math.sqrt(vers.x * vers.x + vers.z * vers.z)));
            boss.setYRot(lacet);
            boss.yBodyRot = lacet;
            boss.yHeadRot = lacet;
            boss.setXRot(tangage);
        }
    }

    /** Enchaine les attaques : balayage si un joueur est tout pres, sinon rayon ou volee au hasard. */
    public static class Combat extends Goal {
        private enum Etat { ATTENTE, CHARGE, TIR }

        private final Seraphin boss;
        private Etat etat = Etat.ATTENTE;
        private int delai = 60;             // premier tir apres 3 s
        private int delaiBalayage = 0;
        private int preparation = 0;        // ticks avant le coup d'aile annonce
        private int delaiPlongeon = PREMIER_PLONGEON;   // le Siege : ticks d'attente avant le prochain plongeon
        private boolean dejaSonne = false;  // il a deja ete ecrase : plus besoin de dire comment
        private int minuteur = 0;
        private Vec3 point = Vec3.ZERO;     // ou le rayon va frapper ; un point et non une direction : le boss vole pendant la charge

        public Combat(Seraphin boss) {
            this.boss = boss;
        }

        @Override
        public boolean canUse() {
            LivingEntity c = boss.getTarget();
            return c != null && c.isAlive();
        }

        @Override
        public boolean requiresUpdateEveryTick() {
            return true;
        }

        @Override
        public void stop() {
            boss.setOeilOuvert(false);
            boss.setAPortee(false);
            boss.setAtterrissage(null);
            boss.setAilesLevees(false);
            boss.annulerPlongeon();
            boss.consommerChute();
            preparation = 0;
            etat = Etat.ATTENTE;
            delai = 40;
        }

        private ServerLevel niveau() {
            return (ServerLevel) boss.level();
        }

        @Override
        public void tick() {
            LivingEntity cible = boss.getTarget();
            if (cible == null) {
                return;
            }
            if (delaiBalayage > 0) {
                delaiBalayage--;
            }
            Vec3 chute = boss.consommerChute();
            if (chute != null && etat == Etat.ATTENTE && Reglages.SONNE.get() > 0) {
                sonne(chute);
                return;
            }
            switch (etat) {
                case ATTENTE -> {
                    if (boss.perche() != null && boss.enPlongeon()) {   // rien ne coupe son plongeon ; le suivant se compte apres
                        delaiPlongeon = SeraphinLogique.recharge(boss.phase(), Reglages.PLONGEON_DELAI.get());
                        return;
                    }
                    if (preparation > 0) {                          // il leve les ailes : rien d'autre avant le coup
                        annoncer();
                        if (--preparation == 0) {
                            frapper();
                        }
                        return;
                    }
                    if (boss.perche() != null) {
                        if (delaiPlongeon > 0) {
                            delaiPlongeon--;
                        } else if (boss.peutCouvrir(cible.position(), RAYON_PIQUE - 0.5)) {
                            boss.demanderPlongeon();
                            delaiPlongeon = SeraphinLogique.recharge(boss.phase(), Reglages.PLONGEON_DELAI.get());
                            if (!dejaSonne) {
                                dire("entity.donjon.seraphin.plonge");
                            }
                            return;
                        }
                    }
                    if (delaiBalayage == 0 && !boss.enPlongeon() && !joueursProches().isEmpty()) {
                        preparation = Reglages.BALAYAGE_PREVIENT.get();
                        if (preparation == 0) {
                            frapper();
                        } else {
                            boss.setAilesLevees(true);
                            boss.playSound(SoundEvents.BREEZE_CHARGE, 4.0F, 0.7F);
                        }
                        return;
                    }
                    if (delai > 0) {
                        delai--;
                    } else if (SeraphinLogique.rayonPermis(boss.phase(), boss.perche() != null) && boss.getRandom().nextFloat() < 0.6F) {
                        etat = Etat.CHARGE;
                        minuteur = Reglages.RAYON_CHARGE.get();
                        point = cible.getBoundingBox().getCenter();
                        boss.setOeilOuvert(true);
                        LOG.info("[Seraphin] rayon : charge (phase {})", boss.phase());
                        boss.playSound(SoundEvents.BEACON_ACTIVATE, 3.0F, 1.5F);
                    } else {
                        LOG.info("[Seraphin] volee de plumes (phase {})", boss.phase());
                        volee(cible);
                        delai = recharge();
                    }
                }
                case CHARGE -> {
                    if (minuteur > Reglages.RAYON_FIGE.get()) {   // ensuite il ne bouge plus : on peut sortir de la ligne
                        point = cible.getBoundingBox().getCenter();
                    }
                    Vec3 o = boss.getEyePosition();
                    Vec3 visee = point.subtract(o).normalize();
                    for (int i = 1; i <= 6; i++) {                // l'avertissement : des etincelles le long de la future ligne de tir
                        Vec3 p = o.add(visee.scale(i * 2.0));
                        niveau().sendParticles(ParticleTypes.END_ROD, p.x, p.y, p.z, 1, 0, 0, 0, 0);
                    }
                    if (--minuteur <= 0) {
                        tirer();
                        if (boss.perche() != null) {            // le Siege : son rayon ne le fait plus descendre
                            boss.setOeilOuvert(false);
                            etat = Etat.ATTENTE;
                            delai = recharge();
                        } else {
                            boss.setAPortee(true);
                            etat = Etat.TIR;
                            minuteur = Reglages.OEIL_OUVERT.get();
                        }
                    }
                }
                case TIR -> {
                    if (--minuteur <= 0) {
                        boss.setOeilOuvert(false);
                        boss.setAPortee(false);
                        boss.setAtterrissage(null);
                        etat = Etat.ATTENTE;
                        delai = recharge();
                    }
                }
            }
        }

        private int recharge() {
            return SeraphinLogique.recharge(boss.phase(), boss.perche() == null ? RECHARGE_BASE : RECHARGE_TOUR);
        }

        /** Son plongeon a manque : il reste ecrase a la place marquee, oeil ouvert. C'est la seule fenetre de la Tour. */
        private void sonne(Vec3 point) {
            LOG.info("[Seraphin] sonne : son plongeon a manque");
            boss.setAilesLevees(false);
            preparation = 0;
            boss.setOeilOuvert(true);
            boss.setAtterrissage(point);
            boss.playSound(SoundEvents.BEACON_DEACTIVATE, 3.0F, 1.2F);
            if (!dejaSonne) {
                dejaSonne = true;
                dire("entity.donjon.seraphin.sonne");
            }
            etat = Etat.TIR;
            minuteur = Reglages.SONNE.get();
        }

        /** Un sous-titre bref aux joueurs proches (la barre d'action est prise par l'objectif de la Tour). */
        private void dire(String cle) {
            for (ServerPlayer j : niveau().getPlayers(p -> p.distanceToSqr(boss) < 40 * 40)) {
                j.connection.send(new ClientboundSetTitlesAnimationPacket(5, 30, 10));
                j.connection.send(new ClientboundSetSubtitleTextPacket(Component.translatable(cle)));
                j.connection.send(new ClientboundSetTitleTextPacket(Component.empty()));
            }
        }

        private void frapper() {
            LOG.info("[Seraphin] balayage d'ailes");
            boss.setAilesLevees(false);
            balayage();
            delaiBalayage = boss.perche() == null ? RECHARGE_BALAYAGE : RECHARGE_BALAYAGE_TOUR;
        }

        /** Le cercle que son coup d'aile va balayer, dessine a la hauteur des joueurs pris dedans : reculer au-dela, c'est l'eviter. */
        private void annoncer() {
            if (preparation % 4 != 0) {
                return;
            }
            List<Player> proches = joueursProches();
            double y = (proches.isEmpty() ? boss.getY() : proches.get(0).getY()) + 0.2;
            for (int i = 0; i < 40; i++) {
                double a = i * Math.PI * 2 / 40;
                niveau().sendParticles(ParticleTypes.CLOUD, boss.getX() + Math.cos(a) * ANNEAU, y, boss.getZ() + Math.sin(a) * ANNEAU, 1, 0, 0, 0, 0);
            }
        }

        private List<Player> joueursProches() {
            return boss.level().getEntitiesOfClass(Player.class, boss.getBoundingBox().inflate(PORTEE_BALAYAGE),
                    p -> p.isAlive() && !p.isSpectator() && !p.isCreative() && p.distanceTo(boss) <= PORTEE_BALAYAGE + 1.5);
        }

        private void balayage() {
            boss.playSound(SoundEvents.ENDER_DRAGON_FLAP, 4.0F, 0.7F);
            for (Player p : joueursProches()) {
                Vec3 loin = p.position().subtract(boss.position());
                Vec3 dir = new Vec3(loin.x, 0, loin.z);
                dir = dir.lengthSqr() < 1.0E-4 ? new Vec3(1, 0, 0) : dir.normalize();
                p.hurt(boss.sourceDegats(), Reglages.BALAYAGE_DEGATS.get().floatValue());
                p.setDeltaMovement(dir.x * 1.6, 0.5, dir.z * 1.6);
                p.hurtMarked = true;
            }
            for (int i = 0; i < 24; i++) {
                double a = i * Math.PI * 2 / 24;
                niveau().sendParticles(ParticleTypes.CLOUD, boss.getX() + Math.cos(a) * 3, boss.getY() + 1.5, boss.getZ() + Math.sin(a) * 3, 1, 0, 0, 0, 0.2);
            }
        }

        private void volee(LivingEntity cible) {
            boss.playSound(SoundEvents.ENDER_DRAGON_FLAP, 3.0F, 1.4F);
            Vec3 vers = cible.getBoundingBox().getCenter().subtract(boss.getEyePosition()).normalize();
            for (double deg : SeraphinLogique.anglesEventail(5, 60)) {
                boss.level().addFreshEntity(new Plume(boss.level(), boss, vers.yRot((float) Math.toRadians(deg))));
            }
        }

        private void tirer() {
            LOG.info("[Seraphin] rayon : tir");
            boss.playSound(SoundEvents.ENDER_DRAGON_SHOOT, 4.0F, 0.8F);
            int n = SeraphinLogique.nombreRayons(boss.phase(), boss.perche() != null);
            Vec3 o = boss.getEyePosition();
            Vec3 visee = point.subtract(o).normalize();
            for (int i = 0; i < n; i++) {
                Vec3 dir = visee.yRot((float) Math.toRadians(i == 0 ? 0 : 8));
                Vec3 fin = boss.level().clip(new ClipContext(o, o.add(dir.scale(PORTEE_RAYON)), ClipContext.Block.COLLIDER, ClipContext.Fluid.NONE, boss)).getLocation();
                double longueur = o.distanceTo(fin);
                for (double d = 1; d <= longueur; d += 0.5) {
                    Vec3 p = o.add(dir.scale(d));
                    niveau().sendParticles(OR, p.x, p.y, p.z, 2, 0.1, 0.1, 0.1, 0);
                    niveau().sendParticles(ParticleTypes.END_ROD, p.x, p.y, p.z, 1, 0.05, 0.05, 0.05, 0);
                }
                AABB zone = new AABB(o, fin).inflate(1.0);
                for (Player p : boss.level().getEntitiesOfClass(Player.class, zone, j -> j.isAlive() && !j.isSpectator() && !j.isCreative())) {
                    if (distanceAuSegment(p.getBoundingBox().getCenter(), o, fin) <= 1.0) {
                        p.hurt(boss.sourceDegats(), Reglages.RAYON_DEGATS.get().floatValue());
                    }
                }
            }
        }
    }
}
