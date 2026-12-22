// [claude-build] GameTests de la trouvaille : un coffre qui contient un objet de progression la joue (contenu mis de cote, couvercle ouvert, objet
// dans l'inventaire a la fin, coffre « trouve » ensuite) ; un coffre sans objet de progression, ou deja trouve, s'ouvre normalement.
package fr.atelier.grappin;

import net.minecraft.core.BlockPos;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.neoforged.neoforge.common.util.FakePlayerFactory;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

@GameTestHolder(Grappin.MODID)
@PrefixGameTestTemplate(false)
public final class TrouvailleGameTests {
    private static final BlockPos COFFRE = new BlockPos(1, 2, 1);

    private TrouvailleGameTests() {
    }

    private static CoffreRacinesEntite coffre(GameTestHelper aide, ItemStack... objets) {
        aide.setBlock(COFFRE, DonjonBlocs.COFFRE_RACINES.get());
        CoffreRacinesEntite c = (CoffreRacinesEntite) aide.getBlockEntity(COFFRE);
        for (int i = 0; i < objets.length; i++) {
            c.setItem(13 + i, objets[i]);
        }
        return c;
    }

    @GameTest(template = "vide", timeoutTicks = 200)
    public static void laCleArriveDansLInventaire(GameTestHelper aide) {
        CoffreRacinesEntite c = coffre(aide, new ItemStack(DonjonBlocs.CLE_VERTE.get()), new ItemStack(Items.ARROW, 5));
        aide.assertTrue(Trouvaille.estUneTrouvaille(c), "un coffre avec une cle ne joue pas la trouvaille");
        ServerPlayer joueur = FakePlayerFactory.getMinecraft(aide.getLevel());   // un faux joueur complet bute sur la synchro du mod accessories
        BlockPos devant = aide.absolutePos(new BlockPos(1, 2, 3));
        joueur.moveTo(devant.getX() + 0.5, devant.getY(), devant.getZ() + 0.5, 0, 0);
        Trouvaille.commencer(joueur, c);
        aide.assertTrue(Trouvaille.enCours(joueur), "la trouvaille n'a pas commence");
        aide.runAtTickTime(TrouvailleLogique.OUVERTURE + 2, () ->
                aide.assertBlockProperty(COFFRE, CoffreRacinesBloc.OPEN, true));
        aide.succeedWhen(() -> {
            aide.assertTrue(!Trouvaille.enCours(joueur), "la trouvaille dure encore");
            aide.assertTrue(joueur.getInventory().contains(new ItemStack(DonjonBlocs.CLE_VERTE.get())), "la cle n'est pas dans l'inventaire");
            aide.assertTrue(joueur.getInventory().countItem(Items.ARROW) == 5, "le reste du coffre n'a pas suivi");
            aide.assertBlockProperty(COFFRE, CoffreRacinesBloc.OPEN, false);
            aide.assertTrue(c.isEmpty(), "le contenu est reste dans le coffre");
            aide.assertTrue(!Trouvaille.estUneTrouvaille(c), "le coffre rejouerait la trouvaille");
        });
    }

    @GameTest(template = "vide")
    public static void coffreOrdinaire(GameTestHelper aide) {
        CoffreRacinesEntite c = coffre(aide, new ItemStack(Items.BREAD, 3));
        aide.assertTrue(!Trouvaille.estUneTrouvaille(c), "un coffre de pain joue la trouvaille");
        c.getPersistentData().putBoolean("trouvaille", true);
        aide.assertTrue(Trouvaille.estUneTrouvaille(c), "trouvaille:1b ne force pas la trouvaille");
        CoffreRacinesEntite d = coffre(aide, new ItemStack(Grappin.GRAPPIN.get()));
        d.getPersistentData().putBoolean("trouvee", true);
        aide.assertTrue(!Trouvaille.estUneTrouvaille(d), "trouvee:1b n'empeche pas la trouvaille");
        aide.succeed();
    }

    /** Un coffre de Minecraft (la base d'un joueur qui y range son grappin) s'ouvre normalement. */
    @GameTest(template = "vide")
    public static void coffreDeMinecraft(GameTestHelper aide) {
        aide.setBlock(COFFRE, net.minecraft.world.level.block.Blocks.CHEST);
        var c = (net.minecraft.world.level.block.entity.ChestBlockEntity) aide.getBlockEntity(COFFRE);
        c.setItem(0, new ItemStack(Grappin.GRAPPIN.get()));
        aide.assertTrue(!Trouvaille.estUneTrouvaille(c), "un coffre de Minecraft joue la trouvaille");
        aide.succeed();
    }

    /** La cape lestee de la Station est dans un casier, pas dans un coffre. */
    @GameTest(template = "vide")
    public static void casierDeLaCape(GameTestHelper aide) {
        aide.setBlock(COFFRE, DonjonBlocs.CASIER.get());
        CasierEntite c = (CasierEntite) aide.getBlockEntity(COFFRE);
        c.setItem(13, new ItemStack(Grappin.CAPE_LESTEE.get()));
        aide.assertTrue(Trouvaille.estUneTrouvaille(c), "le casier de la cape ne joue pas la trouvaille");
        aide.succeed();
    }

    /** Le datapack pose les coffres par commande : NeoForgeData passe bien dans les donnees du coffre. */
    @GameTest(template = "vide")
    public static void drapeauParCommande(GameTestHelper aide) {
        BlockPos p = aide.absolutePos(COFFRE);
        var serveur = aide.getLevel().getServer();
        serveur.getCommands().performPrefixedCommand(serveur.createCommandSourceStack().withSuppressedOutput().withPermission(4),
                "setblock " + p.getX() + " " + p.getY() + " " + p.getZ() + " donjon:coffre_racines{NeoForgeData:{trouvaille:1b},Items:[{Slot:0b,id:\"minecraft:bread\",count:1}]}");
        CoffreRacinesEntite c = (CoffreRacinesEntite) aide.getBlockEntity(COFFRE);
        aide.assertTrue(Trouvaille.estUneTrouvaille(c), "le drapeau trouvaille pose par commande est perdu");
        aide.succeed();
    }
}
