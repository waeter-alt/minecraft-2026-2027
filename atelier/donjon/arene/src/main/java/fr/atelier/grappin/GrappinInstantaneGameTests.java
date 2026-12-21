// [claude-build] Le grappin instantane (Crochet.lancer, Luca 2026-12-21 : « hitscan (trajet instant) ») : le crochet est accroche au point
// d'ancrage vise des le tir, jusqu'a la portee ; au-dela, ou sur un bloc ordinaire, il ne tient pas ; un ancrage frole compte toujours.
// Tirs a la verticale, vers le ciel au-dessus de la structure, pour ne pas toucher les autres tests.
package fr.atelier.grappin;

import java.util.UUID;

import com.mojang.authlib.GameProfile;

import net.minecraft.core.BlockPos;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.common.util.FakePlayerFactory;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

@GameTestHolder(Grappin.MODID)
@PrefixGameTestTemplate(false)
public final class GrappinInstantaneGameTests {
    private GrappinInstantaneGameTests() {
    }

    /** Un joueur au-dessus de la structure, le regard vers le haut ; l'ancrage pose « hauteur » blocs au-dessus de son oeil (decale de dx). */
    private static ServerPlayer tireur(GameTestHelper aide, String nom) {
        ServerPlayer j = FakePlayerFactory.get(aide.getLevel(), new GameProfile(UUID.nameUUIDFromBytes(nom.getBytes()), nom));
        Vec3 pied = Vec3.atBottomCenterOf(aide.absolutePos(new BlockPos(1, 2, 1)).above(8));   // au-dessus du plafond de barrieres de la structure
        j.moveTo(pied.x, pied.y, pied.z, 0.0F, -90.0F);
        return j;
    }

    private static BlockPos audessus(ServerPlayer j, int hauteur, int dx) {
        return BlockPos.containing(j.getEyePosition()).above(hauteur).east(dx);
    }

    private static void poser(GameTestHelper aide, BlockPos absolu, Block bloc) {
        aide.getLevel().setBlockAndUpdate(absolu, bloc.defaultBlockState());
    }

    private static void enlever(GameTestHelper aide, BlockPos absolu) {
        aide.getLevel().setBlockAndUpdate(absolu, Blocks.AIR.defaultBlockState());
    }

    private static boolean accroche(ServerPlayer j) {
        return Crochet.crochetsDe(j).stream().anyMatch(Crochet::estAccroche);
    }

    @GameTest(template = "vide")
    public static void accrocheDesLeTir(GameTestHelper aide) {
        ServerPlayer j = tireur(aide, "Grappin_A");
        BlockPos ancrage = audessus(j, 20, 0);
        poser(aide, ancrage, Grappin.ANCRAGE.get());
        aide.assertTrue(Crochet.lancer(aide.getLevel(), j), "le tir n'a pas tenu sur l'ancrage a 20 blocs");
        aide.assertTrue(accroche(j), "le crochet n'est pas accroche des le tir (il vole encore ?)");
        Crochet c = Crochet.crochetsDe(j).get(0);
        aide.assertTrue(c.position().distanceTo(Vec3.atCenterOf(ancrage)) < 1.0, "le crochet n'est pas sur l'ancrage : " + c.position());
        enlever(aide, ancrage);
        c.discard();
        aide.succeed();
    }

    @GameTest(template = "vide")
    public static void auDelaDeLaPorteeRien(GameTestHelper aide) {
        ServerPlayer j = tireur(aide, "Grappin_B");
        BlockPos ancrage = audessus(j, (int) Math.ceil(Reglages.PORTEE.get()) + 3, 0);
        poser(aide, ancrage, Grappin.ANCRAGE.get());
        aide.assertTrue(!Crochet.lancer(aide.getLevel(), j), "le crochet a tenu au-dela de la portee");
        aide.assertTrue(Crochet.crochetsDe(j).isEmpty(), "un crochet est reste en jeu");
        enlever(aide, ancrage);
        aide.succeed();
    }

    @GameTest(template = "vide")
    public static void blocOrdinaireNeTientPas(GameTestHelper aide) {
        ServerPlayer j = tireur(aide, "Grappin_C");
        BlockPos pierre = audessus(j, 12, 0);
        BlockPos ancrage = audessus(j, 18, 0);                              // cache derriere la pierre
        poser(aide, pierre, Blocks.STONE);
        poser(aide, ancrage, Grappin.ANCRAGE.get());
        aide.assertTrue(!Crochet.lancer(aide.getLevel(), j), "le crochet a tenu sur de la pierre, ou a traverse jusqu'a l'ancrage");
        aide.assertTrue(Crochet.crochetsDe(j).isEmpty(), "un crochet est reste en jeu");
        enlever(aide, pierre);
        enlever(aide, ancrage);
        aide.succeed();
    }

    /** Deux ancrages sur le trajet : le plus proche (frole) gagne sur un plus loin touche en plein, comme le vol d'avant (Cheminee du TUTO). */
    @GameTest(template = "vide")
    public static void lePlusProcheGagne(GameTestHelper aide) {
        ServerPlayer j = tireur(aide, "Grappin_E");
        BlockPos proche = audessus(j, 6, 1);
        BlockPos loin = audessus(j, 20, 0);
        poser(aide, proche, Grappin.ANCRAGE.get());
        poser(aide, loin, Grappin.ANCRAGE.get());
        aide.assertTrue(Crochet.lancer(aide.getLevel(), j), "le tir n'a pas tenu");
        Crochet c = Crochet.crochetsDe(j).get(0);
        aide.assertTrue(c.position().distanceTo(Vec3.atCenterOf(proche)) < 1.0, "le crochet a pris l'ancrage lointain : " + c.position());
        c.discard();
        enlever(aide, proche);
        enlever(aide, loin);
        aide.succeed();
    }

    @GameTest(template = "vide")
    public static void ancrageFroleAccroche(GameTestHelper aide) {
        ServerPlayer j = tireur(aide, "Grappin_D");
        BlockPos ancrage = audessus(j, 15, 1);                              // un bloc a cote de la ligne de visee
        poser(aide, ancrage, Grappin.ANCRAGE.get());
        aide.assertTrue(Crochet.lancer(aide.getLevel(), j), "l'aide a la visee ne prend plus l'ancrage frole");
        aide.assertTrue(accroche(j), "le crochet n'est pas accroche");
        Crochet.crochetsDe(j).forEach(Crochet::discard);
        enlever(aide, ancrage);
        aide.succeed();
    }
}
