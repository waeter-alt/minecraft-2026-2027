// [claude-build] Essais dans le jeu (./gradlew runGameTestServer) du Roc des Souffles, boss final de la Tour : ce que /summon et la
// sauvegarde relisent, ce qui le blesse (partout, ailes comprises) et ce qui ne l'use pas, ses pieces, sa barre et sa plume.
package fr.atelier.grappin;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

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
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.entity.projectile.Arrow;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.GameType;
import net.minecraft.world.phys.EntityHitResult;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.common.util.FakePlayerFactory;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

@GameTestHolder(Grappin.MODID)
@PrefixGameTestTemplate(false)
public final class RocGameTests {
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

    private static void forcerLesMorceaux(GameTestHelper aide) {
        ChunkPos c = new ChunkPos(aide.absolutePos(BlockPos.ZERO));
        for (int dx = -1; dx <= 1; dx++) {
            for (int dz = -1; dz <= 1; dz++) {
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
}
