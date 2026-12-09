// [claude-build] Essais dans le jeu (./gradlew runGameTestServer) du Seraphin : ce que JUnit ne voit pas, le branchement des degats et ce que
// /summon et la sauvegarde relisent.
package fr.atelier.grappin;

import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;

import com.mojang.logging.LogUtils;
import org.slf4j.Logger;

import net.minecraft.core.BlockPos;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.DoubleTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.Tag;
import net.minecraft.tags.DamageTypeTags;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.entity.projectile.Arrow;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.EntityHitResult;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

@GameTestHolder(Grappin.MODID)
@PrefixGameTestTemplate(false)
public final class SeraphinGameTests {
    private static final Logger LOG = LogUtils.getLogger();

    private SeraphinGameTests() {
    }

    /** Fait apparaitre un Seraphin comme /summon : ses donnees sont relues, avec ou sans perche. */
    private static Seraphin invoque(GameTestHelper aide, boolean siege) {
        Seraphin boss = aide.spawnWithNoFreeWill(Grappin.SERAPHIN.get(), 1, 2, 1);
        CompoundTag donnees = new CompoundTag();
        boss.saveWithoutId(donnees);
        donnees.remove("NoGravity");
        if (siege) {
            donnees.put("Perche", liste(boss.position().add(0, 10, 0)));
        }
        boss.load(donnees);
        return boss;
    }

    private static ListTag liste(Vec3 p) {
        ListTag liste = new ListTag();
        liste.add(DoubleTag.valueOf(p.x));
        liste.add(DoubleTag.valueOf(p.y));
        liste.add(DoubleTag.valueOf(p.z));
        return liste;
    }

    private static void coup(Seraphin boss, Player joueur) {
        boss.invulnerableTime = 0;
        boss.hurt(boss.damageSources().playerAttack(joueur), 6.0F);
    }

    @GameTest(template = "vide")
    public static void relireSesDonneesNeLeFaitPasTomber(GameTestHelper aide) {
        aide.assertTrue(invoque(aide, false).isNoGravity(), "il a retrouve la gravite");
        aide.succeed();
    }

    private static void aPerdu(GameTestHelper aide, Seraphin boss, float vieAvant, float attendu, String message) {
        aide.assertTrue(Math.abs(vieAvant - boss.getHealth() - attendu) < 0.01F, message + " : il a perdu " + (vieAvant - boss.getHealth()));
    }

    private static void touche(Seraphin boss, DamageSource source, float montant) {
        boss.invulnerableTime = 0;
        boss.hurt(source, montant);
    }

    /** Tour des Souffles : tout ce qui fait des degats le blesse (Luca, 5/12), en entier, ailes fermees comprises (Luca, 8/12). Ailleurs, ailes fermees, en partie. */
    @GameTest(template = "vide")
    public static void auSiegeToutCeQuiFaitDesDegatsLeBlesse(GameTestHelper aide) {
        Seraphin boss = invoque(aide, true);
        Player joueur = aide.makeMockPlayer(GameType.SURVIVAL);
        var s = boss.damageSources();
        Map<String, DamageSource> sources = new LinkedHashMap<>();
        sources.put("epee", s.playerAttack(joueur));
        sources.put("fleche", s.arrow(EntityType.ARROW.create(aide.getLevel()), joueur));
        sources.put("magie", s.indirectMagic(joueur, joueur));
        sources.put("explosion", s.explosion(joueur, joueur));
        sources.put("brulure", s.onFire());
        sources.put("lave", s.lava());
        sources.put("cause inconnue", s.generic());
        for (boolean ouvert : new boolean[] {false, true}) {
            boss.setOeilOuvert(ouvert);
            sources.forEach((nom, source) -> {
                boss.setHealth(boss.getMaxHealth());
                touche(boss, source, 10);
                aPerdu(aide, boss, boss.getMaxHealth(), 10, nom + (ouvert ? " sur l'oeil ouvert" : " ailes fermees"));
            });
        }
        Seraphin ailleurs = invoque(aide, false);
        ailleurs.setOeilOuvert(false);
        touche(ailleurs, s.playerAttack(joueur), 10);
        aPerdu(aide, ailleurs, ailleurs.getMaxHealth(), 10 * Reglages.AILES_FERMEES.get().floatValue(), "hors de la Tour, ailes fermees");
        ailleurs.discard();
        boss.setHealth(boss.getMaxHealth());
        for (DamageSource decor : List.of(s.inWall(), s.drown(), s.cramming())) {
            touche(boss, decor, 10);
            aPerdu(aide, boss, boss.getMaxHealth(), 0, "l'arene seule l'a use (" + decor.getMsgId() + ")");
        }
        boss.kill();
        aide.assertTrue(boss.isDeadOrDying(), "/kill ne passe plus");
        aide.succeed();
    }

