// [claude-build] Essais dans le jeu (./gradlew runGameTestServer) du Roc des Souffles, boss final de la Tour : ce que /summon et la
// sauvegarde relisent, ce qui le blesse (partout, ailes comprises) et ce qui ne l'use pas, ses pieces, sa barre et sa plume ; puis sa
// chasse dans une Couronne reduite (pique, rafale, souffle sur les mats, choix de cible).
package fr.atelier.grappin;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

import com.mojang.logging.LogUtils;
import org.slf4j.Logger;

import net.minecraft.core.BlockPos;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.DoubleTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.entity.projectile.Arrow;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.GameRules;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.EntityHitResult;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.common.util.FakePlayerFactory;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

@GameTestHolder(Grappin.MODID)
@PrefixGameTestTemplate(false)
public final class RocGameTests {
    private static final Logger LOG = LogUtils.getLogger();
    private static final double RAYON = 22.4, PLAFOND = 16;

    private RocGameTests() {
    }

    /**
     * Un Roc comme le pose la Couronne (/summon) : 40 blocs au-dessus de l'essai (les barrieres du gabarit), avec son arene et ses
     * quatre mats, sans NoGravity dans ses donnees. `libre` : avec son comportement.
     */
    private static Roc invoque(GameTestHelper aide, boolean libre) {
        Roc roc = libre ? aide.spawn(Grappin.ROC.get(), 1, 2, 1) : aide.spawnWithNoFreeWill(Grappin.ROC.get(), 1, 2, 1);
        roc.moveTo(roc.getX(), roc.getY() + 40, roc.getZ());
        CompoundTag donnees = new CompoundTag();
        roc.saveWithoutId(donnees);
        donnees.remove("NoGravity");
        Vec3 c = roc.position();
        donnees.put("Arene", doubles(c.x, c.z, RAYON, c.y + PLAFOND));
        donnees.put("Mats", doubles(c.x + 11, c.y + 4, c.z + 11, c.x - 11, c.y + 4, c.z + 11,
                c.x - 11, c.y + 4, c.z - 11, c.x + 11, c.y + 4, c.z - 11));
        roc.load(donnees);
        return roc;
    }

    private static ListTag doubles(double... valeurs) {
        ListTag liste = new ListTag();
        for (double v : valeurs) {
            liste.add(DoubleTag.valueOf(v));
        }
        return liste;
    }

    /** Sans joueur, rien ne tourne hors des morceaux forces : ±2 couvre la Couronne reduite (31 blocs de large) ou que tombe l'essai. */
    private static void forcerLesMorceaux(GameTestHelper aide) {
        ChunkPos c = new ChunkPos(aide.absolutePos(BlockPos.ZERO));
        for (int dx = -2; dx <= 2; dx++) {
            for (int dz = -2; dz <= 2; dz++) {
                aide.getLevel().setChunkForced(c.x + dx, c.z + dz, true);
            }
        }
    }

    /** Remet le Roc a pleine vie, puis porte le coup a `cible` (lui ou une de ses pieces). */
    private static void touche(Roc roc, Entity cible, DamageSource source, float montant) {
        roc.setHealth(roc.getMaxHealth());
        roc.invulnerableTime = 0;
        cible.hurt(source, montant);
    }

    private static void aPerdu(GameTestHelper aide, Roc roc, float attendu, String message) {
        float perdu = roc.getMaxHealth() - roc.getHealth();
        aide.assertTrue(Math.abs(perdu - attendu) < 0.01F, message + " : il a perdu " + perdu + " au lieu de " + attendu);
    }

    /** Repli 2 des points de vigilance : /summon relit NoGravity (faux s'il manque), et l'etat du combat n'est pas sauvegarde. */
    @GameTest(template = "vide")
    public static void relireSesDonneesGardeToutSonEtat(GameTestHelper aide) {
        Roc roc = invoque(aide, false);
        aide.assertTrue(roc.isNoGravity(), "invoque sans NoGravity, il tombe");
        roc.setHealth(123);
        roc.setEtat(Roc.PERCHE);
        CompoundTag donnees = new CompoundTag();
        roc.saveWithoutId(donnees);
        donnees.remove("NoGravity");
        Roc relu = Grappin.ROC.get().create(aide.getLevel());
        relu.load(donnees);
        aide.assertTrue(relu.isNoGravity(), "relu, il a retrouve la gravite");
        aide.assertTrue(relu.getHealth() == 123, "relu avec " + relu.getHealth() + " PV au lieu de 123");
        aide.assertTrue(roc.arene() != null && Arrays.equals(roc.arene(), relu.arene()), "arene relue : " + Arrays.toString(relu.arene()));
        aide.assertTrue(relu.mats().length == 4 && Arrays.deepEquals(roc.mats(), relu.mats()), "mats relus : " + Arrays.deepToString(relu.mats()));
        aide.assertTrue(relu.etat() == Roc.VOL, "relu en etat " + relu.etat() + " : il doit reprendre son vol");
        Vec3 loin = relu.dansLArene(relu.position().add(30, 40, 0));
        double rayon = Math.hypot(loin.x - relu.arene()[0], loin.z - relu.arene()[1]);
        aide.assertTrue(rayon <= RAYON + 0.01 && loin.y <= relu.arene()[3] + 0.01, "dansLArene rend un point a " + rayon + " du centre, y " + loin.y);
        relu.discard();
        roc.discard();
        aide.succeed();
    }

