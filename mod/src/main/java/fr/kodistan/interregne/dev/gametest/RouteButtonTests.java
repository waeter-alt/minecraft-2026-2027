package fr.kodistan.interregne.dev.gametest;

import com.minecolonies.api.colony.IColony;
import com.minecolonies.api.colony.permissions.IPermissions;
import fr.kodistan.interregne.Config;
import fr.kodistan.interregne.InterregneMod;
import fr.kodistan.interregne.commerce.ImperialGate;
import fr.kodistan.interregne.commerce.ImperialMarketSeed;
import fr.kodistan.interregne.commerce.ImperialRoutes;
import fr.kodistan.interregne.economy.RegionalTreasury;
import fr.kodistan.interregne.politics.Alliances;
import fr.kodistan.interregne.region.MarketBlock;
import fr.kodistan.interregne.region.MarketSites;
import fr.kodistan.interregne.routes.AllianceRoad;
import fr.kodistan.interregne.routes.RouteEnds;
import fr.kodistan.interregne.routes.RouteRegistry;
import net.minecraft.core.BlockPos;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.server.MinecraftServer;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Blocks;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

import java.lang.reflect.Proxy;
import java.util.concurrent.atomic.AtomicInteger;

/**
 * A road a player can open without any admin: « Tracer la route » between two allies (Diplomatie tab), and the road to
 * the Entrepôts de la Couronne the server sets on a new world (Relais commercial), each studied, built and recorded for real.
 * <p>
 * There is no colony on the test server: the colonies are stand-ins that know their id, dimension, name and centre,
 * and each end of a road is given where the real button would work it out from the colony (its gate, its town hall's
 * door or the edge of its land). Each test has its own batch so its road, studied over the land around, runs alone.
 */
@GameTestHolder(InterregneMod.MODID)
@PrefixGameTestTemplate(false)
public final class RouteButtonTests
{
    /**
     * Ids no other test uses: the alliances, roads and treasuries are shared by the whole server, and saved with the test
     * world, which {@code runGameTestServer} keeps from one run to the next. Each run starts from its own ids.
     */
    private static final AtomicInteger NEXT_COLONY = new AtomicInteger(1_000_000 + (int) (System.currentTimeMillis() / 1000 % 100_000_000) * 4);
    /** The study surveys the land around (a few hundred chunks), then the site takes {@code warRoadSeconds}. */
    private static final int ROAD_TICKS = 6000;
    /** Length of the test road along z, in blocks. */
    private static final int LENGTH = 24;

    private RouteButtonTests()
    {
    }

    private static final IPermissions NOBODY = (IPermissions) Proxy.newProxyInstance(RouteButtonTests.class.getClassLoader(), new Class<?>[] {IPermissions.class},
      (proxy, method, args) -> switch (method.getName())
      {
          case "getRank" -> null;
          case "hashCode" -> 0;
          case "equals" -> proxy == args[0];
          default -> throw new UnsupportedOperationException(method.getName());
      });

    private static IColony colony(final int id, final BlockPos center)
    {
        return (IColony) Proxy.newProxyInstance(RouteButtonTests.class.getClassLoader(), new Class<?>[] {IColony.class}, (proxy, method, args) -> switch (method.getName())
        {
            case "getID" -> id;
            case "getDimension" -> Level.OVERWORLD;
            case "getName" -> "Colonie d'essai " + id;
            case "getCenter" -> center;
            // the finished road pays colony XP to the members, read from the permissions: nobody here
            case "getPermissions" -> NOBODY;
            case "hashCode" -> id;
            case "equals" -> proxy == args[0];
            case "toString" -> "colonie d'essai " + id;
            default -> throw new UnsupportedOperationException(method.getName());
        });
    }