    /** « L'arc ne lui fait pas de degats » : une vraie fleche tiree sur lui, pas seulement sa source de degats. */
    @GameTest(template = "vide", batch = "siege_fleche", timeoutTicks = 100)
    public static void uneVraieFlecheLeBlesse(GameTestHelper aide) {
        forcerLesMorceaux(aide);
        Seraphin boss = invoque(aide, true);
        boss.moveTo(boss.getX(), boss.getY() + 40, boss.getZ());
        Arrow fleche = EntityType.ARROW.create(aide.getLevel());
        fleche.setPos(boss.getX(), boss.getEyeY(), boss.getZ() - 6);
        fleche.shoot(0, 0, 1, 3.0F, 0);
        aide.getLevel().addFreshEntity(fleche);
        aide.succeedWhen(() -> {
            aide.assertTrue(boss.getHealth() < boss.getMaxHealth(), "la fleche ne l'a pas blesse");
            boss.discard();
        });
    }

    /** Le datapack de la Tour ecrit ses points de vie dans l'invocation (mini-boss) : /summon relit bien ces donnees-la. */
    @GameTest(template = "vide", batch = "siege_vie", timeoutTicks = 100)
    public static void lInvocationDeLaTourFixeSesPointsDeVie(GameTestHelper aide) {
        forcerLesMorceaux(aide);
        Vec3 p = aide.absoluteVec(new Vec3(1.5, 42, 1.5));
        var serveur = aide.getLevel().getServer();
        serveur.getCommands().performPrefixedCommand(serveur.createCommandSourceStack().withLevel(aide.getLevel()).withSuppressedOutput(),
                String.format(Locale.ROOT, "summon donjon:seraphin %.2f %.2f %.2f", p.x, p.y, p.z)
                        + " {NoGravity:1b,attributes:[{id:\"minecraft:generic.max_health\",base:120d}],Health:120f}");
        aide.succeedWhen(() -> {
            var venus = aide.getLevel().getEntitiesOfClass(Seraphin.class, new AABB(p, p).inflate(3));
            aide.assertTrue(venus.size() == 1, venus.size() + " Seraphin invoque");
            Seraphin boss = venus.get(0);
            aide.assertTrue(boss.getMaxHealth() == 120 && boss.getHealth() == 120, boss.getHealth() + " / " + boss.getMaxHealth());
            boss.discard();
        });
    }

    private static final Vec3 CIBLE = new Vec3(1.5, 2, 1.5);           // le joueur, au sol
    private static final Vec3 PERCHE = CIBLE.add(0, 10, 0);

    /** Un Seraphin avec tout son comportement, parti de `depart`, qui vise un joueur factice sous sa perche (positions relatives a l'essai). */
    private static Seraphin auCombat(GameTestHelper aide, Vec3 depart) {
        return auCombat(aide, depart, CIBLE);
    }

    private static void forcerLesMorceaux(GameTestHelper aide) {
        ChunkPos c = new ChunkPos(aide.absolutePos(BlockPos.ZERO));
        for (int dx = -3; dx <= 3; dx++) {
            for (int dz = -3; dz <= 3; dz++) {
                aide.getLevel().setChunkForced(c.x + dx, c.z + dz, true);
            }
        }
    }

    private static Seraphin auCombat(GameTestHelper aide, Vec3 depart, Vec3 pieds) {
        forcerLesMorceaux(aide);                                                // il vole loin de la structure
        Seraphin boss = aide.spawn(Grappin.SERAPHIN.get(), 1, 2, 1);
        Vec3 d = aide.absoluteVec(depart);
        boss.moveTo(d.x, d.y, d.z);
        CompoundTag donnees = new CompoundTag();
        boss.saveWithoutId(donnees);
        donnees.put("Perche", liste(aide.absoluteVec(pieds.add(0, 10, 0))));
        boss.load(donnees);
        Player joueur = aide.makeMockPlayer(GameType.SURVIVAL);
        Vec3 sol = aide.absoluteVec(pieds);
        joueur.setPos(sol.x, sol.y, sol.z);
        boss.setTarget(joueur);
        return boss;
    }

