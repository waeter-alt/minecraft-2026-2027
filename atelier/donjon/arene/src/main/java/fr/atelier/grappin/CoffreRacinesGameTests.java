// [claude-build] GameTests du coffre des racines (Donjon Suspendu) : il se pose et se remplit par commande comme le coffre de Minecraft (le datapack
// en depend pour les cles et le grappin), garde le butin pas encore tire, s'ouvre et se referme avec les joueurs, et rend son contenu si on le casse.
package fr.atelier.grappin;

import net.minecraft.core.BlockPos;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.GameType;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

@GameTestHolder(Grappin.MODID)
@PrefixGameTestTemplate(false)
public final class CoffreRacinesGameTests {
    private CoffreRacinesGameTests() {
    }

    private static void commande(GameTestHelper aide, String texte) {
        var serveur = aide.getLevel().getServer();
        serveur.getCommands().performPrefixedCommand(serveur.createCommandSourceStack().withSuppressedOutput().withPermission(4), texte);
    }

    /** Comme le datapack : setblock avec Items, le coffre garde la cle dans sa case 13 et regarde ou on lui dit. */
    @GameTest(template = "vide")
    public static void poseParCommande(GameTestHelper aide) {
        BlockPos p = aide.absolutePos(new BlockPos(1, 2, 1));
        commande(aide, "setblock " + p.getX() + " " + p.getY() + " " + p.getZ()
                + " donjon:coffre_racines[facing=south]{Items:[{Slot:13b,id:\"donjon:cle_verte\",count:1}]}");
        aide.assertBlockProperty(new BlockPos(1, 2, 1), CoffreRacinesBloc.FACING, net.minecraft.core.Direction.SOUTH);
        CoffreRacinesEntite coffre = (CoffreRacinesEntite) aide.getBlockEntity(new BlockPos(1, 2, 1));
        aide.assertTrue(coffre.getItem(13).is(DonjonBlocs.CLE_VERTE.get()), "la cle n'est pas dans la case 13 du coffre des racines");
        aide.assertTrue(coffre.getContainerSize() == 27, "le coffre des racines n'a pas 27 cases");
        aide.succeed();
    }

    /** Le butin des tunnels : LootTable gardee tant que personne n'a ouvert le coffre. */
    @GameTest(template = "vide")
    public static void garderLeButin(GameTestHelper aide) {
        BlockPos p = aide.absolutePos(new BlockPos(1, 2, 1));
        commande(aide, "setblock " + p.getX() + " " + p.getY() + " " + p.getZ() + " donjon:coffre_racines{LootTable:\"minecraft:chests/simple_dungeon\"}");
        CoffreRacinesEntite coffre = (CoffreRacinesEntite) aide.getBlockEntity(new BlockPos(1, 2, 1));
        aide.assertTrue(coffre.getLootTable() != null, "le coffre des racines a perdu son butin");
        aide.succeed();
    }

    /** Un joueur regarde dedans : le couvercle s'ouvre (etat open) ; il ferme : le couvercle retombe. */
    @GameTest(template = "vide")
    public static void ouvrirEtFermer(GameTestHelper aide) {
        aide.setBlock(new BlockPos(1, 2, 1), DonjonBlocs.COFFRE_RACINES.get());
        CoffreRacinesEntite coffre = (CoffreRacinesEntite) aide.getBlockEntity(new BlockPos(1, 2, 1));
        Player joueur = aide.makeMockPlayer(GameType.SURVIVAL);
        coffre.startOpen(joueur);                              // ce que fait le menu quand un vrai joueur ouvre le coffre
        aide.assertBlockProperty(new BlockPos(1, 2, 1), CoffreRacinesBloc.OPEN, true);
        coffre.stopOpen(joueur);
        aide.assertBlockProperty(new BlockPos(1, 2, 1), CoffreRacinesBloc.OPEN, false);
        aide.succeed();
    }

    /** Casse, il rend son contenu (et lui-meme). */
    @GameTest(template = "vide")
    public static void casseRendLeContenu(GameTestHelper aide) {
        aide.setBlock(new BlockPos(1, 2, 1), DonjonBlocs.COFFRE_RACINES.get());
        CoffreRacinesEntite coffre = (CoffreRacinesEntite) aide.getBlockEntity(new BlockPos(1, 2, 1));
        coffre.setItem(0, new ItemStack(DonjonBlocs.CLE_ROUGE.get()));
        aide.getLevel().destroyBlock(aide.absolutePos(new BlockPos(1, 2, 1)), true);
        aide.succeedWhen(() -> {
            var objets = aide.getEntities(net.minecraft.world.entity.EntityType.ITEM);
            aide.assertTrue(objets.stream().map(ItemEntity::getItem).anyMatch(o -> o.is(DonjonBlocs.CLE_ROUGE.get())), "la cle n'est pas tombee");
            aide.assertTrue(objets.stream().map(ItemEntity::getItem).anyMatch(o -> o.is(DonjonBlocs.COFFRE_RACINES.get().asItem())), "le coffre n'est pas tombe");
        });
    }
}
