package fr.kodistan.interregne.dev.gametest;

import com.minecolonies.api.blocks.ModBlocks;
import com.minecolonies.api.colony.IColony;
import com.minecolonies.api.colony.buildings.IBuilding;
import com.minecolonies.api.colony.managers.interfaces.IRegisteredStructureManager;
import com.minecolonies.api.colony.requestsystem.data.IRequestSystemBuildingDataStore;
import fr.kodistan.interregne.InterregneMod;
import fr.kodistan.interregne.commerce.BuildingRelaisCommercial;
import fr.kodistan.interregne.commerce.Contract;
import fr.kodistan.interregne.commerce.Contracts;
import fr.kodistan.interregne.commerce.Traversee;
import fr.kodistan.interregne.region.Crate;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.util.Tuple;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.DoorBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.DoorHingeSide;
import net.minecraft.world.level.levelgen.structure.BoundingBox;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

import java.lang.reflect.Proxy;
import java.util.Collection;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.function.IntFunction;

/**
 * A caravan leaves from the front of its Relais and walks to where the road starts: round the houses, through the wall's
 * gate, without laying a block; by the edge of the land when there is no way. The town is a ring of wall on a stone floor.
 */
@GameTestHolder(InterregneMod.MODID)
@PrefixGameTestTemplate(false)
public final class TraverseeVilleTests
{
    private static final int COTE = 28;
    /** The wall's ring, and the middle of its gate, three wide, on the south side. */
    private static final int MUR = 24;
    private static final int PORTE = 6;

    private TraverseeVilleTests()
    {
    }

    /** Stone floor, a wall five high all round, a gate, the Relais to the north and a house between the two. */
    private static void ville(final GameTestHelper helper, final boolean porte)
    {
        for (int x = -2; x <= COTE; x++)
        {
            for (int z = -2; z <= COTE + 6; z++)
            {
                for (int y = 1; y <= 9; y++)
                {
                    final boolean mur = y <= 5 && x >= 0 && x <= MUR && z >= 0 && z <= MUR && (x == 0 || x == MUR || z == 0 || z == MUR)
                                          && !(porte && z == MUR && Math.abs(x - PORTE) <= 1 && y <= 3);
                    final boolean maison = y <= 4 && x >= 5 && x <= 19 && z >= 13 && z <= 17;
                    final boolean relais = y <= 4 && x >= 10 && x <= 14 && z >= 3 && z <= 7;
                    pose(helper, x, y, z, mur || maison || relais ? Blocks.STONE_BRICKS : Blocks.AIR);
                }
                pose(helper, x, 0, z, Blocks.STONE);
            }
        }
        if (porte)
        {
            herse(helper, true);
        }
    }

    /** A level 3 wall's portcullis, as {@code walls/Herses} sets it: raised, its top row still hangs in a passage three high. */
    private static void herse(final GameTestHelper helper, final boolean levee)
    {
        for (int x = PORTE - 1; x <= PORTE + 1; x++)
        {
            for (int y = 1; y <= 3; y++)
            {
                helper.getLevel().setBlock(helper.absolutePos(new BlockPos(x, y, MUR)), ModBlocks.blockWoodenGate.defaultBlockState()
                  .setValue(DoorBlock.FACING, Direction.SOUTH).setValue(DoorBlock.OPEN, levee && y < 3)
                  .setValue(DoorBlock.HINGE, levee && y == 3 ? DoorHingeSide.RIGHT : DoorHingeSide.LEFT), Block.UPDATE_CLIENTS | Block.UPDATE_KNOWN_SHAPE);
            }
        }
    }

    private static void pose(final GameTestHelper helper, final int x, final int y, final int z, final Block bloc)
    {
        helper.getLevel().setBlock(helper.absolutePos(new BlockPos(x, y, z)), bloc.defaultBlockState(), Block.UPDATE_CLIENTS | Block.UPDATE_KNOWN_SHAPE);
    }

    /** {@code GameTestHelper.relativePos} turns the point half round when the test is not rotated. */
    private static BlockPos relatif(final GameTestHelper helper, final BlockPos pos)
    {
        return pos.subtract(helper.absolutePos(BlockPos.ZERO));
    }

    /** Answers empty objects: a building asks for its request store as soon as it is made. */
    private static Object vide(final Class<?> type)
    {
        return Proxy.newProxyInstance(TraverseeVilleTests.class.getClassLoader(), new Class<?>[] {type}, (proxy, method, args) -> {
            final Class<?> rendu = "get".equals(method.getName()) ? IRequestSystemBuildingDataStore.class : method.getReturnType();
            return rendu == Map.class ? Map.of() : rendu == Set.class ? Set.of() : rendu == List.class || rendu == Collection.class ? List.of()
                     : rendu == boolean.class ? Boolean.FALSE : rendu == int.class ? Integer.valueOf(0) : rendu.isInterface() ? vide(rendu) : null;
        });
    }