    private static boolean arretePresDuSol(Seraphin boss, double sol) {
        return boss.getY() - sol < 3 && boss.getDeltaMovement().length() < 0.02;
    }

    /** Pose, il flotte a 0,9 bloc : plus bas, la moitie de son dessin (centre sur son oeil, a 1,5 bloc) passerait sous le sol. */
    private static void aPoseHauteur(GameTestHelper aide, Seraphin boss, double sol) {
        aide.assertTrue(Math.abs(boss.getY() - sol - 0.9) < 0.15, "pose a " + (boss.getY() - sol) + " bloc du sol au lieu de 0,9");
    }

    @GameTest(template = "vide")
    public static void sonOeilEstAuMilieuDeCeQuOnPeutToucher(GameTestHelper aide) {
        Seraphin boss = invoque(aide, false);
        double oeil = boss.getEyeY() - boss.getY();
        aide.assertTrue(Math.abs(oeil - boss.getBbHeight() / 2) < 0.01, "oeil a " + oeil + " sur " + boss.getBbHeight());
        aide.succeed();
    }

    /**
     * Joue le combat sans attendre le jeu, avec un joueur a 3 blocs qui recule hors de portee au tick `recule` (0 : jamais) ; dit a quel
     * tick le coup d'aile le blesse (-1 : jamais).
     */
    private static int coupDAile(GameTestHelper aide, int recule) {
        Seraphin boss = invoque(aide, false);
        boss.moveTo(boss.getX(), boss.getY() + 40, boss.getZ());
        Player joueur = aide.makeMockPlayer(GameType.SURVIVAL);
        joueur.setPos(boss.getX(), boss.getY(), boss.getZ() + 3);
        aide.getLevel().addFreshEntity(joueur);
        boss.setTarget(joueur);
        SeraphinAttaques.Combat combat = new SeraphinAttaques.Combat(boss);
        int touche = -1;
        for (int t = 1; t <= 40 && touche < 0; t++) {
            if (t == recule) {
                joueur.setPos(boss.getX(), boss.getY(), boss.getZ() + 12);
            }
            combat.tick();
            if (joueur.getHealth() < joueur.getMaxHealth()) {
                touche = t;
            }
        }
        joueur.discard();
        boss.discard();
        return touche;
    }

    @GameTest(template = "vide")
    public static void ilPrevientUneSecondeAvantSonCoupDAile(GameTestHelper aide) {
        int touche = coupDAile(aide, 0);
        aide.assertTrue(touche == 21, "coup d'aile au tick " + touche + " au lieu de 21");
        aide.assertTrue(coupDAile(aide, 15) == -1, "recule pendant l'avertissement, il est quand meme touche");
        aide.succeed();
    }

    /** Le combat de la Tour sur un dallage en l'air, plongeon demande tout de suite ; le joueur est dans le monde : le plongeon ne cherche que ceux-la. */
    private static Seraphin enPique(GameTestHelper aide, Vec3 pieds) {
        dallage(aide);
        Seraphin boss = auCombat(aide, pieds.add(9, 9, 0), pieds);
        Player joueur = (Player) boss.getTarget();
        joueur.setNoGravity(true);
        aide.getLevel().addFreshEntity(joueur);
        boss.demanderPlongeon();
        return boss;
    }

    private static void finir(GameTestHelper aide, Seraphin boss, Player joueur) {
        joueur.discard();
        boss.discard();
        aide.succeed();
    }

    /** Le cercle le suit pendant qu'il monte : s'ecarter trop tot ne sert a rien, il touche, et n'offre alors aucune fenetre. */
    @GameTest(template = "vide", batch = "siege_pique", timeoutTicks = 200)
    public static void sonPlongeonSuitPuisToucheEtNOffreRien(GameTestHelper aide) {
        Vec3 pieds = new Vec3(1.5, 31, 1.5);
        Seraphin boss = enPique(aide, pieds);
        Player joueur = (Player) boss.getTarget();
        long debut = aide.getTick();
        long[] touche = {-1};
        boolean[] fini = {false};
        aide.onEachTick(() -> {
            if (fini[0]) {
                return;
            }
            long t = aide.getTick() - debut;
            aide.assertTrue(!boss.oeilOuvert(), "l'oeil s'ouvre alors qu'il a touche");
            if (t == 20) {
                Vec3 p = aide.absoluteVec(pieds.add(5, 0, 0));
                joueur.setPos(p.x, p.y, p.z);
            }
            if (touche[0] < 0) {
                if (joueur.getHealth() < joueur.getMaxHealth()) {
                    touche[0] = t;
                    aide.assertTrue(t > 35, "touche avant meme d'avoir plonge : tick " + t);
                    LOG.info("[essai] plongeon : touche au tick {}", t);
                } else {
                    aide.assertTrue(t < 90, "le plongeon n'a pas touche un joueur reste dans le cercle");
                }
            } else if (t - touche[0] >= 30) {
                fini[0] = true;
                finir(aide, boss, joueur);
            }
        });
    }