    /** Pleins degats (Luca, 5/12) : chaque source, sur le corps comme sur chacune des six pieces. Au perchoir, chaque coup se compte. */
    @GameTest(template = "vide")
    public static void toutCeQuiFaitDesDegatsLeBlessePartout(GameTestHelper aide) {
        Roc roc = invoque(aide, false);
        Player joueur = aide.makeMockPlayer(GameType.SURVIVAL);
        var s = roc.damageSources();
        Map<String, DamageSource> sources = new LinkedHashMap<>();
        sources.put("epee", s.playerAttack(joueur));
        sources.put("fleche", s.arrow(EntityType.ARROW.create(aide.getLevel()), joueur));
        sources.put("magie", s.indirectMagic(joueur, joueur));
        sources.put("explosion", s.explosion(joueur, joueur));
        sources.put("brulure", s.onFire());
        sources.put("lave", s.lava());
        sources.put("cause inconnue", s.generic());
        List<Entity> cibles = new ArrayList<>();
        cibles.add(roc);
        cibles.addAll(List.of(roc.pieces()));
        aide.assertTrue(cibles.size() == 7, roc.pieces().length + " pieces au lieu de 6");
        for (int i = 0; i < cibles.size(); i++) {
            Entity cible = cibles.get(i);
            String ou = i == 0 ? "le corps" : "la piece " + (i - 1);
            sources.forEach((nom, source) -> {
                touche(roc, cible, source, 10);
                aPerdu(aide, roc, 10, nom + " sur " + ou);
            });
        }
        roc.remettreCoupsAuPerchoir();
        touche(roc, roc, s.playerAttack(joueur), 10);
        aide.assertTrue(roc.coupsAuPerchoir() == 0, "un coup recu en vol compte comme au perchoir");
        roc.setEtat(Roc.PERCHE);
        touche(roc, roc.pieces()[RocLogique.AILE_G_EXT], s.playerAttack(joueur), 10);
        touche(roc, roc, s.inWall(), 10);
        touche(roc, roc, sources.get("fleche"), 10);
        aide.assertTrue(roc.coupsAuPerchoir() == 2, roc.coupsAuPerchoir() + " coups comptes au perchoir au lieu de 2");
        roc.remettreCoupsAuPerchoir();
        aide.assertTrue(roc.coupsAuPerchoir() == 0, "le compte des coups ne se remet pas a zero");
        roc.kill();
        aide.assertTrue(roc.isDeadOrDying(), "/kill ne passe plus");
        aide.succeed();
    }

    /** Les mats, le plafond de la Couronne ou une chute ne l'usent pas tout seuls. */
    @GameTest(template = "vide")
    public static void leDecorNeLUsePas(GameTestHelper aide) {
        Roc roc = invoque(aide, false);
        var s = roc.damageSources();
        for (DamageSource decor : List.of(s.inWall(), s.drown(), s.cramming(), s.fall())) {
            touche(roc, roc, decor, 10);
            aPerdu(aide, roc, 0, "le decor seul l'a use (" + decor.getMsgId() + ")");
        }
        roc.discard();
        aide.succeed();
    }

    /** Un boss blesse puis laisse seul : ni disparu, ni soigne (morceaux forces : sans joueur, sinon rien ne tourne). */
    @GameTest(template = "vide", batch = "roc_patience", timeoutTicks = 460)
    public static void ilNeDisparaitNiNeSeSoigne(GameTestHelper aide) {
        forcerLesMorceaux(aide);
        Roc roc = invoque(aide, true);
        roc.setHealth(150);
        int depart = roc.tickCount;
        aide.runAtTickTime(400, () -> {
            aide.assertTrue(roc.isAlive() && !roc.isRemoved(), "il a disparu");
            aide.assertTrue(roc.tickCount - depart >= 390, "il n'a tourne que " + (roc.tickCount - depart) + " ticks : l'essai ne prouve rien");
            aide.assertTrue(roc.getHealth() == 150, roc.getHealth() + " PV au lieu de 150");
            roc.discard();
            aide.succeed();
        });
    }

    private static double[] ecart(Roc roc, int piece) {
        Entity p = roc.pieces()[piece];
        return new double[] {p.getX() - roc.getX(), p.getZ() - roc.getZ()};
    }

