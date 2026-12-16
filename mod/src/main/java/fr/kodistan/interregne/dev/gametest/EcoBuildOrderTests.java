package fr.kodistan.interregne.dev.gametest;

import com.minecolonies.api.colony.IColony;
import com.minecolonies.api.colony.managers.interfaces.IRegisteredStructureManager;
import com.minecolonies.api.colony.permissions.IPermissions;
import fr.kodistan.interregne.InterregneMod;
import fr.kodistan.interregne.economy.RegionalTreasury;
import net.minecraft.core.BlockPos;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.server.MinecraftServer;
import net.minecraft.world.level.Level;
import net.neoforged.neoforge.common.util.FakePlayer;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

import java.lang.reflect.Proxy;
import java.util.Map;

/** ECO-04: a building order asked twice before its plan loads is paid once. */
@GameTestHolder(InterregneMod.MODID)
@PrefixGameTestTemplate(false)
public final class EcoBuildOrderTests
{
    private EcoBuildOrderTests()
    {
    }

    // ---- building orders ----

    private static Object lenient(final Class<?> type)
    {
        if (type == boolean.class)
        {
            return false;
        }
        if (type == int.class)
        {
            return 0;
        }
        if (type == long.class)
        {
            return 0L;
        }
        if (type == double.class)
        {
            return 0.0;
        }
        if (type == float.class)
        {
            return 0f;
        }
        return null;
    }

    /** A level-0 house whose plan does not exist: its blueprint never loads, the order is refunded a moment later. */
    private static com.minecolonies.api.colony.buildings.IBuilding house(final BlockPos at)
    {
        return (com.minecolonies.api.colony.buildings.IBuilding) Proxy.newProxyInstance(EcoTests.class.getClassLoader(),
          new Class<?>[] {com.minecolonies.api.colony.buildings.IBuilding.class}, (proxy, method, args) -> switch (method.getName())
          {
              case "getBuildingType" -> com.minecolonies.api.colony.buildings.ModBuildings.home.get();
              case "getBlueprintPath" -> "eco/maison_absente1.blueprint";
              case "getStructurePack" -> "eco-pack-absent";
              case "getID", "getPosition" -> at;
              case "getRotationMirror" -> com.ldtteam.structurize.api.RotationMirror.NONE;
              case "hashCode" -> at.hashCode();
              case "equals" -> proxy == args[0];
              case "toString" -> "maison-test";
              default -> lenient(method.getReturnType());
          });
    }

    /** A colony in the test level, whose only building is {@code hut}. */
    private static IColony withHut(final GameTestHelper helper, final int id, final com.minecolonies.api.colony.buildings.IBuilding hut)
    {
        final IPermissions perms = EcoTests.permissions();
        final IRegisteredStructureManager manager = (IRegisteredStructureManager) Proxy.newProxyInstance(EcoTests.class.getClassLoader(),
          new Class<?>[] {IRegisteredStructureManager.class}, (proxy, method, args) -> switch (method.getName())
          {
              case "getBuildings" -> Map.of(hut.getID(), hut);
              case "getBuilding" -> hut.getID().equals(args[0]) ? hut : null;
              case "hashCode" -> System.identityHashCode(proxy);
              case "equals" -> proxy == args[0];
              default -> lenient(method.getReturnType());
          });
        return (IColony) Proxy.newProxyInstance(EcoTests.class.getClassLoader(), new Class<?>[] {IColony.class}, (proxy, method, args) -> switch (method.getName())
        {
            case "getID" -> id;
            case "getDimension" -> Level.OVERWORLD;
            case "getName" -> "eco-" + id;
            case "getWorld" -> helper.getLevel();
            case "getPermissions" -> perms;
            case "getBuildingManager" -> manager;
            case "getCenter" -> hut.getID();
            case "hashCode" -> id;
            case "equals" -> proxy == args[0];
            case "toString" -> "colonie-test-" + id;
            default -> lenient(method.getReturnType());
        });
    }

    /**
     * ECO-04: two "Améliorer" on the same hut before its plan has loaded are not both paid: the second is refused while
     * the first is being prepared, and once the first is over (here refunded, its plan missing) the hut can be ordered again.
     */
    @GameTest(template = "empty", timeoutTicks = 600)
    public static void anOrderAskedTwiceIsPaidOnce(final GameTestHelper helper)
    {
        final MinecraftServer server = helper.getLevel().getServer();
        final RegionalTreasury treasury = RegionalTreasury.get(server);
        final com.minecolonies.api.colony.buildings.IBuilding hut = house(helper.absolutePos(new BlockPos(3, 2, 3)));
        final IColony colony = withHut(helper, 9681, hut);
        EcoTests.drain(treasury, colony);
        treasury.credit(colony, 10_000);
        final FakePlayer friend = EcoTests.survivor(helper, EcoTests.FRIEND, "eco-ami");
        final com.minecolonies.api.colony.workorders.IServerWorkOrder first = com.minecolonies.core.colony.workorders.WorkOrderBuilding.create(
          com.minecolonies.api.colony.workorders.WorkOrderType.BUILD, hut);
        final com.minecolonies.api.colony.workorders.IServerWorkOrder second = com.minecolonies.core.colony.workorders.WorkOrderBuilding.create(
          com.minecolonies.api.colony.workorders.WorkOrderType.BUILD, hut);
        final long cost = fr.kodistan.interregne.colony.BuildCosts.forLevel("home", 1);
        EcoTests.check(helper, cost > 0, "set-up: a house costs something");

        fr.kodistan.interregne.colony.InstantBuilder.proceed(colony, first, friend);
        fr.kodistan.interregne.colony.InstantBuilder.proceed(colony, second, friend);
        EcoTests.expect(helper, 10_000 - cost, treasury.balance(colony), "the treasury after asking twice (paid once)");

        helper.succeedWhen(() -> {
            if (treasury.balance(colony) != 10_000)
            {
                helper.fail("waiting for the refund of the order whose plan is missing: " + treasury.balance(colony));
            }
            fr.kodistan.interregne.colony.InstantBuilder.proceed(colony, com.minecolonies.core.colony.workorders.WorkOrderBuilding.create(
              com.minecolonies.api.colony.workorders.WorkOrderType.BUILD, hut), friend);
            if (treasury.balance(colony) != 10_000 - cost)
            {
                helper.fail("once the first order is over, the hut can be ordered again: " + treasury.balance(colony));
            }
            EcoTests.drain(treasury, colony);
        });
    }
}
