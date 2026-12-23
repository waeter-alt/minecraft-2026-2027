package fr.kodistan.interregne.dev.gametest;

import com.minecolonies.api.colony.IColony;
import com.minecolonies.api.colony.buildings.IBuilding;
import com.minecolonies.api.colony.buildings.workerbuildings.ITownHall;
import com.minecolonies.api.colony.managers.interfaces.IRegisteredStructureManager;
import fr.kodistan.interregne.InterregneMod;
import fr.kodistan.interregne.routes.RouteEnds;
import fr.kodistan.interregne.walls.WallRegistry;
import fr.kodistan.interregne.walls.WallTrace;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.util.Tuple;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.DoorBlock;
import net.minecraft.world.level.block.state.properties.DoubleBlockHalf;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

import java.lang.reflect.Proxy;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.concurrent.atomic.AtomicInteger;

/**
 * Where a town's road to the Empire leaves from, as {@code ImperialRoutes.open} works it out ({@code RouteEnds.of}
 * from the town's centre toward the south gate): the outer threshold of its wall's gate when it has a wall, else just
 * outside its town hall's door. Stand-in colonies, as in {@link RouteButtonTests}: no colony runs on the test server.
 */
@GameTestHolder(InterregneMod.MODID)
@PrefixGameTestTemplate(false)
public final class RouteImperialeDepartTests
{
    /** Ids no other test uses (the wall registry is saved with the test world, kept from one run to the next). */
    private static final AtomicInteger NEXT_COLONY = new AtomicInteger(500_000_000 + (int) (System.currentTimeMillis() / 1000 % 100_000_000) * 4);
    /** Where the south gate would be: far south, only its direction counts here. */
    private static final int SOUTH = 400;

    private RouteImperialeDepartTests()
    {
    }

    private static IColony colony(final int id, final BlockPos center, final IRegisteredStructureManager buildings)
    {
        return (IColony) Proxy.newProxyInstance(RouteImperialeDepartTests.class.getClassLoader(), new Class<?>[] {IColony.class},
          (proxy, method, args) -> switch (method.getName())
          {
              case "getID" -> id;
              case "getDimension" -> Level.OVERWORLD;
              case "getName" -> "Ville d'essai " + id;
              case "getCenter" -> center;
              case "isCoordInColony" -> true;
              case "getBuildingManager" -> buildings;
              case "hashCode" -> id;
              case "equals" -> proxy == args[0];
              case "toString" -> "ville d'essai " + id;
              default -> throw new UnsupportedOperationException(method.getName());
          });
    }

    private static IRegisteredStructureManager buildings(final ITownHall hall)
    {
        return (IRegisteredStructureManager) Proxy.newProxyInstance(RouteImperialeDepartTests.class.getClassLoader(),
          new Class<?>[] {IRegisteredStructureManager.class}, (proxy, method, args) -> switch (method.getName())
          {
              case "getTownHall" -> hall;
              case "getBuildings" -> hall == null ? Map.<BlockPos, IBuilding>of() : Map.<BlockPos, IBuilding>of(BlockPos.ZERO, hall);
              case "hashCode" -> 0;
              case "equals" -> proxy == args[0];
              default -> throw new UnsupportedOperationException(method.getName());
          });
    }

    private static ITownHall hall(final BlockPos low, final BlockPos high)
    {
        return (ITownHall) Proxy.newProxyInstance(RouteImperialeDepartTests.class.getClassLoader(), new Class<?>[] {ITownHall.class},
          (proxy, method, args) -> switch (method.getName())
          {
              case "getCorners" -> new Tuple<>(low, high);
              case "hashCode" -> 1;
              case "equals" -> proxy == args[0];
              case "toString" -> "hôtel de ville d'essai";
              default -> throw new UnsupportedOperationException(method.getName());
          });
    }

    /** Stone ground over the test's box, barriers out of the way (the probes take them for buildings). */
    private static void ground(final GameTestHelper helper)
    {
        for (int x = -6; x <= 26; x++)
        {
            for (int z = -6; z <= 30; z++)
            {
                for (int y = 1; y <= 8; y++)
                {
                    if (helper.getBlockState(new BlockPos(x, y, z)).is(Blocks.BARRIER))
                    {
                        helper.setBlock(new BlockPos(x, y, z), Blocks.AIR);
                    }
                }
                helper.setBlock(new BlockPos(x, 0, z), Blocks.STONE);
            }
        }
    }