    /** Ailes depliees, le bout de l'aile droite est a 7,25 blocs de cote (regle de la tache 1) ; repliees, a 2,2 au plus. */
    @GameTest(template = "vide")
    public static void sesPiecesSuiventSesAiles(GameTestHelper aide) {
        Roc roc = invoque(aide, false);
        roc.setYRot(0);
        roc.setYBodyRot(0);
        roc.placerPieces(false);
        double[] d = ecart(roc, RocLogique.AILE_D_EXT);
        aide.assertTrue(Math.abs(d[0] + 7.25) < 0.1, "aile droite depliee, regard vers +z : " + d[0] + " en x au lieu de -7,25");
        roc.setYBodyRot(90);
        roc.placerPieces(false);
        d = ecart(roc, RocLogique.AILE_D_EXT);
        aide.assertTrue(Math.abs(d[1] + 7.25) < 0.1, "aile droite depliee, regard vers -x : " + d[1] + " en z au lieu de -7,25");
        roc.setYBodyRot(0);
        roc.placerPieces(true);
        d = ecart(roc, RocLogique.AILE_D_EXT);
        aide.assertTrue(Math.abs(d[0]) <= 2.2 + 0.1, "aile droite repliee a " + d[0] + " bloc de cote");
        roc.discard();
        aide.succeed();
    }

    /**
     * « L'arc ne lui fait pas de degats » (deja vu sur le Seraphin) : une vraie fleche, tiree le long de son flanc gauche, ne peut toucher
     * que le bout de son aile, loin de la boite du corps. Le corps part tourne d'un quart de tour : a chaque tick il se cale sur son cap,
     * sinon serveur et client ne placeraient pas les ailes au meme endroit.
     */
    @GameTest(template = "vide", batch = "roc_fleche", timeoutTicks = 100)
    public static void uneVraieFlecheToucheLeBoutDeSonAile(GameTestHelper aide) {
        forcerLesMorceaux(aide);
        Roc roc = invoque(aide, false);
        roc.setYRot(0);
        roc.setYBodyRot(90);
        roc.setYHeadRot(90);
        Arrow fleche = EntityType.ARROW.create(aide.getLevel());
        fleche.setPos(roc.getX() + 7.25, roc.getY() + 2.1, roc.getZ() - 7);
        fleche.shoot(0, 0, 1, 3.0F, 0);
        aide.getLevel().addFreshEntity(fleche);
        aide.succeedWhen(() -> {
            aide.assertTrue(roc.getHealth() < roc.getMaxHealth(), "la fleche n'a pas touche le bout de l'aile gauche");
            roc.discard();
        });
    }

    /** Repli 5 des points de vigilance : jamais de barre fantome quand le Roc est supprime. */
    @GameTest(template = "vide")
    public static void retirerLeRocVideSaBarre(GameTestHelper aide) {
        Roc roc = invoque(aide, false);
        ServerPlayer joueur = FakePlayerFactory.getMinecraft(aide.getLevel());
        roc.startSeenByPlayer(joueur);
        aide.assertTrue(roc.barre().getPlayers().contains(joueur), "le joueur ne voit pas sa barre");
        roc.discard();
        aide.assertTrue(roc.barre().getPlayers().isEmpty(), "barre fantome : " + roc.barre().getPlayers().size() + " joueur(s) la voient encore");
        aide.succeed();
    }

    @GameTest(template = "vide")
    public static void laPlumeDuRocBlesseAvecSonType(GameTestHelper aide) {
        Roc roc = invoque(aide, false);
        Player joueur = aide.makeMockPlayer(GameType.SURVIVAL);
        new PlumeRoc(aide.getLevel(), roc, new Vec3(1, 0, 0)).onHitEntity(new EntityHitResult(joueur));
        float perdu = joueur.getMaxHealth() - joueur.getHealth();
        aide.assertTrue(Math.abs(perdu - 6.0F) < 0.01F, "la plume a fait " + perdu + " au lieu de 6");
        DamageSource cause = joueur.getLastDamageSource();
        aide.assertTrue(cause != null && cause.is(Roc.DEGATS), "cause : " + (cause == null ? "aucune" : cause.getMsgId()));
        roc.discard();
        aide.succeed();
    }

    // ------------------------------------------------------------------ la chasse, dans une Couronne reduite
    //
    // Chaque essai a son propre lot : des essais d'un meme lot tournent cote a cote, et un Roc en chasse prendrait le joueur factice du
    // voisin. Les joueurs factices sont ajoutes au monde avant le Roc : ils bougent avant lui a chaque tick, et onEachTick lit donc la
    // poussee qu'il vient de leur donner, avant tout frottement.

    // Le dallage, 100 blocs au-dessus de l'essai : les essais voisins sont a 8 blocs, et un essai rate laisse son decor (hors du gabarit,
    // rien ne l'efface). Plus bas, il arretait le Seraphin des essais suivants.
    private static final int DALLE = 100;
    private static final int DEMI = 15;                          // 31 x 31 blocs
    private static final int ECART_MATS = 8;                     // la Couronne les a a ±11
    private static final int ANCRAGE = DALLE + 13, HUNE = ANCRAGE - 3;     // comme souffles_couronne.py : Y_ANCRE = Y1 + 13, hune 3 dessous
    private static final int[][] COINS = {{1, 1}, {-1, 1}, {-1, -1}, {1, -1}};

