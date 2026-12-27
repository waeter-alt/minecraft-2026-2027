package fr.kodistan.interregne.dev.gametest;

import com.minecolonies.api.colony.IColony;
import com.minecolonies.api.colony.permissions.IPermissions;
import fr.kodistan.interregne.Config;
import fr.kodistan.interregne.InterregneMod;
import fr.kodistan.interregne.commerce.ImperialRoutes;
import fr.kodistan.interregne.economy.RegionalTreasury;
import fr.kodistan.interregne.routes.RouteEnds;
import fr.kodistan.interregne.routes.RouteRegistry;
import fr.kodistan.interregne.routes.plan.RoutePlan;
import net.minecraft.core.BlockPos;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.server.MinecraftServer;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Blocks;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

import java.lang.reflect.Proxy;
import java.util.Arrays;
import java.util.concurrent.atomic.AtomicInteger;

/**
 * A town's road to the Empire that meets one already built ends on it: only its branch is built, part of its price
 * ({@code imperialRoadJoinShare}) goes back to the treasury, and its caravans get the whole way to the destination
 * (the branch, then the road it joined). The first road is recorded as built without its blocks (the planner only reads
 * the registry); the second is studied, built and recorded for real. Both are taken out of the registry at the end.
 */
@GameTestHolder(InterregneMod.MODID)
@PrefixGameTestTemplate(false)
public final class ImperialJonctionTests
{
    /** Ids no other test uses (roads and treasuries are saved with the test world, kept from one run to the next). */
    private static final AtomicInteger NEXT_COLONY = new AtomicInteger(900_000_000 + (int) (System.currentTimeMillis() / 1000 % 100_000_000) * 4);
    /** The study surveys the land around, then the site takes {@code imperialRoadSeconds}. */
    private static final int ROAD_TICKS = 6000;
    /** Length of the first road, along z, in blocks. */
    private static final int LENGTH = 32;

    private ImperialJonctionTests()
    {
    }

    private static final IPermissions NOBODY = (IPermissions) Proxy.newProxyInstance(ImperialJonctionTests.class.getClassLoader(), new Class<?>[] {IPermissions.class},
      (proxy, method, args) -> switch (method.getName())
      {
          case "getRank" -> null;
          case "hashCode" -> 0;
          case "equals" -> proxy == args[0];
          default -> throw new UnsupportedOperationException(method.getName());
      });

    private static IColony colony(final int id, final BlockPos center)
    {
        return (IColony) Proxy.newProxyInstance(ImperialJonctionTests.class.getClassLoader(), new Class<?>[] {IColony.class}, (proxy, method, args) -> switch (method.getName())
        {
            case "getID" -> id;
            case "getDimension" -> Level.OVERWORLD;
            case "getName" -> "Ville d'essai " + id;
            case "getCenter" -> center;
            // the finished road pays colony XP to the members, read from the permissions: nobody here
            case "getPermissions" -> NOBODY;
            case "hashCode" -> id;
            case "equals" -> proxy == args[0];
            case "toString" -> "ville d'essai " + id;
            default -> throw new UnsupportedOperationException(method.getName());
        });
    }

