// [claude-build] Essais dans le jeu (./gradlew runGameTestServer) du coffre de la Station : il se comporte comme un coffre de Minecraft
// (27 cases, contenu ou table de butin poses par commande, ouvert quand on regarde dedans), il tient sous l'eau, et il donne son contenu quand on le casse.
package fr.atelier.grappin;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.minecraft.world.level.material.Fluids;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

@GameTestHolder(Grappin.MODID)
@PrefixGameTestTemplate(false)
public final class CoffreStationGameTests {
    private CoffreStationGameTests() {
    }

    private static final BlockPos ICI = new BlockPos(1, 2, 1);

    @GameTest(template = "vide")
    public static void commeUnCoffre(GameTestHelper aide) {
        aide.setBlock(ICI, DonjonBlocs.COFFRE_STATION.get().defaultBlockState().setValue(CoffreStationBloc.FACING, Direction.SOUTH));
        if (!(aide.getBlockEntity(ICI) instanceof CoffreStationEntite coffre)) {
            aide.fail("le coffre n'a pas de contenu");
            return;
        }
        aide.assertTrue(coffre.getContainerSize() == 27, "le coffre n'a pas 27 cases");
        coffre.setItem(13, new ItemStack(Items.DIAMOND, 3));
        var nbt = coffre.saveWithoutMetadata(aide.getLevel().registryAccess());
        coffre.setItem(13, ItemStack.EMPTY);
        coffre.loadWithComponents(nbt, aide.getLevel().registryAccess());
        aide.assertTrue(coffre.getItem(13).is(Items.DIAMOND) && coffre.getItem(13).getCount() == 3, "le contenu ne se sauvegarde pas comme celui d'un coffre");
        aide.destroyBlock(ICI);
        aide.assertTrue(aide.getLevel().getEntitiesOfClass(ItemEntity.class, new net.minecraft.world.phys.AABB(aide.absolutePos(ICI)).inflate(2))
                .stream().anyMatch(e -> e.getItem().is(Items.DIAMOND)), "casse, le coffre ne rend pas son contenu");
        aide.succeed();
    }

    @GameTest(template = "vide")
    public static void tableDeButin(GameTestHelper aide) {
        aide.setBlock(ICI, DonjonBlocs.COFFRE_STATION.get().defaultBlockState());
        CoffreStationEntite coffre = (CoffreStationEntite) aide.getBlockEntity(ICI);
        var nbt = new net.minecraft.nbt.CompoundTag();
        nbt.putString("LootTable", "minecraft:chests/simple_dungeon");
        coffre.loadWithComponents(nbt, aide.getLevel().registryAccess());
        aide.assertTrue(coffre.getLootTable() != null, "la table de butin posee par commande est perdue");
        aide.succeed();
    }

    @GameTest(template = "vide")
    public static void sousLEau(GameTestHelper aide) {
        BlockState etat = DonjonBlocs.COFFRE_STATION.get().defaultBlockState().setValue(BlockStateProperties.WATERLOGGED, true);
        aide.setBlock(ICI, etat);
        aide.assertTrue(aide.getBlockState(ICI).getFluidState().is(Fluids.WATER), "le coffre noye ne garde pas son eau");
        aide.assertTrue(!aide.getBlockState(ICI).is(Blocks.WATER), "l'eau a remplace le coffre");
        aide.succeed();
    }

    @GameTest(template = "vide")
    public static void ouvertQuandOnRegarde(GameTestHelper aide) {
        aide.setBlock(ICI, DonjonBlocs.COFFRE_STATION.get().defaultBlockState());
        CoffreStationEntite coffre = (CoffreStationEntite) aide.getBlockEntity(ICI);
        var joueur = aide.makeMockPlayer(net.minecraft.world.level.GameType.SURVIVAL);
        coffre.startOpen(joueur);
        aide.assertTrue(aide.getBlockState(ICI).getValue(CoffreStationBloc.OPEN), "le couvercle ne s'ouvre pas quand on regarde dedans");
        coffre.stopOpen(joueur);
        aide.assertTrue(!aide.getBlockState(ICI).getValue(CoffreStationBloc.OPEN), "le couvercle ne se referme pas");
        aide.succeed();
    }
}