    /** Le decor d'un essai de chasse, et ce qu'il y a pose. */
    private static final class Decor {
        final GameTestHelper aide;
        final Vec3 centre;                                       // au milieu du dallage, a ras
        final double[][] mats = new double[4][];                 // les ancrages {x, y, z}, comme les donne la Couronne
        final List<Entity> poses = new ArrayList<>();

        Decor(GameTestHelper aide) {
            this.aide = aide;
            forcerLesMorceaux(aide);
            for (Entity reste : aide.getLevel().getEntitiesOfClass(Entity.class, zone(), e -> e instanceof Roc || e instanceof Player && !(e instanceof ServerPlayer))) {
                reste.discard();                                 // un essai rate plus tot a pu laisser un Roc en chasse, et ses joueurs factices
            }
            poser(Blocks.STONE, Blocks.QUARTZ_PILLAR, Blocks.SPRUCE_PLANKS);
            for (int i = 0; i < 4; i++) {
                Vec3 a = aide.absoluteVec(new Vec3(COINS[i][0] * ECART_MATS + 0.5, ANCRAGE, COINS[i][1] * ECART_MATS + 0.5));
                mats[i] = new double[] {a.x, a.y, a.z};
            }
            centre = aide.absoluteVec(new Vec3(0.5, DALLE + 1, 0.5));
        }

        private AABB zone() {
            return new AABB(aide.absolutePos(new BlockPos(0, DALLE, 0))).inflate(48);
        }

        private void poser(Block dallage, Block mat, Block hune) {
            for (int x = -DEMI; x <= DEMI; x++) {
                for (int z = -DEMI; z <= DEMI; z++) {
                    aide.setBlock(x, DALLE, z, dallage);
                }
            }
            for (int[] coin : COINS) {
                int mx = coin[0] * ECART_MATS, mz = coin[1] * ECART_MATS;
                for (int dx = -2; dx <= 2; dx++) {
                    for (int dz = -2; dz <= 2; dz++) {
                        aide.setBlock(mx + dx, HUNE, mz + dz, hune);
                    }
                }
                for (int y = DALLE + 1; y <= ANCRAGE; y++) {
                    aide.setBlock(mx, y, mz, mat);
                }
            }
        }

        Vec3 au(double dx, double dz) {
            return centre.add(dx, 0, dz);
        }

        /** Un point du dallage a l'oppose du mat : c'est le mat le plus loin de lui. */
        Vec3 oppose(int mat) {
            return new Vec3(centre.x - (mats[mat][0] - centre.x) / 2, centre.y, centre.z - (mats[mat][2] - centre.z) / 2);
        }

        /** `robuste` : 1000 PV, pour encaisser toutes ses attaques pendant un long essai. */
        Player joueur(GameType mode, Vec3 pieds, boolean robuste) {
            Player j = aide.makeMockPlayer(mode);
            j.setPos(pieds.x, pieds.y, pieds.z);
            if (robuste) {
                j.getAttribute(Attributes.MAX_HEALTH).setBaseValue(1000);
                j.setHealth(1000);
            }
            aide.getLevel().addFreshEntity(j);
            poses.add(j);
            return j;
        }

        /** Le Roc avec son comportement, comme le pose la Couronne : son arene (le dallage) et les quatre mats. */
        Roc roc(Vec3 ou) {
            Roc roc = aide.spawn(Grappin.ROC.get(), 1, 2, 1);
            roc.moveTo(ou.x, ou.y, ou.z);
            CompoundTag donnees = new CompoundTag();
            roc.saveWithoutId(donnees);
            donnees.remove("NoGravity");
            donnees.put("Arene", doubles(centre.x, centre.z, DEMI, centre.y + 34));
            double[] plats = new double[12];
            for (int i = 0; i < 4; i++) {
                System.arraycopy(mats[i], 0, plats, i * 3, 3);
            }
            donnees.put("Mats", doubles(plats));
            roc.load(donnees);
            poses.add(roc);
            return roc;
        }

        void finir() {
            poses.forEach(Entity::discard);
            aide.getLevel().getEntitiesOfClass(PlumeRoc.class, zone()).forEach(Entity::discard);
            poser(Blocks.AIR, Blocks.AIR, Blocks.AIR);
            aide.succeed();
        }
    }

    private static void epingler(Player j, Vec3 pieds) {
        j.setPos(pieds.x, pieds.y, pieds.z);
        j.setDeltaMovement(Vec3.ZERO);
        j.fallDistance = 0;
    }

    private static double horizontal(Vec3 a, Vec3 b) {
        return Math.hypot(a.x - b.x, a.z - b.z);
    }