    /** Le cercle fige, on en sort : il s'ecrase a la place marquee, oeil ouvert, immobile, et les coups portes du sol comptent. */
    @GameTest(template = "vide", batch = "siege_pique_rate", timeoutTicks = 400)
    public static void sonPlongeonRateIlResteSonneOeilOuvert(GameTestHelper aide) {
        Vec3 pieds = new Vec3(1.5, 31, 1.5);
        Seraphin boss = enPique(aide, pieds);
        Player joueur = (Player) boss.getTarget();
        Vec3 marque = aide.absoluteVec(pieds);
        float vie = boss.getHealth();
        long debut = aide.getTick();
        long[] ouvert = {-1};
        long[] pose = {-1};
        Vec3[] place = {null};
        boolean[] fini = {false};
        aide.onEachTick(() -> {
            if (fini[0]) {
                return;
            }
            long t = aide.getTick() - debut;
            if (t == 35) {
                Vec3 p = aide.absoluteVec(pieds.add(5, 0, 0));
                joueur.setPos(p.x, p.y, p.z);
            }
            if (ouvert[0] < 0) {
                aide.assertTrue(joueur.getHealth() == joueur.getMaxHealth(), "touche alors qu'il est sorti du cercle fige");
                if (boss.oeilOuvert()) {
                    ouvert[0] = t;
                } else {
                    aide.assertTrue(t < 90, "plongeon rate mais l'oeil ne s'ouvre pas");
                }
                return;
            }
            if (!boss.oeilOuvert()) {
                aide.assertTrue(pose[0] >= 0 && t - ouvert[0] >= Reglages.SONNE.get() - 2, "l'oeil se referme trop tot : " + (t - ouvert[0]));
                LOG.info("[essai] sonne {} ticks, pose au tick {} apres l'ouverture", t - ouvert[0], pose[0] - ouvert[0]);
                coup(boss, joueur);
                aPerdu(aide, boss, vie, 18, "ailes fermees, dans la Tour, le coup compte en entier (Luca, 8/12)");
                fini[0] = true;
                finir(aide, boss, joueur);
                return;
            }
            aide.assertTrue(t - ouvert[0] < Reglages.SONNE.get() + 5, "l'oeil reste ouvert bien trop longtemps");
            if (pose[0] < 0) {
                if (arretePresDuSol(boss, marque.y)) {
                    pose[0] = t;
                    place[0] = boss.position();
                    aPoseHauteur(aide, boss, marque.y);
                    double loin = Math.hypot(boss.getX() - marque.x, boss.getZ() - marque.z);
                    aide.assertTrue(loin < 1.0, "ecrase a " + loin + " blocs du point marque");
                    joueur.setOnGround(true);
                    coup(boss, joueur);
                    aPerdu(aide, boss, vie, 6, "un coup porte du sol n'a pas compte");
                    coup(boss, joueur);
                    aPerdu(aide, boss, vie, 12, "le deuxieme coup n'a pas compte");
                } else {
                    aide.assertTrue(t - ouvert[0] < 20, "sonne mais toujours en l'air : " + (boss.getY() - marque.y));
                }
                return;
            }
            aide.assertTrue(boss.position().distanceTo(place[0]) < 0.4, "il a bouge de " + boss.position().distanceTo(place[0]) + " une fois sonne");
        });
    }

