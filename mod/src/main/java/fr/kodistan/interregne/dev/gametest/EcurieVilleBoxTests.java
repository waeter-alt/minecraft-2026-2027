package fr.kodistan.interregne.dev.gametest;

import com.google.common.reflect.TypeToken;
import com.ldtteam.structurize.api.RotationMirror;
import com.minecolonies.api.colony.IColony;
import com.minecolonies.api.colony.buildings.IBuilding;
import com.minecolonies.api.colony.managers.interfaces.IRegisteredStructureManager;
import com.minecolonies.api.colony.requestsystem.StandardFactoryController;
import com.minecolonies.api.colony.requestsystem.token.IToken;
import com.minecolonies.api.util.constant.TypeConstants;
import fr.kodistan.interregne.InterregneMod;
import fr.kodistan.interregne.economy.Wallet;
import fr.kodistan.interregne.ecurie.EcurieActionPayload;
import fr.kodistan.interregne.ecurie.EcurieService;
import fr.kodistan.interregne.ecurie.Ecuries;
import fr.kodistan.interregne.ecurie.Monture;
import fr.kodistan.interregne.ecurie.Montures;
import fr.kodistan.interregne.ecurie.Race;
import fr.kodistan.interregne.ecurie.Style;
import fr.kodistan.interregne.ecurie.hutte.EcurieHutte;
import net.minecraft.core.BlockPos;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.animal.horse.AbstractHorse;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;
import net.neoforged.neoforge.items.wrapper.PlayerMainInvWrapper;

import java.lang.reflect.Proxy;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

/**
 * The boxes of the town's Écurie (EcurieService.VILLE): opened only at the hut, a horse leaves on the spot in front of its door,
 * refused when that spot is walled up (never beside the player, who stands inside the barn), and freshly shod from level 3.
 * The GameTest server has no town: a stand-in town holds an Écurie building whose hut block is in the test's space.
 */
@GameTestHolder(InterregneMod.MODID)
@PrefixGameTestTemplate(false)
public final class EcurieVilleBoxTests
{
    private static final int COLONIE = 9472;

    /** The hut block, test-relative: its way out is 9 blocks north, at (8, 1, 4), inside the test's space. */
    private static final BlockPos HUTTE = new BlockPos(8, 1, 13);
    private static final BlockPos SORTIE = new BlockPos(8, 1, 4);
    /** Where the player stands: inside the barn. */
    private static final BlockPos DANS_LA_GRANGE = new BlockPos(8, 1, 10);

    private EcurieVilleBoxTests()
    {
    }

    /** A town that answers with its dimension and these buildings; the rest answers with nothing (as in EcurieHutteTests). */
    @SuppressWarnings("unchecked")
    private static <T> T stub(final Class<T> type, final Map<BlockPos, IBuilding> buildings)
    {
        return (T) Proxy.newProxyInstance(EcurieVilleBoxTests.class.getClassLoader(), new Class<?>[] {type}, (proxy, method, args) -> {
            final Class<?> returned = method.getReturnType();
            return switch (method.getName())
            {
                case "getID" -> COLONIE;
                case "getDimension" -> Level.OVERWORLD;
                case "hashCode" -> System.identityHashCode(proxy);
                case "equals" -> proxy == args[0];
                case "toString", "getName" -> "colonie-test-ecurie-box";
                case "getBuildingManager" -> stub(IRegisteredStructureManager.class, buildings);
                case "getBuildings" -> buildings;
                default -> returned == boolean.class ? false
                  : returned == int.class ? 0 : returned == long.class ? 0L : returned == double.class ? 0.0 : returned == float.class ? 0f
                  : returned == List.class ? List.of() : returned == Map.class ? Map.of()
                  : returned == IToken.class ? StandardFactoryController.getInstance().getNewInstance(TypeConstants.ITOKEN)
                  : args != null && args.length > 1 && args[args.length - 1] instanceof TypeToken<?> token && token.getRawType().isInterface()
                    ? stub(token.getRawType(), buildings)
                  : returned.isInterface() && returned.getName().startsWith("com.minecolonies") ? stub(returned, buildings) : null;
            };
        });
    }