    /** Un joueur au sol, rien d'impose : en 60 s au plus il va reprendre son souffle, pose sur le perchoir du mat le plus loin du joueur. */
    @GameTest(template = "vide", batch = "roc_cycle", timeoutTicks = 1300)
    public static void unCycleDeChasseFinitParUnSouffle(GameTestHelper aide) {
        Decor d = new Decor(aide);
        Vec3 pieds = d.au(3, 2);
        Player joueur = d.joueur(GameType.SURVIVAL, pieds, true);
        Roc roc = d.roc(d.centre.add(10, 11, 0));
        int loin = RocLogique.matLePlusLoin(d.mats, pieds.x, pieds.z);
        long debut = aide.getTick();
        boolean[] fini = {false};
        aide.onEachTick(() -> {
            if (fini[0]) {
                return;
            }
            epingler(joueur, pieds);
            if (roc.etat() == Roc.PERCHE && roc.chasse().enSouffle()) {      // pas l'attente au mat le plus proche pendant une trombe
                fini[0] = true;
                double[] p = RocLogique.perchoir(d.mats[loin], pieds.x, pieds.z);
                double ecart = roc.position().distanceTo(new Vec3(p[0], p[1], p[2]));
                LOG.info("[essai] Roc : premier souffle au tick {}, a {} bloc du perchoir attendu", aide.getTick() - debut, ecart);
                aide.assertTrue(aide.getTick() - debut <= 1200, "il ne s'est pose qu'au bout de " + (aide.getTick() - debut) + " ticks");
                aide.assertTrue(ecart < 0.5, "pose a " + ecart + " bloc du perchoir du mat le plus loin du joueur (n°" + loin + ")");
                d.finir();
            }
        });
    }

    /** Pour chacun des quatre mats : perche, son corps est a portee d'epee (3 blocs) de l'oeil d'un joueur que le grappin pose sur la hune. */
    @GameTest(template = "vide", batch = "roc_hune", timeoutTicks = 1200)
    public static void percheSonCorpsEstAPorteeDepuisLaHune(GameTestHelper aide) {
        Decor d = new Decor(aide);
        int[] mat = {0};
        Vec3[] pieds = {d.oppose(0)};
        Player joueur = d.joueur(GameType.SURVIVAL, pieds[0], true);
        Roc roc = d.roc(d.centre.add(0, 11, 0));
        roc.setTarget(joueur);
        roc.chasse().souffleSur(0);
        boolean[] fini = {false};
        aide.onEachTick(() -> {
            if (fini[0]) {
                return;
            }
            epingler(joueur, pieds[0]);
            if (roc.etat() != Roc.PERCHE) {
                return;
            }
            double[] a = RocLogique.arrivee(d.mats[mat[0]], pieds[0].x, pieds[0].z);
            Vec3 oeil = new Vec3(a[0], a[1] + joueur.getEyeHeight(), a[2]);
            double portee = Math.sqrt(roc.getBoundingBox().distanceToSqr(oeil));
            LOG.info("[essai] Roc perche sur le mat n°{} : son corps a {} bloc de l'oeil du joueur sur la hune", mat[0], portee);
            aide.assertTrue(portee <= 3, "mat n°" + mat[0] + " : son corps est a " + portee + " bloc de l'oeil du joueur pose sur la hune");
            if (++mat[0] == 4) {
                fini[0] = true;
                d.finir();
                return;
            }
            pieds[0] = d.oppose(mat[0]);
            epingler(joueur, pieds[0]);
            roc.chasse().souffleSur(mat[0]);
        });
    }

    /** Trois coups au perchoir : il s'envole dans les 10 ticks et projette le frappeur loin de l'axe du mat (il retombe de la hune). */
    @GameTest(template = "vide", batch = "roc_coups", timeoutTicks = 600)
    public static void troisCoupsAuPerchoirLeFontPartir(GameTestHelper aide) {
        Decor d = new Decor(aide);
        Vec3 attente = d.au(2, -5);
        Player frappeur = d.joueur(GameType.SURVIVAL, attente, true);
        Vec3 pieds = d.oppose(0);
        Player cible = d.joueur(GameType.SURVIVAL, pieds, true);
        Roc roc = d.roc(d.centre.add(0, 11, 0));
        roc.setTarget(cible);
        roc.chasse().souffleSur(0);
        double[] axe = d.mats[0];
        long[] pose = {-1};
        boolean[] fini = {false};
        aide.onEachTick(() -> {
            if (fini[0]) {
                return;
            }
            epingler(cible, pieds);
            if (pose[0] < 0) {
                epingler(frappeur, attente);
                if (roc.etat() != Roc.PERCHE) {
                    return;
                }
                Vec3 versAxe = new Vec3(axe[0] - roc.getX(), 0, axe[2] - roc.getZ()).normalize();     // le grappin pose de l'autre cote
                epingler(frappeur, new Vec3(axe[0] + versAxe.x * 1.2, axe[1] - 2, axe[2] + versAxe.z * 1.2));
                pose[0] = aide.getTick();
            }
            long t = aide.getTick() - pose[0];
            if (t <= 2) {
                aide.assertTrue(roc.etat() == Roc.PERCHE, "il n'est plus perche au coup n°" + (t + 1));
                roc.invulnerableTime = 0;
                roc.hurt(roc.damageSources().playerAttack(frappeur), 5);
                return;
            }
            if (roc.etat() == Roc.PERCHE) {
                aide.assertTrue(t <= 12, "toujours perche " + (t - 2) + " ticks apres le troisieme coup");
                return;
            }
            fini[0] = true;
            Vec3 dehors = new Vec3(frappeur.getX() - axe[0], 0, frappeur.getZ() - axe[2]).normalize();
            Vec3 v = frappeur.getDeltaMovement();
            double versDehors = v.x * dehors.x + v.z * dehors.z;
            LOG.info("[essai] Roc : envole {} ticks apres le 3e coup, frappeur projete a {} bloc/tick", t - 2, versDehors);
            aide.assertTrue(versDehors > 1, "le frappeur part a " + versDehors + " bloc/tick loin du mat (plus de 1 attendu)");
            d.finir();
        });
    }

