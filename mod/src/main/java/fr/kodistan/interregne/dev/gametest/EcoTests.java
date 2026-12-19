package fr.kodistan.interregne.dev.gametest;

import com.minecolonies.api.colony.IColony;
import com.minecolonies.api.colony.managers.interfaces.IRegisteredStructureManager;
import com.minecolonies.api.colony.permissions.IPermissions;
import com.minecolonies.core.colony.Colony;
import com.minecolonies.core.colony.permissions.Permissions;
import com.mojang.authlib.GameProfile;
import fr.kodistan.interregne.InterregneMod;
import fr.kodistan.interregne.economy.RegionalTreasury;
import fr.kodistan.interregne.routes.RoadDesk;
import fr.kodistan.interregne.routes.RoadLevels;
import fr.kodistan.interregne.routes.RouteEnds;
import fr.kodistan.interregne.routes.RouteRegistry;
import fr.kodistan.interregne.routes.plan.RoutePlan;
import net.minecraft.core.BlockPos;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.server.MinecraftServer;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Blocks;
import net.neoforged.neoforge.common.util.FakePlayer;
import net.neoforged.neoforge.common.util.FakePlayerFactory;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

import java.lang.reflect.Proxy;
import java.util.Map;
import java.util.UUID;

/**
 * Money and items that leave or appear where they should not (relecture ECO of the pretest). Colonies are stand-ins
 * with MineColonies' real {@link Permissions}; treasuries and registries are the world's, under ids of their own.
 */
@GameTestHolder(InterregneMod.MODID)
@PrefixGameTestTemplate(false)
public final class EcoTests
{

    static final UUID OWNER = new UUID(0xEC0L, 1);
    static final UUID FRIEND = new UUID(0xEC0L, 2);
    static final UUID HOSTILE = new UUID(0xEC0L, 4);
    static final UUID STRANGER = new UUID(0xEC0L, 5);

    private EcoTests()
    {
    }

    static Permissions permissions()
    {
        final Permissions perms = new Permissions((Colony) null);
        perms.addPlayer(OWNER, "eco-proprio", perms.getRankOwner());
        perms.addPlayer(FRIEND, "eco-ami", perms.getRankOfficer());
        perms.addPlayer(HOSTILE, "eco-hostile", perms.getRankHostile());
        return perms;
    }

    static IColony colony(final int id, final IPermissions perms)
    {
        return (IColony) Proxy.newProxyInstance(EcoTests.class.getClassLoader(), new Class<?>[] {IColony.class}, (proxy, method, args) -> switch (method.getName())
        {
            case "getID" -> id;
            case "getDimension" -> Level.OVERWORLD;
            case "getName" -> "eco-" + id;
            case "toString" -> "colonie-test-" + id;
            case "getPermissions" -> perms;
            case "hashCode" -> id;
            case "equals" -> proxy == args[0];
            case "setColonyColor", "getWorld" -> null;
            case "getBuildingManager" -> noBuildings();
            case "getCenter" -> new BlockPos(id, 64, id);
            default -> throw new UnsupportedOperationException(method.getName());
        });
    }

    /** A colony with no building at all (no warehouse, no Relais). */
    static IRegisteredStructureManager noBuildings()
    {
        return (IRegisteredStructureManager) Proxy.newProxyInstance(EcoTests.class.getClassLoader(), new Class<?>[] {IRegisteredStructureManager.class},
          (proxy, method, args) -> switch (method.getName())
          {
              case "getBuildings" -> Map.of();
              case "getBuilding", "getTownHall" -> null;
              case "hashCode" -> System.identityHashCode(proxy);
              case "equals" -> proxy == args[0];
              default -> throw new UnsupportedOperationException(method.getName());
          });
    }

    static FakePlayer survivor(final GameTestHelper helper, final UUID id, final String name)
    {
        final FakePlayer player = FakePlayerFactory.get(helper.getLevel(), new GameProfile(id, name));
        player.setGameMode(GameType.SURVIVAL);
        return player;
    }

    static void check(final GameTestHelper helper, final boolean ok, final String what)
    {
        if (!ok)
        {
            helper.fail(what);
        }
    }

    static void expect(final GameTestHelper helper, final long expected, final long actual, final String what)
    {
        if (expected != actual)
        {
            helper.fail(what + ": expected " + expected + ", got " + actual);
        }
    }

    static void drain(final RegionalTreasury treasury, final IColony colony)
    {
        treasury.spend(colony, treasury.balance(colony));
    }

    /** A short level-1 trade road between colonies {@code a} and {@code b}, laid on a stone floor in the test area. */
    static int road(final GameTestHelper helper, final int a, final int b)
    {
        final int n = 6;
        final int[] x = new int[n];
        final int[] z = new int[n];
        final int[] y = new int[n];
        final byte[] mode = new byte[n];
        final boolean[] bend = new boolean[n];
        final byte[] half = new byte[n];
        for (int i = 0; i < n; i++)
        {
            final BlockPos cell = helper.absolutePos(new BlockPos(2 + i, 1, 4));
            x[i] = cell.getX();
            z[i] = cell.getZ();
            y[i] = cell.getY();
            mode[i] = RoutePlan.SURFACE;
            half[i] = 1;
            for (int dz = -2; dz <= 2; dz++)
            {
                helper.getLevel().setBlockAndUpdate(cell.offset(0, -1, dz), Blocks.STONE.defaultBlockState());
            }
        }
        final RouteRegistry registry = RouteRegistry.get(helper.getLevel().getServer());
        final RoutePlan plan = RoutePlan.restore(x, z, y, mode, bend, half);
        registry.record(plan, new RouteEnds.End(new BlockPos(x[0], y[0], z[0]), null, a, -1, false),
          new RouteEnds.End(new BlockPos(x[n - 1], y[n - 1], z[n - 1]), null, b, -1, false));
        return registry.roadCount() - 1;
    }

    /**
     * ECO-01: a player who is not a member of the colony nearest the post (stranger or registered hostile) cannot raise
     * its road with its treasury; a friend of the colony still can.
     */
    @GameTest(template = "empty", timeoutTicks = 200)
    public static void onlyMembersRaiseARoadWithTheTreasury(final GameTestHelper helper)
    {
        final MinecraftServer server = helper.getLevel().getServer();
        final RegionalTreasury treasury = RegionalTreasury.get(server);
        final IColony home = colony(9601, permissions());
        drain(treasury, home);
        treasury.credit(home, 600);
        final int road = road(helper, 9601, 9602);
        final RouteRegistry registry = RouteRegistry.get(server);
        expect(helper, 1, registry.level(road), "set-up: the road starts at level 1");

        final String strangerRefusal = RoadDesk.raise(helper.getLevel(), survivor(helper, STRANGER, "eco-inconnu"), home, road);
        expect(helper, 600, treasury.balance(home), "a stranger must not spend the treasury");
        check(helper, strangerRefusal != null, "the stranger is told why");
        RoadDesk.raise(helper.getLevel(), survivor(helper, HOSTILE, "eco-hostile"), home, road);
        expect(helper, 600, treasury.balance(home), "a hostile-ranked player must not spend the treasury");

        final String friendRefusal = RoadDesk.raise(helper.getLevel(), survivor(helper, FRIEND, "eco-ami"), home, road);
        check(helper, friendRefusal == null, "a friend of the colony still raises the road: " + friendRefusal);
        expect(helper, 600 - RoadLevels.upgradeCost(fr.kodistan.interregne.Config.ROAD_UPGRADE_COSTS.get(), 1), treasury.balance(home), "the friend pays from the treasury");

        drain(treasury, home);
        helper.succeed();
    }
}