    private static BoundingBox boite(final GameTestHelper helper, final int x0, final int z0, final int x1, final int z1)
    {
        return BoundingBox.fromCorners(helper.absolutePos(new BlockPos(x0, 1, z0)), helper.absolutePos(new BlockPos(x1, 5, z1)));
    }

    private static IColony colonie(final GameTestHelper helper, final int id)
    {
        final BlockPos hutte = helper.absolutePos(new BlockPos(12, 1, 5));
        final BoundingBox boite = boite(helper, 10, 3, 14, 7);
        final IBuilding[] relais = new IBuilding[1];
        final IRegisteredStructureManager batiments = (IRegisteredStructureManager) Proxy.newProxyInstance(TraverseeVilleTests.class.getClassLoader(),
          new Class<?>[] {IRegisteredStructureManager.class}, (proxy, method, args) -> switch (method.getName())
          {
              case "getBuildings" -> Map.of(hutte, relais[0]);
              case "hashCode" -> id;
              case "equals" -> proxy == args[0];
              default -> throw new UnsupportedOperationException(method.getName());
          });
        final IColony colonie = (IColony) Proxy.newProxyInstance(TraverseeVilleTests.class.getClassLoader(), new Class<?>[] {IColony.class},
          (proxy, method, args) -> switch (method.getName())
          {
              case "getID" -> id;
              case "getDimension" -> Level.OVERWORLD;
              case "getName" -> "Ville d'essai " + id;
              case "getWorld" -> helper.getLevel();
              case "getBuildingManager" -> batiments;
              case "getRequestManager", "getPermissions" -> vide(method.getReturnType());
              case "hashCode" -> id;
              case "equals" -> proxy == args[0];
              case "toString" -> "ville d'essai " + id;
              default -> throw new UnsupportedOperationException(method.getName());
          });
        relais[0] = new BuildingRelaisCommercial(colonie, hutte)
        {
            @Override
            public int getBuildingLevel()
            {
                return 1;
            }

            @Override
            public Tuple<BlockPos, BlockPos> getCorners()
            {
                return new Tuple<>(new BlockPos(boite.minX(), boite.minY(), boite.minZ()), new BlockPos(boite.maxX(), boite.maxY(), boite.maxZ()));
            }
        };
        return colonie;
    }

    /** The road: from just outside the gate, straight south. */
    private static long[] route(final GameTestHelper helper)
    {
        final long[] out = new long[6];
        for (int i = 0; i < out.length; i++)
        {
            out[i] = helper.absolutePos(new BlockPos(PORTE, 0, MUR + 2 + i)).asLong();
        }
        return out;
    }

    /** The first cell of this way that is not on the bare floor, or null: neither in a wall nor within one block of one. */
    private static String bloquee(final GameTestHelper helper, final long[] chemin)
    {
        for (final long cell : chemin)
        {
            final BlockPos pos = relatif(helper, BlockPos.of(cell));
            for (int dx = -1; dx <= 1; dx++)
            {
                for (int dz = -1; dz <= 1; dz++)
                {
                    for (int y = 1; y <= 3; y++)
                    {
                        final BlockState state = helper.getBlockState(new BlockPos(pos.getX() + dx, y, pos.getZ() + dz));
                        if (!state.isAir() && !(state.is(ModBlocks.blockWoodenGate) && (y == 3 || state.getValue(DoorBlock.OPEN))))
                        {
                            return pos.toShortString();
                        }
                    }
                }
            }
        }
        return null;
    }

    private static Traversee chercher(final GameTestHelper helper, final long bout)
    {
        final Traversee recherche = new Traversee(helper.getLevel(), List.of(boite(helper, 10, 3, 14, 7), boite(helper, 5, 13, 19, 17)),
          List.of(helper.absolutePos(new BlockPos(12, 0, 10))), BlockPos.of(bout));
        while (!recherche.fini())
        {
            recherche.avancer(1_000_000);
        }
        return recherche;
    }