    /** L'ombre se fige sous sa cible, qui en sort : elle ne perd rien. Son voisin, reste dans le cercle, perd 12 (sans armure). */
    @GameTest(template = "vide", batch = "roc_pique", timeoutTicks = 300)
    public static void lePiqueSEsquiveApresLeGel(GameTestHelper aide) {
        Decor d = new Decor(aide);
        Player vise = d.joueur(GameType.SURVIVAL, d.au(0, -2), false);
        Player voisin = d.joueur(GameType.SURVIVAL, d.au(1, -2), false);
        Roc roc = d.roc(d.centre.add(6, 11, 6));
        roc.setTarget(vise);
        roc.chasse().commencer(RocLogique.Attaque.PIQUE);
        boolean[] gele = {false}, fini = {false};
        long[] gelAu = {-1};
        aide.onEachTick(() -> {
            if (fini[0]) {
                return;
            }
            if (!gele[0]) {
                if (roc.etat() == Roc.PIQUE) {                 // il fond : l'ombre est figee, on sort du cercle
                    gele[0] = true;
                    gelAu[0] = aide.getTick();
                    epingler(vise, d.au(0, -9));
                }
                return;
            }
            if (roc.etat() == Roc.PIQUE) {
                return;
            }
            fini[0] = true;                                    // l'impact
            LOG.info("[essai] Roc : pique, impact {} ticks apres le gel", aide.getTick() - gelAu[0]);
            float perduVise = vise.getMaxHealth() - vise.getHealth(), perduVoisin = voisin.getMaxHealth() - voisin.getHealth();
            aide.assertTrue(perduVise == 0, "sorti du cercle apres le gel, il perd quand meme " + perduVise);
            aide.assertTrue(Math.abs(perduVoisin - Reglages.ROC_PIQUE_DEGATS.get()) < 0.01, "reste dans le cercle, il perd " + perduVoisin
                    + " au lieu de " + Reglages.ROC_PIQUE_DEGATS.get());
            d.finir();
        });
    }

    /** La rafale : au moment ou elle souffle, le joueur part a 1,2 bloc/tick au moins, loin du Roc, et finit 6 a 8 blocs plus loin (± 2). */
    @GameTest(template = "vide", batch = "roc_rafale", timeoutTicks = 300)
    public static void laRafalePousseLoinDuRoc(GameTestHelper aide) {
        Decor d = new Decor(aide);
        Player joueur = d.joueur(GameType.SURVIVAL, d.au(0, 0), false);
        Roc roc = d.roc(d.centre.add(8, 7, 0));
        roc.setTarget(joueur);
        roc.chasse().commencer(RocLogique.Attaque.RAFALE);
        boolean[] leve = {false}, fini = {false};
        Vec3[] depart = {null};
        long[] quand = {-1};
        aide.onEachTick(() -> {
            if (fini[0]) {
                return;
            }
            if (depart[0] == null) {
                if (roc.etat() == Roc.RAFALE) {
                    leve[0] = true;
                } else if (leve[0]) {                          // elle vient de souffler
                    Vec3 loin = new Vec3(joueur.getX() - roc.getX(), 0, joueur.getZ() - roc.getZ()).normalize();
                    Vec3 v = joueur.getDeltaMovement();
                    double versLoin = v.x * loin.x + v.z * loin.z;
                    LOG.info("[essai] Roc : la rafale pousse a {} bloc/tick", versLoin);
                    aide.assertTrue(versLoin >= 1.2, "la rafale le pousse a " + versLoin + " bloc/tick loin du Roc (1,2 au moins)");
                    float perdu = joueur.getMaxHealth() - joueur.getHealth();
                    aide.assertTrue(Math.abs(perdu - Reglages.ROC_RAFALE_DEGATS.get()) < 0.01, "la rafale fait " + perdu + " de degats");
                    depart[0] = joueur.position();
                    quand[0] = aide.getTick();
                }
                return;
            }
            if (aide.getTick() - quand[0] >= 40) {
                fini[0] = true;
                double parcouru = horizontal(joueur.position(), depart[0]);
                LOG.info("[essai] Roc : la rafale a pousse le joueur de {} blocs", parcouru);
                aide.assertTrue(parcouru >= 6 && parcouru <= 10, "la rafale l'a pousse de " + parcouru + " blocs (6 a 8 voulus)");
                d.finir();
            }
        });
    }