    @GameTest(template = "empty", batch = "routeDepart")
    public static void aWalledTownSendsItsImperialRoadOutOfItsWallGate(final GameTestHelper helper)
    {
        ground(helper);
        final BlockPos centre = helper.absolutePos(new BlockPos(8, 1, 6));
        final IColony colony = colony(NEXT_COLONY.incrementAndGet(), centre, buildings(null));
        // A wall east-west south of the centre, with the player's gate in its middle
        final BlockPos west = helper.absolutePos(new BlockPos(-4, 0, 16));
        final BlockPos gate = helper.absolutePos(new BlockPos(8, 0, 16));
        final BlockPos east = helper.absolutePos(new BlockPos(20, 0, 16));
        final WallRegistry walls = WallRegistry.get(helper.getLevel().getServer());
        walls.put(colony, new WallRegistry.Wall(List.of(new WallTrace.Point(west.getX(), west.getZ()), new WallTrace.Point(east.getX(), east.getZ())),
          List.of(new WallTrace.Point(gate.getX(), gate.getZ())), false, 1, new HashMap<>(), new long[0], 0));
        try
        {
            final RouteEnds.End end = RouteEnds.of(helper.getLevel(), colony, centre, centre.south(SOUTH));
            helper.assertTrue(end.gate() >= 0, "a walled town's road must leave from its gate, got gate " + end.gate() + " at " + end.at().toShortString());
            helper.assertTrue(end.colony() == colony.getID(), "the end must belong to the town, got " + end.colony());
            helper.assertTrue(end.lead() != null, "the road must come straight out of the gate");
            helper.assertTrue(end.at().getZ() > gate.getZ(), "the road must start outside the wall (z > " + gate.getZ() + "), got " + end.at().toShortString());
            helper.assertTrue(Math.abs(end.at().getX() - gate.getX()) <= 2, "the road must start at the gate, got " + end.at().toShortString());
        }
        finally
        {
            walls.remove(colony);
        }
        helper.succeed();
    }

    @GameTest(template = "empty", batch = "routeDepart")
    public static void aTownWithoutAWallSendsItsImperialRoadFromItsTownHallDoor(final GameTestHelper helper)
    {
        ground(helper);
        final BlockPos low = helper.absolutePos(new BlockPos(4, 1, 4));
        final BlockPos high = helper.absolutePos(new BlockPos(12, 5, 12));
        // The town hall's front door, on its south side
        final BlockPos door = helper.absolutePos(new BlockPos(8, 1, 12));
        helper.getLevel().setBlockAndUpdate(door, Blocks.OAK_DOOR.defaultBlockState().setValue(DoorBlock.FACING, Direction.SOUTH)
          .setValue(DoorBlock.HALF, DoubleBlockHalf.LOWER));
        helper.getLevel().setBlockAndUpdate(door.above(), Blocks.OAK_DOOR.defaultBlockState().setValue(DoorBlock.FACING, Direction.SOUTH)
          .setValue(DoorBlock.HALF, DoubleBlockHalf.UPPER));
        final IColony colony = colony(NEXT_COLONY.incrementAndGet(), helper.absolutePos(new BlockPos(8, 1, 8)), buildings(hall(low, high)));
        if (WallRegistry.get(helper.getLevel().getServer()).of(colony) != null)
        {
            helper.fail("set-up: the test town must have no wall");
            return;
        }
        final RouteEnds.End end = RouteEnds.of(helper.getLevel(), colony, colony.getCenter(), colony.getCenter().south(SOUTH));
        helper.assertTrue(end.gate() < 0, "a town without a wall has no gate to leave from, got gate " + end.gate());
        helper.assertTrue(end.lead() != null && !end.border(), "the road must start at the town hall's door, not at the edge of the land");
        helper.assertTrue(end.at().equals(new BlockPos(door.getX(), door.getY() - 1, door.getZ() + 1)),
          "the road must start just outside the door (" + door.south().below().toShortString() + "), got " + end.at().toShortString());
        helper.succeed();
    }
}