    @GameTest(template = "empty", batch = "traversee_1")
    public static void elleContourneLesMaisonsEtPasseParLaPorte(final GameTestHelper helper)
    {
        ville(helper, true);
        final long[] route = route(helper);
        final long[] chemin = chercher(helper, route[0]).chemin();
        helper.assertTrue(chemin != null && chemin.length > 14, "a way must be found out of the gate");
        final String mur = bloquee(helper, chemin);
        helper.assertTrue(mur == null, "the caravan goes through a wall at " + mur);
        BlockPos avant = null;
        boolean porte = false;
        for (final long cell : chemin)
        {
            final BlockPos pos = relatif(helper, BlockPos.of(cell));
            helper.assertTrue(avant == null || Math.max(Math.abs(pos.getX() - avant.getX()), Math.abs(pos.getZ() - avant.getZ())) == 1, "a jump at " + pos.toShortString());
            porte |= pos.getZ() == MUR && pos.getX() == PORTE;
            avant = pos;
        }
        helper.assertTrue(porte, "it must go through the middle of the gate");
        herse(helper, false);
        helper.assertTrue(chercher(helper, route[0]).chemin() == null, "a shut portcullis stops it");
        helper.succeed();
    }

    @GameTest(template = "empty", batch = "traversee_2", timeoutTicks = 400)
    public static void elleSortDuRelaisPuisYRentre(final GameTestHelper helper)
    {
        ville(helper, true);
        final ServerLevel level = helper.getLevel();
        final Contracts contracts = Contracts.get(level.getServer());
        final IColony ville = colonie(helper, 9_791);
        final IntFunction<IColony> colonies = id -> id == 9_791 ? ville : null;
        final long[] route = route(helper);
        final Contract contract = new Contract(9_791_000, 9_791, Contract.IMPERIAL, Crate.BOIS.id(), 1, 1);
        contract.path = route.clone();
        contract.left = 1;
        contract.state = Contract.TRANSIT;
        Contracts.aPied(contract);
        final int[] etape = {0};
        helper.onEachTick(() -> {
            if (etape[0] == 0 && !contracts.traverser(level, contract, false, colonies))
            {
                etape[0] = 1;
                final BlockPos depart = relatif(helper, contract.cell(0));
                helper.assertTrue(contract.dansDepart > 14 && contract.path.length == contract.dansDepart + route.length, "the town's cells come before the road's");
                helper.assertTrue(Math.abs(depart.getZ() - 5) <= 5 && Math.abs(depart.getX() - 12) <= 5, "it must form by the Relais, not at " + depart.toShortString());
                final String mur = bloquee(helper, java.util.Arrays.copyOf(contract.path, contract.dansDepart));
                helper.assertTrue(mur == null, "through a wall at " + mur);
                helper.assertTrue(helper.getBlockState(new BlockPos(PORTE, 0, MUR)).is(Blocks.STONE), "no block of road is laid in the town");

                // At the city, then home: the same way, to the Relais
                contract.progress = contract.path.length - 1;
                int tours = 0;
                while (contract.phase == Contract.ALLER)
                {
                    contracts.tickVente(level.getServer(), level, contract, 1, false, colonies);
                    helper.assertTrue(++tours < 5, "it must turn back at the city");
                }
                helper.assertTrue(contract.dansArrivee > 14 && relatif(helper, contract.cell(contract.path.length - 1)).equals(depart), "the way home ends at the Relais");
                // The gate is shut while it is away
                herse(helper, false);
                contract.progress = route.length - 2;
            }
            else if (etape[0] == 1 && !contracts.traverser(level, contract, false, colonies))
            {
                helper.assertTrue(contract.dansArrivee == 0 && contract.path.length == route.length && contract.cell(route.length - 1).equals(BlockPos.of(route[0])),
                  "without a way in, it stops at the edge as before");
                helper.succeed();
            }
        });
    }

    @GameTest(template = "empty", batch = "traversee_3", timeoutTicks = 500)
    public static void sansCheminEllePartDuBord(final GameTestHelper helper)
    {
        ville(helper, false);
        final ServerLevel level = helper.getLevel();
        final IColony ville = colonie(helper, 9_792);
        final long[] route = route(helper);
        final Contract contract = new Contract(9_792_000, Contract.IMPERIAL, 9_792, Crate.BOIS.id(), 1, 1);
        contract.path = route.clone();
        contract.state = Contract.TRANSIT;
        Contracts.aPied(contract);
        helper.onEachTick(() -> {
            if (!Contracts.get(level.getServer()).traverser(level, contract, false, id -> ville))
            {
                helper.assertTrue(java.util.Arrays.equals(contract.path, route) && contract.progress == 0 && !contract.sortie, "it leaves from the start of the road");
                helper.succeed();
            }
        });
    }
}