    /** L'Aire a un bassin profond au milieu du combat : il s'ecrase a la surface, pas au fond ou l'on ne pourrait pas le frapper. */
    @GameTest(template = "vide", batch = "siege_eau", timeoutTicks = 100)
    public static void auDessusDuBassinIlSePoseSurLEau(GameTestHelper aide) {
        for (int x = -7; x <= 9; x++) {
            for (int z = -7; z <= 9; z++) {
                boolean bord = x == -7 || x == 9 || z == -7 || z == 9;
                aide.setBlock(new BlockPos(x, 25, z), Blocks.STONE);
                for (int y = 26; y <= 30; y++) {
                    aide.setBlock(new BlockPos(x, y, z), bord ? Blocks.STONE : Blocks.WATER);
                }
            }
        }
        Vec3 pieds = new Vec3(1.5, 31, 1.5);
        Seraphin boss = auCombat(aide, pieds.add(5, 9, 0), pieds);
        double hauteur = SeraphinAttaques.auSol(boss, aide.absoluteVec(pieds)).y - aide.absoluteVec(pieds).y;
        aide.assertTrue(hauteur > 0.5 && hauteur < 1.1, "il se poserait a " + hauteur + " bloc de la surface");
        boss.discard();
        aide.succeed();
    }

    /** Un Seraphin de la Tour tres haut (rien sur ses lignes de tir), sa cible a `loin` blocs, et seul son combat qu'on avance a la main. */
    private static Seraphin sansDeplacements(GameTestHelper aide, boolean tour, double loin) {
        Seraphin boss = invoque(aide, tour);
        boss.moveTo(boss.getX(), boss.getY() + 40, boss.getZ());
        Player joueur = aide.makeMockPlayer(GameType.SURVIVAL);
        joueur.setPos(boss.getX(), boss.getY(), boss.getZ() + loin);
        aide.getLevel().addFreshEntity(joueur);
        boss.setTarget(joueur);
        return boss;
    }

    private static int oterLesPlumes(GameTestHelper aide, Seraphin boss) {
        var plumes = aide.getLevel().getEntitiesOfClass(Plume.class, boss.getBoundingBox().inflate(8));
        plumes.forEach(Plume::discard);
        return plumes.size();
    }

    /** Ticks entre une volee de plumes et l'attaque suivante. */
    private static int pauseApresUneVolee(GameTestHelper aide, boolean tour) {
        Seraphin boss = sansDeplacements(aide, tour, 12);
        SeraphinAttaques.Combat combat = new SeraphinAttaques.Combat(boss);
        int volee = -1, pause = -1;
        for (int t = 1; t <= 3000 && pause < 0; t++) {
            boolean ouvert = boss.oeilOuvert();
            combat.tick();
            boss.annulerPlongeon();
            boolean plumes = oterLesPlumes(aide, boss) > 0;
            boolean charge = !ouvert && boss.oeilOuvert();
            if (volee >= 0 && (plumes || charge)) {
                pause = t - volee;
            } else if (plumes) {
                volee = t;
            }
        }
        boss.getTarget().discard();
        boss.discard();
        return pause;
    }

    @GameTest(template = "vide")
    public static void dansLaTourSesAttaquesSEnchainentDeuxFoisPlusVite(GameTestHelper aide) {
        int tour = pauseApresUneVolee(aide, true), ailleurs = pauseApresUneVolee(aide, false);
        aide.assertTrue(tour >= 45 && tour <= 48, "dans la Tour, " + tour + " ticks entre deux attaques");
        aide.assertTrue(ailleurs >= 90, "ailleurs il doit rester comme avant : " + ailleurs);
        aide.succeed();
    }

    @GameTest(template = "vide")
    public static void dansLaTourSonRayonNeLeFaitPlusDescendre(GameTestHelper aide) {
        Seraphin boss = sansDeplacements(aide, true, 12);
        boss.setHealth(boss.getMaxHealth() / 2);                   // son rayon n'arrive qu'en phase 2
        SeraphinAttaques.Combat combat = new SeraphinAttaques.Combat(boss);
        for (int t = 0; t < 3000 && !boss.oeilOuvert(); t++) {
            combat.tick();
            boss.annulerPlongeon();
        }
        aide.assertTrue(boss.oeilOuvert(), "aucun rayon");
        for (int i = 0; i < Reglages.RAYON_CHARGE.get(); i++) {
            combat.tick();
        }
        aide.assertTrue(!boss.oeilOuvert() && boss.atterrissage() == null, "apres son rayon il offre encore une fenetre");
        oterLesPlumes(aide, boss);
        boss.getTarget().discard();
        boss.discard();
        aide.succeed();
    }