    /**
     * Stone ground under the whole road, so both ends stand on the same dry level. The test world is a void with each
     * test boxed in barriers: the survey takes a barrier for a building, so the box around this one comes down.
     */
    private static void ground(final GameTestHelper helper)
    {
        for (int x = -6; x <= 10; x++)
        {
            for (int z = -6; z <= LENGTH + 6; z++)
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

    @GameTest(template = "empty", batch = "routeAllies", timeoutTicks = ROAD_TICKS)
    public static void twoAlliesTraceTheirRoadFromTheButton(final GameTestHelper helper)
    {
        final MinecraftServer server = helper.getLevel().getServer();
        ground(helper);
        final BlockPos groundA = helper.absolutePos(new BlockPos(2, 0, 0));
        final BlockPos groundB = helper.absolutePos(new BlockPos(2, 0, LENGTH));
        final IColony first = colony(NEXT_COLONY.incrementAndGet(), groundA.above());
        final IColony second = colony(NEXT_COLONY.incrementAndGet(), groundB.above());
        final RouteEnds.End endA = new RouteEnds.End(groundA, null, first.getID(), -1, false);
        final RouteEnds.End endB = new RouteEnds.End(groundB, null, second.getID(), -1, false);
        final RegionalTreasury treasury = RegionalTreasury.get(server);
        final long cost = Config.ALLIANCE_ROAD_COST.get();
        treasury.credit(first, cost + 50);

        // Not allied yet: refused, nothing paid
        if (AllianceRoad.request(server, null, first, second, endA, endB) == null || treasury.balance(first) != cost + 50)
        {
            helper.fail("a road to a colony that is not an ally must be refused without paying");
            return;
        }
        final Alliances alliances = Alliances.get(server);
        alliances.doPropose(first.getID(), second.getID());
        alliances.doAccept(second.getID(), first.getID());
        if (!alliances.areAllied(first.getID(), second.getID()))
        {
            helper.fail("the two test colonies must be allied");
            return;
        }
        // The other ally has no money: it is refused, and nothing starts
        if (AllianceRoad.request(server, null, second, first, endB, endA) == null || AllianceRoad.building(first.getID(), second.getID()))
        {
            helper.fail("a treasury short of the price must be refused, and no study started");
            return;
        }
        // The button: paid by the treasury, the study starts
        final String refusal = AllianceRoad.request(server, null, first, second, endA, endB);
        if (refusal != null || treasury.balance(first) != 50)
        {
            helper.fail("the button must pay " + cost + " from the treasury and start: refusal " + refusal + ", balance " + treasury.balance(first));
            return;
        }
        if (!AllianceRoad.studying(first.getID(), second.getID()))
        {
            helper.fail("the Diplomatie tab must show the study under way");
            return;
        }
        // A second click while it is under way takes nothing
        treasury.credit(first, cost);
        if (AllianceRoad.request(server, null, first, second, endA, endB) == null || treasury.balance(first) != 50 + cost)
        {
            helper.fail("a road already under way must be refused without taking anything");
            return;
        }
        helper.succeedWhen(() -> {
            final RouteRegistry registry = RouteRegistry.get(server);
            helper.assertTrue(AllianceRoad.impossible(first.getID(), second.getID()) == AllianceRoad.WHY_NONE, "the road must have been traced");
            helper.assertFalse(AllianceRoad.building(first.getID(), second.getID()), "the site must be over");
            final int road = registry.roadBetween(first.getID(), second.getID());
            helper.assertTrue(road >= 0, "the road must be recorded between the two allies");
            helper.assertTrue(registry.pathBetween(first.getID(), second.getID()) != null, "contracts must find their way along it");
            helper.assertTrue(registry.level(road) == 1, "a new trade road is level 1");
            helper.assertTrue(registry.areLinked(first.getID(), second.getID()), "the two colonies must be linked");
            helper.assertTrue(treasury.balance(first) == 50 + cost, "the price is not given back once the road stands");
            helper.assertTrue(AllianceRoad.request(server, null, first, second, endA, endB) != null, "a second road between the same allies must be refused");
        });
    }

    @GameTest(template = "empty", batch = "routeEmpire", timeoutTicks = ROAD_TICKS)
    public static void aNewWorldHasAMarketAndTheRelaisOpensItsRoad(final GameTestHelper helper)
    {
        final MinecraftServer server = helper.getLevel().getServer();
        ground(helper);
        final BlockPos groundA = helper.absolutePos(new BlockPos(2, 0, 0));
        final BlockPos marketPos = helper.absolutePos(new BlockPos(2, 1, LENGTH));
        final IColony colony = colony(NEXT_COLONY.incrementAndGet(), groundA.above());
        final MarketSites sites = MarketSites.get(server);

        // A new world gets its market by itself, once (the test server skips it at start: it would land in a test)
        final boolean fresh = !sites.seeded() && ImperialGate.docks(server, BlockPos.ZERO).isEmpty();
        final BlockPos seeded = ImperialMarketSeed.seed(server, () -> marketPos);
        if (fresh ? !marketPos.equals(seeded) : seeded != null)
        {
            helper.fail("a new world must get its first market, a world that has one no other: fresh " + fresh + ", set at " + seeded);
            return;
        }
        if (!fresh)
        {
            // This test world already went through it (a run before this one): set the market as the seed would have
            ImperialMarketSeed.place(helper.getLevel(), marketPos);
        }
        if (ImperialMarketSeed.seed(server, () -> marketPos.east()) != null || !sites.seeded())
        {
            helper.fail("the first market is set once per world");
            return;
        }
        if (!(helper.getLevel().getBlockState(marketPos).getBlock() instanceof MarketBlock))
        {
            helper.fail("the Entrepôts de la Couronne must stand where it was set");
            return;
        }
        final BlockPos market = ImperialGate.find(server, colony, marketPos.asLong());
        if (!marketPos.equals(market))
        {
            helper.fail("the Relais must find the market as a destination, got " + market);
            return;
        }

        // « Ouvrir la route impériale », once the Relais stands: paid by the treasury
        final RegionalTreasury treasury = RegionalTreasury.get(server);
        final long cost = Config.IMPERIAL_ROAD_COST.get();
        final RouteEnds.End endA = new RouteEnds.End(groundA, null, colony.getID(), -1, false);
        final RouteEnds.End endB = new RouteEnds.End(market.below(), null, 0, -1, false);
        final ImperialRoutes routes = ImperialRoutes.get(server);
        if (routes.open(helper.getLevel(), null, colony, market, endA, endB) == null)
        {
            helper.fail("an empty treasury must be refused");
            return;
        }
        treasury.credit(colony, cost);
        final String refusal = routes.open(helper.getLevel(), null, colony, market, endA, endB);
        if (refusal != null || treasury.balance(colony) != 0 || !ImperialRoutes.isBuilding(colony.getID(), market))
        {
            helper.fail("the road must be paid and started: refusal " + refusal + ", balance " + treasury.balance(colony));
            return;
        }
        helper.succeedWhen(() -> {
            helper.assertFalse(ImperialRoutes.failed(colony.getID(), market), "the road to the market must have been traced");
            helper.assertTrue(routes.isOpen(colony.getID(), market), "the road to the market must be open");
            helper.assertFalse(ImperialRoutes.isBuilding(colony.getID(), market), "its site must be over");
            final long[] path = routes.pathOf(colony.getID(), market);
            helper.assertTrue(path != null && path.length >= LENGTH / 2, "caravans need its cells, got " + (path == null ? "none" : path.length));
        });
    }
}
