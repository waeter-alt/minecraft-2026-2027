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

    @GameTest(template = "vide")
    public static void auSiegeSeulUnPlongeonSurLOeilOuvertLeBlesse(GameTestHelper aide) {
        Seraphin boss = invoque(aide, true);
        Player joueur = aide.makeMockPlayer(GameType.SURVIVAL);
        float vie = boss.getHealth();

        boss.hurt(boss.damageSources().generic(), 20.0F);
        aide.assertTrue(boss.getHealth() == vie, "des degats sans joueur l'ont blesse");
        joueur.setOnGround(false);
        coup(boss, joueur);
        aide.assertTrue(boss.getHealth() == vie, "un coup sur l'oeil ferme l'a blesse");
        boss.setOeilOuvert(true);
        joueur.setOnGround(true);
        coup(boss, joueur);
        aide.assertTrue(boss.getHealth() == vie, "un coup porte depuis le sol l'a blesse");

        joueur.setOnGround(false);
        coup(boss, joueur);
        float attendu = vie - vie / 10.0F;
        aide.assertTrue(Math.abs(boss.getHealth() - attendu) < 0.01F, "un plongeon retire un dixieme : " + boss.getHealth());
        aide.assertTrue(!boss.oeilOuvert(), "l'oeil reste ouvert apres le plongeon");
        coup(boss, joueur);
        aide.assertTrue(Math.abs(boss.getHealth() - attendu) < 0.01F, "un second coup du meme passage a compte");

        boss.kill();
        aide.assertTrue(boss.isDeadOrDying(), "/kill ne passe plus");
        aide.succeed();
    }

    private static final Vec3 CIBLE = new Vec3(1.5, 2, 1.5);           // le joueur, au sol
    private static final Vec3 PERCHE = CIBLE.add(0, 10, 0);

    /** Un Seraphin avec tout son comportement, parti de `depart`, qui vise un joueur factice sous sa perche (positions relatives a l'essai). */
    private static Seraphin auCombat(GameTestHelper aide, Vec3 depart) {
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
        donnees.put("Perche", liste(aide.absoluteVec(PERCHE)));
        boss.load(donnees);
        Player joueur = aide.makeMockPlayer(GameType.SURVIVAL);
        Vec3 sol = aide.absoluteVec(CIBLE);
        joueur.setPos(sol.x, sol.y, sol.z);
        boss.setTarget(joueur);
        return boss;
    }

    /** Rien n'est force : il charge, monte a sa perche, un plongeon le touche, puis il recommence et y reste jusqu'a la fermeture de l'oeil. */
    @GameTest(template = "vide", batch = "siege_vol", timeoutTicks = 3000)
    public static void auSiegeIlTientSaPercheEtRecommenceApresUnPlongeon(GameTestHelper aide) {
        Seraphin boss = auCombat(aide, PERCHE.add(14, -1, 0));
        Player joueur = (Player) boss.getTarget();
        float vie = boss.getHealth();
        long[] ouvert = {-1};                      // instant ou l'oeil s'est ouvert
        long[] arrive = {-1};                      // instant ou il a atteint sa perche
        int[] passage = {0};
        aide.onEachTick(() -> {
            if (passage[0] == 2) {
                return;
            }
            aide.assertTrue(!boss.aPortee(), "au Siege il redescend a hauteur du joueur");
            long t = aide.getTick();
            if (!boss.oeilOuvert()) {
                if (ouvert[0] >= 0) {               // l'oeil s'est referme tout seul
                    aide.assertTrue(arrive[0] >= 0, "l'oeil s'est referme avant qu'il atteigne sa perche");
                    LOG.info("[essai] passage sans plongeon : {} ticks a la perche", t - arrive[0]);
                    aide.assertTrue(t - arrive[0] >= Reglages.OEIL_OUVERT.get(), "il n'est reste que " + (t - arrive[0]) + " ticks a la perche");
                    passage[0] = 2;
                    boss.discard();
                    aide.succeed();
                }
                return;
            }
            if (ouvert[0] < 0) {
                ouvert[0] = t;
            }
            double ecart = boss.position().distanceTo(boss.perche());
            if (arrive[0] < 0 && ecart < 1.5) {
                arrive[0] = t;
                LOG.info("[essai] perche atteinte {} ticks apres l'ouverture de l'oeil", t - ouvert[0]);
                if (passage[0] == 0) {
                    joueur.setOnGround(false);
                    coup(boss, joueur);
                    aide.assertTrue(Math.abs(boss.getHealth() - (vie - vie / 10.0F)) < 0.01F, "le plongeon n'a pas compte : " + boss.getHealth());
                    aide.assertTrue(!boss.oeilOuvert(), "l'oeil reste ouvert apres le plongeon");
                    passage[0] = 1;
                    ouvert[0] = -1;
                    arrive[0] = -1;
                }
            } else if (arrive[0] >= 0) {
                aide.assertTrue(ecart < 1.5, "il a quitte sa perche, oeil ouvert : " + ecart);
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