    /** « Plongeon d'abord » (Luca, 8/12) : dans la Tour, en phase 1, plumes et plongeons seulement ; le rayon arrive en phase 2. */
    @GameTest(template = "vide", timeoutTicks = 100)
    public static void dansLaTourEnPhase1IlNeTireJamaisSonRayon(GameTestHelper aide) {
        Seraphin boss = sansDeplacements(aide, true, 12);
        SeraphinAttaques.Combat combat = new SeraphinAttaques.Combat(boss);
        int volees = 0;
        for (int t = 1; t <= 1500; t++) {
            combat.tick();
            boss.annulerPlongeon();
            volees += oterLesPlumes(aide, boss) > 0 ? 1 : 0;
            aide.assertTrue(!boss.oeilOuvert(), "un rayon en phase 1, au tick " + t);
        }
        aide.assertTrue(volees >= 10, "seulement " + volees + " volees en 75 s");
        boss.setHealth(boss.getMaxHealth() / 2);
        boolean rayon = false;
        for (int t = 1; t <= 1500 && !rayon; t++) {
            combat.tick();
            boss.annulerPlongeon();
            oterLesPlumes(aide, boss);
            rayon = boss.oeilOuvert();
        }
        aide.assertTrue(rayon, "aucun rayon en phase 2");
        boss.getTarget().discard();
        boss.discard();
        aide.succeed();
    }

    /** C'est le defaut vu en jeu : un rayon parti pendant le plongeon l'interrompait et doublait les fenetres. */
    @GameTest(template = "vide")
    public static void pendantSonPlongeonIlNeFaitRienDAutre(GameTestHelper aide) {
        Seraphin boss = sansDeplacements(aide, true, 3);
        Player joueur = (Player) boss.getTarget();
        SeraphinAttaques.Combat combat = new SeraphinAttaques.Combat(boss);
        boss.demanderPlongeon();
        for (int t = 1; t <= 200; t++) {
            combat.tick();
            aide.assertTrue(!boss.oeilOuvert() && !boss.ailesLevees() && oterLesPlumes(aide, boss) == 0, "une attaque pendant le plongeon, au tick " + t);
        }
        aide.assertTrue(joueur.getHealth() == joueur.getMaxHealth(), "le joueur est blesse pendant le plongeon");
        joueur.discard();
        boss.discard();
        aide.succeed();
    }

    private static boolean plongeEn(GameTestHelper aide, double loinDuCentre, int ticks) {
        Seraphin boss = sansDeplacements(aide, true, loinDuCentre);
        Player joueur = (Player) boss.getTarget();
        ListTag arene = new ListTag();
        for (double v : new double[] {boss.getX(), boss.getZ(), 13, boss.getY() + 17}) {
            arene.add(DoubleTag.valueOf(v));
        }
        CompoundTag donnees = new CompoundTag();
        boss.saveWithoutId(donnees);
        donnees.put("Arene", arene);
        boss.load(donnees);
        boss.setTarget(joueur);
        SeraphinAttaques.Combat combat = new SeraphinAttaques.Combat(boss);
        boolean plonge = false;
        for (int t = 1; t <= ticks && !plonge; t++) {
            combat.tick();
            plonge = boss.enPlongeon();
            oterLesPlumes(aide, boss);
        }
        joueur.discard();
        boss.discard();
        return plonge;
    }

    /** Son cercle de 3 blocs doit pouvoir couvrir la cible depuis l'arene : sinon rester au bord offrirait une fenetre sans bouger. */
    @GameTest(template = "vide")
    public static void ilPlongeToutSeulSaufSurQuiEstHorsDAtteinte(GameTestHelper aide) {
        aide.assertTrue(plongeEn(aide, 12, 200), "aucun plongeon en 10 s");
        aide.assertTrue(plongeEn(aide, 15, 200), "aucun plongeon sur un joueur que le cercle couvre encore");
        aide.assertTrue(!plongeEn(aide, 17, 600), "il plonge sur un joueur que son cercle ne peut pas atteindre");
        aide.succeed();
    }

    private static void dallage(GameTestHelper aide) {
        for (int x = -14; x <= 16; x++) {
            for (int z = -14; z <= 16; z++) {
                aide.setBlock(new BlockPos(x, 30, z), Blocks.STONE);
            }
        }
    }

