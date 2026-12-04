// [claude-build] Essai dans le jeu (./gradlew runGameTestServer) du clic droit sur une roue a aubes : ce que le serveur en fait.
package fr.atelier.grappin;

import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.block.state.BlockState;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

@GameTestHolder(Grappin.MODID)
@PrefixGameTestTemplate(false)
public final class RoueGameTests {
    private RoueGameTests() {
    }

    @GameTest(template = "vide")
    public static void unClicLanceLaRoueSaufDeTropLoinOuVerrouillee(GameTestHelper aide) {
        BlockPos ici = new BlockPos(1, 2, 1);
        BlockState arretee = BuiltInRegistries.BLOCK.get(ResourceLocation.fromNamespaceAndPath(Grappin.MODID, "roue_aubes")).defaultBlockState();
        aide.setBlock(ici, arretee);
        BlockPos pos = aide.absolutePos(ici);
        Player joueur = aide.makeMockPlayer(GameType.ADVENTURE);

        joueur.moveTo(pos.getX() + 0.5, pos.getY(), pos.getZ() - 20);
        RoueAubes.cliquer(joueur, pos);
        aide.assertTrue(!aide.getBlockState(ici).getValue(RoueAubes.LANCEE), "un clic a 20 blocs l'a lancee");

        joueur.moveTo(pos.getX() + 0.5, pos.getY(), pos.getZ() - 9);       // le bord d'un bassin des soufflets
        RoueAubes.cliquer(joueur, pos);
        BlockState apres = aide.getBlockState(ici);
        aide.assertTrue(apres.getValue(RoueAubes.LANCEE) && apres.getValue(RoueAubes.ELAN) == RoueCalcul.DUREE, "le clic ne l'a pas lancee");

        aide.setBlock(ici, arretee.setValue(RoueAubes.FIXEE, true));
        RoueAubes.cliquer(joueur, pos);
        aide.assertTrue(!aide.getBlockState(ici).getValue(RoueAubes.LANCEE), "une roue verrouillee a change");
        aide.succeed();
    }
}