    /**
     * La trombe (fiche 4.25.0), chutes coupees comme dans la Tour : le vise sort du cercle fige et reste au sol ; son voisin, reste dedans,
     * monte de 20 blocs au moins, n'est plus vise en l'air, et perd de 18 a 30 en retombant ; un temoin lache d'aussi haut, sans trombe,
     * ne perd rien.
     */
    @GameTest(template = "vide", batch = "roc_trombe", timeoutTicks = 400)
    public static void laTrombeLanceCeuxDuCercleEtLaChuteBlesse(GameTestHelper aide) {
        Decor d = new Decor(aide);
        GameRules.BooleanValue chutes = aide.getLevel().getGameRules().getRule(GameRules.RULE_FALL_DAMAGE);
        boolean avant = chutes.get();
        chutes.set(false, aide.getLevel().getServer());
        Player vise = d.joueur(GameType.SURVIVAL, d.au(0, -2), true);
        Player voisin = d.joueur(GameType.SURVIVAL, d.au(1, -2), true);
        Player temoin = d.joueur(GameType.SURVIVAL, d.au(-6, 6).add(0, 27, 0), true);
        double sol = d.centre.y;
        Roc roc = d.roc(d.centre.add(8, 11, 0));
        roc.setTarget(vise);
        roc.chasse().commencer(RocLogique.Attaque.TROMBE);
        int annonce = Reglages.ROC_TROMBE_ANNONCE.get(), gel = annonce - Reglages.ROC_TROMBE_FIGE.get();
        long debut = aide.getTick();
        double[] sommet = {sol, sol};
        boolean[] fini = {false};
        aide.onEachTick(() -> {
            if (fini[0]) {
                return;
            }
            long t = aide.getTick() - debut;
            if (t == gel + 2) {
                epingler(vise, d.au(0, -9));                    // le cercle est fige : il en sort
            }
            sommet[0] = Math.max(sommet[0], vise.getY());
            sommet[1] = Math.max(sommet[1], voisin.getY());
            if (t == annonce + 10) {
                aide.assertTrue(RocTrombe.enLAir(voisin) && !roc.chasse().visable(voisin), "en l'air, le voisin est encore vise");
            }
            if (!(sommet[1] > sol + 5 && voisin.onGround() && temoin.onGround())) {
                return;
            }
            fini[0] = true;
            chutes.set(avant, aide.getLevel().getServer());
            float perduVoisin = voisin.getMaxHealth() - voisin.getHealth(), perduTemoin = temoin.getMaxHealth() - temoin.getHealth();
            LOG.info("[essai] Roc : trombe, le voisin monte de {} blocs et perd {} en retombant ; le temoin perd {}", sommet[1] - sol, perduVoisin, perduTemoin);
            aide.assertTrue(sommet[0] - sol < 1.5, "sorti du cercle, le vise est monte de " + (sommet[0] - sol));
            aide.assertTrue(sommet[1] - sol >= 20, "le voisin n'est monte que de " + (sommet[1] - sol) + " blocs");
            aide.assertTrue(perduVoisin >= 18 && perduVoisin <= 30, "en retombant, le voisin perd " + perduVoisin + " (18 a 30 voulus)");
            aide.assertTrue(perduTemoin == 0, "sans trombe, la chute coupee de la Tour blesse quand meme : " + perduTemoin);
            aide.assertTrue(!RocTrombe.enLAir(voisin), "retombe, le voisin reste marque");
            d.finir();
        });
    }

    /** En creatif, en spectateur ou en cinematique (etiquette cine), personne n'est vise pendant 10 s ; un joueur en survie l'est aussitot. */
    @GameTest(template = "vide", batch = "roc_cine", timeoutTicks = 400)
    public static void ilIgnoreCreatifSpectateurEtCine(GameTestHelper aide) {
        Decor d = new Decor(aide);
        Vec3 a = d.au(-2, 0), b = d.au(0, 2), c = d.au(2, 0), e = d.au(0, -3);
        Player createur = d.joueur(GameType.CREATIVE, a, false);
        Player spectateur = d.joueur(GameType.SPECTATOR, b, false);
        Player cine = d.joueur(GameType.SURVIVAL, c, false);
        cine.addTag("cine");
        Roc roc = d.roc(d.centre.add(6, 11, 0));
        long debut = aide.getTick();
        Player[] survivant = {null};
        boolean[] fini = {false};
        aide.onEachTick(() -> {
            if (fini[0]) {
                return;
            }
            epingler(createur, a);
            epingler(spectateur, b);
            epingler(cine, c);
            long t = aide.getTick() - debut;
            if (survivant[0] == null) {
                aide.assertTrue(roc.getTarget() == null, "au tick " + t + " il vise " + roc.getTarget());
                if (t >= 200) {
                    survivant[0] = d.joueur(GameType.SURVIVAL, e, false);
                }
                return;
            }
            epingler(survivant[0], e);
            if (roc.getTarget() == survivant[0]) {
                fini[0] = true;
                d.finir();
            } else {
                aide.assertTrue(t <= 260, "le joueur en survie n'est toujours pas vise " + (t - 200) + " ticks apres son arrivee");
            }
        });
    }