    /** Les mats de la Couronne sont en diagonale de la perche, a 11 et 11 : il part au-dela de l'un d'eux, pile sur la diagonale. */
    @GameTest(template = "vide", batch = "siege_mat", timeoutTicks = 200)
    public static void unMatEntreLuiEtSaPercheNeLArretePas(GameTestHelper aide) {
        for (int y = 2; y <= 14; y++) {
            aide.setBlock(new BlockPos(12, y, 12), Blocks.QUARTZ_PILLAR);
        }
        Seraphin boss = auCombat(aide, PERCHE.add(15, -1, 15));
        boss.setOeilOuvert(true);
        aide.succeedWhen(() -> {
            double ecart = boss.position().distanceTo(boss.perche());
            aide.assertTrue(ecart < 1.5, "arrete a " + ecart + " blocs de sa perche");
            boss.discard();
        });
    }

    /** L'Aire de la Tour : sa cible au bord, il tournerait jusqu'a 26 blocs du centre ; son arene (relue avec ses donnees) le garde dedans. */
    @GameTest(template = "vide", batch = "siege_arene", timeoutTicks = 900)
    public static void sonAreneLeGardeDedansMemeAvecUneCibleAuBord(GameTestHelper aide) {
        Seraphin boss = auCombat(aide, PERCHE.add(10, -1, 0));
        Player joueur = (Player) boss.getTarget();
        Vec3 centre = aide.absoluteVec(CIBLE);
        double plafond = centre.y + 17;
        ListTag arene = new ListTag();
        for (double v : new double[] {centre.x, centre.z, 14, plafond}) {
            arene.add(DoubleTag.valueOf(v));
        }
        CompoundTag donnees = new CompoundTag();
        boss.saveWithoutId(donnees);
        donnees.put("Arene", arene);
        boss.load(donnees);
        CompoundTag relues = new CompoundTag();
        boss.saveWithoutId(relues);
        aide.assertTrue(relues.getList("Arene", Tag.TAG_DOUBLE).size() == 4, "l'arene n'est pas sauvegardee");
        boss.setTarget(joueur);
        boss.getRandom().setSeed(1L);
        joueur.setPos(centre.x + 14, centre.y, centre.z);
        double[] loin = {0}, haut = {0};
        aide.onEachTick(() -> {
            double d = Math.hypot(boss.getX() - centre.x, boss.getZ() - centre.z);
            loin[0] = Math.max(loin[0], d);
            haut[0] = Math.max(haut[0], boss.getY() - centre.y);
            aide.assertTrue(d <= 14.1, "sorti de son arene : " + d);
            aide.assertTrue(boss.getY() <= plafond + 0.1, "au-dessus de son plafond : " + (boss.getY() - centre.y));
            if (aide.getTick() >= 800) {
                LOG.info("[essai] arene : au plus loin {} blocs du centre, au plus haut {}", loin[0], haut[0]);
                boss.discard();
                aide.succeed();
            }
        });
    }

    /** Un joueur factice avec les points d'une armure complete en netherite (armure 20, robustesse 12). */
    private static Player enNetherite(GameTestHelper aide) {
        Player joueur = aide.makeMockPlayer(GameType.SURVIVAL);
        joueur.getAttribute(Attributes.ARMOR).setBaseValue(20);
        joueur.getAttribute(Attributes.ARMOR_TOUGHNESS).setBaseValue(12);
        return joueur;
    }

    private static float perdu(Player joueur) {
        return joueur.getMaxHealth() - joueur.getHealth();
    }

    /** L'armure compte contre lui ; sans armure ses coups restent entiers, en toute difficulte, et sans recul propre. */
    @GameTest(template = "vide")
    public static void sonArmureProtegeLeJoueur(GameTestHelper aide) {
        Seraphin boss = invoque(aide, false);
        aide.assertTrue(!boss.sourceDegats().scalesWithDifficulty(), "en Paisible ses degats tomberaient a zero");
        aide.assertTrue(boss.sourceDegats().is(DamageTypeTags.NO_KNOCKBACK), "ses coups repoussent au hasard");

        Player nu = aide.makeMockPlayer(GameType.SURVIVAL);
        nu.hurt(boss.sourceDegats(), 14.0F);
        aide.assertTrue(Math.abs(perdu(nu) - 14.0F) < 0.01F, "sans armure : " + perdu(nu) + " au lieu de 14");

        Player blinde = enNetherite(aide);
        blinde.hurt(boss.sourceDegats(), 14.0F);
        aide.assertTrue(Math.abs(perdu(blinde) - 4.37F) < 0.05F, "netherite complete : " + perdu(blinde) + " au lieu de 4,37");
        aide.succeed();
    }

