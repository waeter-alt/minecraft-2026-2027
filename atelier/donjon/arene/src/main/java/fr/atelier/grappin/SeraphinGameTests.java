// [claude-build] Essais dans le jeu (./gradlew runGameTestServer) du Seraphin : ce que JUnit ne voit pas, le branchement des degats et ce que
// /summon et la sauvegarde relisent.
package fr.atelier.grappin;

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
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.block.Blocks;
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

    @GameTest(template = "vide")
    public static void auSiegeChaqueCoupDEpeeSurLOeilOuvertCompte(GameTestHelper aide) {
        Seraphin boss = invoque(aide, true);
        Player joueur = aide.makeMockPlayer(GameType.SURVIVAL);
        float vie = boss.getHealth();

        boss.hurt(boss.damageSources().generic(), 20.0F);
        aPerdu(aide, boss, vie, 0, "des degats sans joueur l'ont blesse");
        joueur.setOnGround(true);
        coup(boss, joueur);
        aPerdu(aide, boss, vie, 0, "un coup sur l'oeil ferme l'a blesse");

        boss.setOeilOuvert(true);
        boss.invulnerableTime = 0;
        boss.hurt(boss.damageSources().explosion(joueur, joueur), 20.0F);
        aPerdu(aide, boss, vie, 0, "autre chose qu'une arme en main l'a blesse");
        coup(boss, joueur);
        aPerdu(aide, boss, vie, 6, "un coup porte depuis le sol n'a pas compte");
        coup(boss, joueur);
        aPerdu(aide, boss, vie, 12, "le deuxieme coup n'a pas compte");
        aide.assertTrue(boss.oeilOuvert(), "l'oeil se referme au premier coup");
        joueur.setOnGround(false);
        coup(boss, joueur);
        aPerdu(aide, boss, vie, 18, "un coup porte en plongeant n'a pas compte");

        boss.kill();
        aide.assertTrue(boss.isDeadOrDying(), "/kill ne passe plus");
        aide.succeed();
    }

    private static final Vec3 CIBLE = new Vec3(1.5, 2, 1.5);           // le joueur, au sol
    private static final Vec3 PERCHE = CIBLE.add(0, 10, 0);

    /** Un Seraphin avec tout son comportement, parti de `depart`, qui vise un joueur factice sous sa perche (positions relatives a l'essai). */
    private static Seraphin auCombat(GameTestHelper aide, Vec3 depart) {
        return auCombat(aide, depart, CIBLE);
    }

    private static Seraphin auCombat(GameTestHelper aide, Vec3 depart, Vec3 pieds) {
        ChunkPos c = new ChunkPos(aide.absolutePos(BlockPos.ZERO));
        for (int dx = -3; dx <= 3; dx++) {
            for (int dz = -3; dz <= 3; dz++) {
                aide.getLevel().setChunkForced(c.x + dx, c.z + dz, true);       // il vole loin de la structure
            }
        }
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

    /** Un plongeon, dans la Tour : qu'il touche ou non, il reste ensuite pose, oeil ouvert, et les coups comptent. */
    @GameTest(template = "vide", batch = "siege_plongeon", timeoutTicks = 3000)
    public static void apresSonPlongeonIlResteSonneOeilOuvert(GameTestHelper aide) {
        dallage(aide);
        Vec3 pieds = new Vec3(1.5, 31, 1.5);
        Seraphin boss = auCombat(aide, pieds.add(9, 9, 0), pieds);
        Player joueur = (Player) boss.getTarget();
        boss.goalSelector.getAvailableGoals().forEach(g -> {
            if (g.getGoal() instanceof SeraphinAttaques.Orbite orbite) {
                orbite.commencer(SeraphinAttaques.Orbite.Mode.PLONGEON);
            }
        });
        double sol = aide.absoluteVec(pieds).y;
        float vie = boss.getHealth();
        long debut = aide.getTick();
        long[] ouvert = {-1};
        long[] pose = {-1};
        boolean[] fini = {false};
        aide.onEachTick(() -> {
            if (fini[0]) {
                return;
            }
            joueur.setHealth(joueur.getMaxHealth());
            long t = aide.getTick();
            if (ouvert[0] < 0) {
                if (boss.oeilOuvert()) {
                    ouvert[0] = t;
                } else {
                    aide.assertTrue(t - debut < 58, "plongeon fini sans que l'oeil s'ouvre");   // son premier rayon : pas avant 60
                }
                return;
            }
            if (!boss.oeilOuvert()) {
                aide.assertTrue(pose[0] >= 0 && t - pose[0] >= 40, "l'oeil se referme trop tot");
                LOG.info("[essai] sonne {} ticks au sol", t - pose[0]);
                fini[0] = true;
                boss.discard();
                aide.succeed();
                return;
            }
            if (pose[0] < 0) {
                if (arretePresDuSol(boss, sol)) {
                    pose[0] = t;
                    aPoseHauteur(aide, boss, sol);
                    joueur.setOnGround(true);
                    coup(boss, joueur);
                    aPerdu(aide, boss, vie, 6, "un coup sur le boss sonne n'a pas compte");
                } else {
                    aide.assertTrue(t - ouvert[0] < 60, "sonne mais toujours en l'air : " + (boss.getY() - sol));
                }
            } else {
                aide.assertTrue(t - pose[0] < 70, "l'oeil reste ouvert bien trop longtemps apres le plongeon");
            }
        });
    }

    /** L'Aire a un bassin profond au milieu du combat : il se pose a la surface, pas au fond ou l'on ne pourrait pas le frapper. */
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
        boss.finirLePlongeon();
        new SeraphinAttaques.Combat(boss).tick();           // le plongeon fini : il choisit ou se poser
        double hauteur = boss.atterrissage().y - aide.absoluteVec(pieds).y;
        aide.assertTrue(hauteur > 0.5 && hauteur < 1.1, "il se poserait a " + hauteur + " bloc de la surface");
        boss.discard();
        aide.succeed();
    }

    private static void dallage(GameTestHelper aide) {
        for (int x = -14; x <= 16; x++) {
            for (int z = -14; z <= 16; z++) {
                aide.setBlock(new BlockPos(x, 30, z), Blocks.STONE);
            }
        }
    }

    /**
     * Rien n'est force : il charge, tire, puis se pose pres du joueur et n'en bouge plus tant que l'oeil est ouvert, meme quand le
     * joueur vient contre lui ; les coups portes du sol comptent. Sur un dallage en l'air, a l'ecart des barrieres de la structure d'essai.
     */
    @GameTest(template = "vide", batch = "siege_vol", timeoutTicks = 3000)
    public static void auSiegeApresSonRayonIlSePoseEtNeBougePlus(GameTestHelper aide) {
        dallage(aide);
        Vec3 pieds = new Vec3(1.5, 31, 1.5);
        Seraphin boss = auCombat(aide, pieds.add(9, 9, 0), pieds);
        Player joueur = (Player) boss.getTarget();
        double sol = aide.absoluteVec(pieds).y;
        float vie = boss.getHealth();
        long[] ouvert = {-1};                       // instant ou l'oeil s'est ouvert
        long[] pose = {-1};                         // instant ou il a touche le sol
        Vec3[] place = {null};
        boolean[] fini = {false};
        aide.onEachTick(() -> {
            if (fini[0]) {
                return;
            }
            joueur.setHealth(joueur.getMaxHealth());      // ses plongeons d'attaque ne doivent pas finir l'essai
            long t = aide.getTick();
            if (!boss.oeilOuvert()) {
                if (ouvert[0] >= 0) {
                    aide.assertTrue(pose[0] >= 0, "l'oeil s'est referme sans qu'il se soit pose");
                    LOG.info("[essai] au sol {} ticks", t - pose[0]);
                    aide.assertTrue(t - pose[0] >= 80, "il n'est reste que " + (t - pose[0]) + " ticks au sol");
                    coup(boss, joueur);
                    aPerdu(aide, boss, vie, 12, "un coup apres la fermeture de l'oeil a compte");
                    fini[0] = true;
                    boss.discard();
                    aide.succeed();
                }
                return;
            }
            if (ouvert[0] < 0) {
                ouvert[0] = t;
            }
            if (pose[0] < 0) {
                if (arretePresDuSol(boss, sol)) {
                    pose[0] = t;
                    place[0] = boss.position();
                    aPoseHauteur(aide, boss, sol);
                    double loin = Math.hypot(boss.getX() - joueur.getX(), boss.getZ() - joueur.getZ());
                    LOG.info("[essai] pose {} ticks apres l'ouverture de l'oeil, a {} blocs du joueur", t - ouvert[0], loin);
                    aide.assertTrue(loin > 3 && loin < 6, "pose a " + loin + " blocs du joueur");
                } else {
                    aide.assertTrue(t - ouvert[0] < 90, "toujours en l'air " + (t - ouvert[0]) + " ticks apres l'ouverture de l'oeil : " + (boss.getY() - sol));
                }
                return;
            }
            aide.assertTrue(boss.position().distanceTo(place[0]) < 0.4, "il a bouge de " + boss.position().distanceTo(place[0]) + " une fois pose");
            if (t == pose[0] + 20) {
                joueur.setPos(place[0].x + 2.0, sol, place[0].z);        // le joueur vient contre lui
            } else if (t == pose[0] + 30) {
                joueur.setOnGround(true);
                coup(boss, joueur);
                aPerdu(aide, boss, vie, 6, "un coup porte du sol n'a pas compte");
            } else if (t == pose[0] + 45) {
                coup(boss, joueur);
                aPerdu(aide, boss, vie, 12, "le deuxieme coup n'a pas compte");
            }
        });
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
        aide.succeed();
    }
}