    /**
     * Far from the hut: no boxes, no departure; a player of no town neither. Walled-up way out: refused with its message, the
     * horse stays in its box. Then, at the hut, it leaves on the cell of the way out, facing the street, freshly shod at level 3.
     */
    @GameTest(template = "empty_large", batch = "ecurieVilleBox")
    public static void aHorseLeavesTheTownsEcurieByItsDoor(final GameTestHelper helper)
    {
        for (int x = 0; x < 16; x++)
        {
            for (int z = 0; z < 16; z++)
            {
                helper.setBlock(new BlockPos(x, 0, z), Blocks.STONE);
                for (int y = 1; y < 5; y++)
                {
                    helper.setBlock(new BlockPos(x, y, z), Blocks.AIR);
                }
            }
        }
        final ServerPlayer player = ArenaSessionTests.player(helper);
        final Map<BlockPos, IBuilding> buildings = new HashMap<>();
        final IColony ville = stub(IColony.class, buildings);
        final BlockPos hutte = helper.absolutePos(HUTTE);
        final IBuilding ecurie = EcurieHutte.ENTRY.get().produceBuilding(hutte, ville);
        ecurie.setRotationMirror(RotationMirror.NONE);
        ecurie.setCorners(hutte.offset(-6, -1, -6), hutte.offset(6, 8, 2));
        ecurie.setBuildingLevel(3);
        buildings.put(hutte, ecurie);
        final UUID moi = player.getUUID();
        try
        {
            EcurieService.villeDe = (server, joueur) -> joueur.equals(moi) ? ville : null;
            stand(helper, player, DANS_LA_GRANGE);
            player.getInventory().clearContent();
            Wallet.give(new PlayerMainInvWrapper(player.getInventory()), 2_000, stack -> helper.fail("the starting purse overflowed"));
            final Style style = Style.neuf(Race.ISLANDAIS).nom("Sortie");
            final Montures.Achat achat = Montures.acheter(player, Race.ISLANDAIS, style, Ecuries.total(Race.ISLANDAIS, style, false));
            helper.assertTrue(achat.refus() == null, "purchase refused: " + achat.refus());
            final Monture monture = achat.monture();
            final EcurieActionPayload partir = new EcurieActionPayload(EcurieService.VILLE, EcurieActionPayload.Action.PARTIR, monture.id, 0);

            // Far from the hut
            helper.assertTrue(EcurieService.ouvrir(player, hutte), "the boxes open at the hut");
            stand(helper, player, new BlockPos(8, 1, 40));
            helper.assertTrue(!EcurieService.ouvrir(player, hutte), "the boxes do not open 27 blocks from the hut");
            helper.assertTrue(EcurieService.LOIN.equals(EcurieService.actionVille(player, partir)), "far from the hut: refused with « " + EcurieService.LOIN + " »");
            helper.assertTrue(!monture.dehors() && player.getVehicle() == null, "far from the hut: the horse stays in its box");
            stand(helper, player, DANS_LA_GRANGE);
            EcurieService.villeDe = (server, joueur) -> null;
            helper.assertTrue(!EcurieService.ouvrir(player, hutte) && EcurieService.actionVille(player, partir) != null && !monture.dehors(),
              "a player of no town gets no boxes");
            EcurieService.villeDe = (server, joueur) -> joueur.equals(moi) ? ville : null;
            helper.assertTrue(!EcurieService.ouvrir(player, hutte.east(3)), "another hut block opens nothing");
            helper.assertTrue(EcurieService.actionVille(player, new EcurieActionPayload(EcurieService.VILLE, EcurieActionPayload.Action.ACHETER, monture.id, 0))
                                != null, "no purchase at the town's Écurie");

            // Way out walled up: every spot the search could take is stone up to two blocks above the ground
            for (int x = 0; x < 16; x++)
            {
                for (int z = 0; z <= 7; z++)
                {
                    for (int y = 1; y <= 3; y++)
                    {
                        helper.setBlock(new BlockPos(x, y, z), Blocks.STONE);
                    }
                }
            }
            final String bouchee = EcurieService.actionVille(player, partir);
            helper.assertTrue(EcurieService.BOUCHEE.equals(bouchee), "walled-up way out: « " + EcurieService.BOUCHEE + " » expected, got « " + bouchee + " »");
            helper.assertTrue(!monture.dehors() && player.getVehicle() == null && Montures.trouver(player.server, monture) == null,
              "walled-up way out: no horse in the world, none beside the player");

            // At the hut, the way out clear
            for (int x = 0; x < 16; x++)
            {
                for (int z = 0; z <= 7; z++)
                {
                    for (int y = 1; y <= 3; y++)
                    {
                        helper.getLevel().setBlock(helper.absolutePos(new BlockPos(x, y, z)), Blocks.AIR.defaultBlockState(), Block.UPDATE_ALL);
                    }
                }
            }
            final String parti = EcurieService.actionVille(player, partir);
            helper.assertTrue(parti == null, "departure refused: " + parti);
            final AbstractHorse horse = Montures.trouver(player.server, monture);
            helper.assertTrue(horse != null && monture.dehors(), "the horse is out");
            final BlockPos sortie = helper.absolutePos(SORTIE);
            helper.assertTrue(horse.blockPosition().equals(sortie), "the horse leaves on the way out " + sortie.toShortString() + ", got " + horse.blockPosition().toShortString());
            helper.assertTrue(player.getVehicle() == horse, "the player leaves in the saddle");
            helper.assertTrue(Math.abs(net.minecraft.util.Mth.wrapDegrees(horse.getYRot() - 180)) < 1, "facing the street (north), got " + horse.getYRot());
            helper.assertTrue(Montures.ferre(horse), "level 3: freshly shod");

            // Put away from the hut
            helper.assertTrue(EcurieService.actionVille(player, new EcurieActionPayload(EcurieService.VILLE, EcurieActionPayload.Action.RANGER, monture.id, 0)) == null
                                && !monture.dehors() && Montures.trouver(player.server, monture) == null, "the horse goes back to its box");
            helper.succeed();
        }
        finally
        {
            EcurieService.villeDe = fr.kodistan.interregne.politics.Membership::colonyOf;
            player.stopRiding();
            ArenaSessionTests.leave(player);
        }
    }

    private static void stand(final GameTestHelper helper, final ServerPlayer player, final BlockPos at)
    {
        final Vec3 pieds = Vec3.atBottomCenterOf(helper.absolutePos(at));
        player.teleportTo(helper.getLevel(), pieds.x, pieds.y, pieds.z, 0, 0);
    }
}