    private static void ground(final GameTestHelper helper)
    {
        for (int x = -6; x <= 30; x++)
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

    /** A straight road along z at this x, on the ground, as the registry records one built. */
    private static RoutePlan straight(final int x, final int y, final int fromZ, final int toZ)
    {
        final int n = toZ - fromZ + 1;
        final int[] xs = new int[n];
        final int[] ys = new int[n];
        final int[] zs = new int[n];
        for (int i = 0; i < n; i++)
        {
            xs[i] = x;
            ys[i] = y;
            zs[i] = fromZ + i;
        }
        final byte[] mode = new byte[n];
        Arrays.fill(mode, RoutePlan.SURFACE);
        final byte[] half = new byte[n];
        Arrays.fill(half, (byte) 3);
        return RoutePlan.restore(xs, zs, ys, mode, new boolean[n], half);
    }

    @GameTest(template = "empty", batch = "routeJonction", timeoutTicks = ROAD_TICKS)
    public static void aRoadThatMeetsAnImperialRoadIsGraftedPaidHalfAndLeadsAllTheWay(final GameTestHelper helper)
    {
        final MinecraftServer server = helper.getLevel().getServer();
        ground(helper);
        final RouteRegistry registry = RouteRegistry.get(server);
        final ImperialRoutes routes = ImperialRoutes.get(server);
        final RegionalTreasury treasury = RegionalTreasury.get(server);
        final BlockPos market = helper.absolutePos(new BlockPos(2, 1, LENGTH));
        final BlockPos startFirst = helper.absolutePos(new BlockPos(2, 0, 0));

        // The first town's road to the Empire, already built: straight north-south up to the destination
        final IColony first = colony(NEXT_COLONY.incrementAndGet(), startFirst.above());
        final RoutePlan firstPlan = straight(startFirst.getX(), startFirst.getY(), startFirst.getZ(), market.getZ());
        registry.record(firstPlan, new RouteEnds.End(startFirst, null, first.getID(), -1, false),
          new RouteEnds.End(market.below(), null, RouteRegistry.EMPIRE, -1, false));
        final int firstRoad = registry.roadCount() - 1;
        final BlockPos[] firstCells = registry.pathThrough(firstRoad);
        if (firstCells == null || firstCells.length != firstPlan.length())
        {
            helper.fail("set-up: the first road must be recorded whole, got " + (firstCells == null ? "none" : firstCells.length));
            return;
        }
        final long[] firstPath = Arrays.stream(firstCells).mapToLong(BlockPos::asLong).toArray();
        routes.complete(first.getID(), market, firstPath);

        // A second town east of it: its road to the same destination, opened from the Relais and paid in full
        final BlockPos startSecond = helper.absolutePos(new BlockPos(24, 0, 8));
        final IColony second = colony(NEXT_COLONY.incrementAndGet(), startSecond.above());
        final long cost = Config.IMPERIAL_ROAD_COST.get();
        final long back = ImperialRoutes.joinRefund(cost, Config.IMPERIAL_ROAD_JOIN_SHARE.get());
        // Paid by both: what comes back must be shared as if the branch alone had been paid
        final long carried = cost - back / 2;
        treasury.credit(second, cost - carried);
        final net.minecraft.server.level.ServerPlayer player = OrPorteTests.joueur(helper, carried);
        // The end the Relais gives is the Empire's whatever colony it says: open() names it
        final String refusal = routes.open(helper.getLevel(), player, second, market, new RouteEnds.End(startSecond, null, second.getID(), -1, false),
          new RouteEnds.End(market.below(), null, 0, -1, false));
        if (refusal != null || treasury.balance(second) != 0 || OrPorteTests.bourse(player) != 0)
        {
            ArenaSessionTests.leave(player);
            registry.erase(firstRoad);
            helper.fail("the road must be paid in full before its study: refusal " + refusal + ", balance " + treasury.balance(second));
            return;
        }
        helper.succeedWhen(() -> {
            helper.assertFalse(ImperialRoutes.failed(second.getID(), market), "the second road must have been traced");
            helper.assertTrue(routes.isOpen(second.getID(), market), "the second road must be open");
            helper.assertFalse(ImperialRoutes.isBuilding(second.getID(), market), "its site must be over");
            int own = -1;
            for (int i = 0; i < registry.roadCount(); i++)
            {
                final int[] ends = registry.colonies(i);
                if (ends[0] == second.getID() && ends[1] == RouteRegistry.EMPIRE)
                {
                    own = i;
                }
            }
            helper.assertTrue(own >= 0, "the second road must be recorded as leading to the Empire");
            final long[] path = routes.pathOf(second.getID(), market);
            helper.assertTrue(path != null && path.length > 1, "caravans need the second road's cells");
            final BlockPos last = BlockPos.of(path[path.length - 1]);
            helper.assertTrue(last.getX() == market.getX() && last.getZ() == market.getZ(),
              "the caravans' way must run all the way to the destination " + market.below().toShortString() + ", it ends at " + last.toShortString());
            final BlockPos firstCell = BlockPos.of(path[0]);
            helper.assertTrue(Math.abs(firstCell.getX() - startSecond.getX()) <= 3 && Math.abs(firstCell.getZ() - startSecond.getZ()) <= 3,
              "the caravans' way must start at the second town, it starts at " + firstCell.toShortString());
            helper.assertTrue(registry.path(own).length < path.length,
              "only the branch is built: " + registry.path(own).length + " cells of its own for a way of " + path.length
                + " (did the road end on the first one?)");
            final long bourse = OrPorteTests.bourse(player);
            helper.assertTrue(bourse == Math.min(back, carried) && treasury.balance(second) == back - bourse,
              "a grafted road gives " + back + " of its " + cost + " back, the player's coins first: purse " + bourse + ", balance " + treasury.balance(second));
            ArenaSessionTests.leave(player);
            // The roads lie outside the small template: a test placed next to this one later must not find them across its ground
            registry.erase(own);
            registry.erase(firstRoad);
            routes.forget(first.getID());
            routes.forget(second.getID());
        });
    }
}