    /**
     * Repli 1 des points de vigilance : sa cible disparait pendant l'annonce du pique. Il ne fond pas dans le vide, et vise l'autre joueur
     * en 40 ticks au plus.
     */
    @GameTest(template = "vide", batch = "roc_cible", timeoutTicks = 300)
    public static void ilChangeDeCibleQuandLaSienneDisparait(GameTestHelper aide) {
        Decor d = new Decor(aide);
        Vec3 pa = d.au(-3, 0), pb = d.au(7, 5);
        Player premier = d.joueur(GameType.SURVIVAL, pa, true);
        Player autre = d.joueur(GameType.SURVIVAL, pb, true);
        Roc roc = d.roc(d.centre.add(0, 11, -8));
        roc.setTarget(premier);
        roc.chasse().commencer(RocLogique.Attaque.PIQUE);
        long debut = aide.getTick();
        long[] retire = {-1};
        boolean[] vu = {false}, fini = {false};
        aide.onEachTick(() -> {
            if (fini[0]) {
                return;
            }
            epingler(autre, pb);
            long t = aide.getTick() - debut;
            if (retire[0] < 0) {
                epingler(premier, pa);
                if (t >= 5) {                                  // l'ombre le suit encore : elle suit sa cible pendant 20 ticks
                    aide.assertTrue(roc.etat() != Roc.PIQUE, "il fond deja au tick " + t);
                    premier.discard();
                    retire[0] = t;
                }
                return;
            }
            long apres = t - retire[0];
            aide.assertTrue(roc.etat() != Roc.PIQUE, "il fond dans le vide " + apres + " ticks apres le depart de sa cible");
            vu[0] |= roc.getTarget() == autre;
            if (apres >= 40) {
                fini[0] = true;
                aide.assertTrue(vu[0], "40 ticks apres, il vise " + roc.getTarget() + " et non l'autre joueur");
                d.finir();
            }
        });
    }

    /**
     * Repli 3 des points de vigilance : sa cible part pendant un souffle. Il le finit, reste perche sur un mat sans minuterie et sans se
     * soigner, puis reprend la chasse des qu'un joueur arrive.
     */
    @GameTest(template = "vide", batch = "roc_attente", timeoutTicks = 800)
    public static void sansCibleIlAttendPercheSansSeSoigner(GameTestHelper aide) {
        Decor d = new Decor(aide);
        Vec3 pieds = d.oppose(1), ailleurs = d.au(4, -4);
        Player joueur = d.joueur(GameType.SURVIVAL, pieds, true);
        Roc roc = d.roc(d.centre.add(0, 11, 0));
        roc.setHealth(300);
        roc.setTarget(joueur);
        roc.chasse().souffleSur(1);
        int duree = Reglages.ROC_SOUFFLE_DUREE.get();
        long[] pose = {-1}, arrivee = {-1};
        Player[] nouveau = {null};
        boolean[] fini = {false};
        aide.onEachTick(() -> {
            if (fini[0]) {
                return;
            }
            long t = aide.getTick();
            if (pose[0] < 0) {
                epingler(joueur, pieds);
                if (roc.etat() == Roc.PERCHE) {
                    pose[0] = t;
                    joueur.discard();
                }
                return;
            }
            aide.assertTrue(roc.getHealth() == 300, "il a " + roc.getHealth() + " PV au lieu de 300");
            if (nouveau[0] == null) {
                if (t - pose[0] >= duree + 20) {
                    aide.assertTrue(roc.etat() == Roc.PERCHE, "souffle fini sans personne : etat " + roc.etat() + " au lieu de PERCHE");
                    double mat = Double.MAX_VALUE;
                    for (double[] m : d.mats) {
                        mat = Math.min(mat, Math.hypot(roc.getX() - m[0], roc.getZ() - m[2]));
                    }
                    aide.assertTrue(mat <= 2, "il attend a " + mat + " blocs du mat le plus proche");
                    nouveau[0] = d.joueur(GameType.SURVIVAL, ailleurs, true);
                    arrivee[0] = t;
                }
                return;
            }
            epingler(nouveau[0], ailleurs);
            if (roc.etat() != Roc.PERCHE) {
                fini[0] = true;
                d.finir();
            } else {
                aide.assertTrue(t - arrivee[0] <= 100, "toujours perche " + (t - arrivee[0]) + " ticks apres l'arrivee d'un joueur");
            }
        });
    }
}