    @GameTest(template = "vide")
    public static void sonArmureProtegeAussiDesPlumes(GameTestHelper aide) {
        Player blinde = enNetherite(aide);
        new Plume(aide.getLevel(), invoque(aide, false), new Vec3(1, 0, 0)).onHitEntity(new EntityHitResult(blinde));
        aide.assertTrue(perdu(blinde) > 0 && perdu(blinde) < 0.3F * Reglages.PLUME_DEGATS.get().floatValue(), "plume sur la netherite : " + perdu(blinde));
        aide.succeed();
    }

    /**
     * Joue une charge de rayon, sans attendre de ticks du jeu, sur un joueur factice a 12 blocs qui fait 4 blocs de cote juste avant le
     * `pas`-ieme tick de la charge, tandis que le boss en fait 5 juste avant le `pasBoss`-ieme (0 : ne bouge pas) ; dit s'il est touche.
     */
    private static boolean rayonTouche(GameTestHelper aide, int pas, int pasBoss) {
        Seraphin boss = invoque(aide, false);
        boss.moveTo(boss.getX(), boss.getY() + 40, boss.getZ());   // au-dessus de la structure d'essai et de ses barrieres, rien sur la ligne
        Player joueur = aide.makeMockPlayer(GameType.SURVIVAL);
        Vec3 place = boss.position().add(0, 0, 12);
        joueur.setPos(place.x, place.y, place.z);
        aide.getLevel().addFreshEntity(joueur);                    // le rayon ne touche que les joueurs presents dans le monde
        boss.setTarget(joueur);
        SeraphinAttaques.Combat combat = new SeraphinAttaques.Combat(boss);
        for (int i = 0; i < 2000 && !boss.oeilOuvert(); i++) {
            combat.tick();                                          // l'attente et les volees de plumes, jusqu'au rayon
        }
        aide.assertTrue(boss.oeilOuvert(), "aucun rayon");
        aide.assertTrue(joueur.getHealth() == joueur.getMaxHealth(), "blesse avant le rayon");
        for (int i = 1; i <= Reglages.RAYON_CHARGE.get(); i++) {
            if (i == pas) {
                joueur.setPos(place.x + 4, place.y, place.z);
            }
            if (i == pasBoss) {
                boss.setPos(boss.getX() + 5, boss.getY(), boss.getZ());
            }
            combat.tick();
        }
        boolean touche = joueur.getHealth() < joueur.getMaxHealth();
        aide.getLevel().getEntitiesOfClass(Plume.class, boss.getBoundingBox().inflate(8)).forEach(Plume::discard);
        joueur.discard();
        boss.discard();
        return touche;
    }

    /** Le rayon suit sa cible puis se fige une demi-seconde (10 ticks) avant de partir : sortir de sa ligne ensuite, c'est l'eviter. */
    @GameTest(template = "vide")
    public static void leRayonSeFigeUneDemiSecondeAvantDePartir(GameTestHelper aide) {
        int figeA = Reglages.RAYON_CHARGE.get() - 10;              // dernier tick de la charge ou il suit encore
        aide.assertTrue(rayonTouche(aide, 0, 0), "il manque un joueur immobile");
        aide.assertTrue(rayonTouche(aide, figeA, 0), "il ne suit pas jusqu'a la derniere demi-seconde");
        aide.assertTrue(!rayonTouche(aide, figeA + 1, 0), "il suit encore un joueur dans la derniere demi-seconde");
        aide.assertTrue(rayonTouche(aide, 0, figeA + 1), "il vole pendant la charge : le rayon doit quand meme aller au point fige");
        aide.succeed();
    }

    @GameTest(template = "vide")
    public static void sansPercheIlSeBatCommeAvant(GameTestHelper aide) {
        Seraphin boss = invoque(aide, false);
        float vie = boss.getHealth();
        boss.hurt(boss.damageSources().generic(), 20.0F);
        aide.assertTrue(Math.abs(boss.getHealth() - (vie - 6.0F)) < 0.01F, "ailes fermees : 30 % des degats, pas " + (vie - boss.getHealth()));
        float reste = boss.getHealth();
        touche(boss, boss.damageSources().lava(), 20.0F);
        aPerdu(aide, boss, reste, 0, "hors de la Tour il reste insensible au feu");
        aide.succeed();
    }
}
