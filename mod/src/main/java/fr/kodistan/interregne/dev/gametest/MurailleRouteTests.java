package fr.kodistan.interregne.dev.gametest;

import com.minecolonies.api.colony.IColony;
import com.minecolonies.api.colony.IColonyManager;
import com.mojang.authlib.GameProfile;
import fr.kodistan.interregne.InterregneMod;
import fr.kodistan.interregne.colony.ConstructionManager;
import fr.kodistan.interregne.network.WallBuildPayload;
import fr.kodistan.interregne.politics.Wars;
import fr.kodistan.interregne.routes.RouteRegistry;
import fr.kodistan.interregne.routes.plan.RoutePlan;
import fr.kodistan.interregne.walls.WallLayout;
import fr.kodistan.interregne.walls.WallLevels;
import fr.kodistan.interregne.walls.WallRegistry;
import fr.kodistan.interregne.walls.WallTrace;
import fr.kodistan.interregne.walls.Walls;
import net.minecraft.core.BlockPos;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.HashMap;
import java.util.List;
import java.util.UUID;
import java.util.concurrent.atomic.AtomicInteger;

/**
 * A wall traced with a corner on a trade road is no longer refused: the server, through the planner's own path
 * ({@link Walls#build}), moves the tower or adds a straight stretch and lets the road through a gate. Then the
 * player's right to 64 points: the points added for the road never count against him, at the build nor at the upgrade.
 * The road is recorded in the registry without its blocks (the wall only reads the registry); it is erased at the end.
 */
@GameTestHolder(InterregneMod.MODID)
@PrefixGameTestTemplate(false)
public final class MurailleRouteTests
{
    private static final AtomicInteger NEXT = new AtomicInteger();

    private MurailleRouteTests()
    {
    }

    @GameTest(template = "empty", batch = "murailleRouteCoin", timeoutTicks = 400)
    public static void aCornerOnARoadGetsAGateAndNothingOnTheRoad(final GameTestHelper helper)
    {
        final ServerLevel level = helper.getLevel();
        // The ring west -20 to 20, north -20 to 16; the town hall well north of it, out of the wall's way
        final List<WallTrace.Point> ring = List.of(point(helper, -20, -20), point(helper, 20, -20), point(helper, 20, 16), point(helper, -20, 16));
        final BlockPos hall = new BlockPos(0, 1, -56);
        flatten(helper, -32, -64, 58, 28);
        final ServerPlayer owner = ArenaSessionTests.join(helper, new GameProfile(UUID.randomUUID(), "mur_route_" + NEXT.incrementAndGet()));
        owner.setGameMode(GameType.CREATIVE);
        final BlockPos at = helper.absolutePos(hall);
        owner.teleportTo(level, at.getX() + 0.5, at.getY() + 2, at.getZ() + 0.5, 0, 0);
        final RouteRegistry roads = RouteRegistry.get(level.getServer());
        int road = -1;
        IColony town = null;
        try
        {
            town = AdminTests.town(helper, owner, "Muraille route " + NEXT.get(), hall);
            // Walls unlock at the town hall's level 2
            town.getBuildingManager().getTownHall().setBuildingLevel(2);
            // A staircase road at 45 degrees, as the game lays them, onto the ring's north-east corner, ending inside
            final RoutePlan plan = staircase(helper, 50, -50, 0, 0);
            roads.record(plan, null, null);
            road = roads.roadCount() - 1;

            // No gate of the player's: a closed wall would be refused without the road's
            Walls.build(owner, new WallBuildPayload(town.getID(), WallTrace.flat(ring), List.of(), true, 1));
            finish(helper, town);
            final WallRegistry.Wall wall = WallRegistry.get(level.getServer()).of(town);
            helper.assertTrue(wall != null, "la muraille au coin sur la route a été refusée : " + Walls.dernierRefus());
            helper.assertTrue(wall.trace().equals(ring), "le tracé du joueur doit être enregistré tel quel : " + wall.trace());
            helper.assertTrue(wall.userGates().isEmpty(), "aucune porte du joueur : " + wall.userGates());
            helper.assertTrue(!wall.gates().isEmpty(), "la route n'a pas reçu de porte");
            helper.assertTrue(!wall.points().equals(ring), "le coin sur la route aurait dû être déplacé ou redressé : " + wall.points());

            final WallLayout layout = WallLayout.of(wall.points(), wall.closed(), wall.gates(), WallLevels.of(wall.level()),
              Walls.forgivingReader(level, new HashMap<>(wall.ground())), (x, z) -> true, Walls.huts(town));
            final int ground = helper.absolutePos(BlockPos.ZERO).getY();
            boolean covered = false;
            final StringBuilder blocked = new StringBuilder();
            for (int i = 0; i < plan.length(); i++)
            {
                final int x = plan.x[i];
                final int z = plan.z[i];
                WallLayout.Gate in = null;
                for (final WallLayout.Gate gate : layout.gates())
                {
                    final int along = (x - gate.x()) * gate.ux() + (z - gate.z()) * gate.uz();
                    final int across = -(x - gate.x()) * gate.uz() + (z - gate.z()) * gate.ux();
                    if (Math.abs(along) <= WallLayout.GATE_HALF && Math.abs(across) <= gate.depth() + 1)
                    {
                        in = gate;
                        covered |= gate.status() == WallLayout.Status.OK && Math.abs(along) <= WallLayout.PASSAGE_HALF;
                    }
                }
                if (in != null)
                {
                    // The gatehouse: its passage is the way through, checked above
                    continue;
                }
                for (int y = 1; y <= 3; y++)
                {
                    final BlockState state = level.getBlockState(new BlockPos(x, ground + y, z));
                    if (!state.isAir())
                    {
                        final BlockPos rel = helper.relativePos(new BlockPos(x, ground + y, z));
                        blocked.append(' ').append(state.getBlock()).append('@').append(rel.getX()).append(',').append(rel.getY()).append(',').append(rel.getZ());
                    }
                }
            }
            helper.assertTrue(covered, "aucune porte OK n'ouvre son passage sur l'axe de la route : " + layout.gates());
            helper.assertTrue(blocked.isEmpty(), "des blocs de muraille sont sur l'axe de la route :" + blocked);
            helper.succeed();
        }
        finally
        {
            if (road >= 0)
            {
                roads.erase(road);
            }
            cleanUp(helper, town, owner, () -> flatten(helper, -32, -64, 58, 28), -32, -64, 58, 28);
        }
    }

    @GameTest(template = "empty", batch = "murailleRoute64", timeoutTicks = 600)
    public static void sixtyFourPointsWithACornerOnARoadThenAnUpgrade(final GameTestHelper helper)
    {
        final ServerLevel level = helper.getLevel();
        final int half = 100;
        final List<WallTrace.Point> trace = ring64(helper, half);
        helper.assertTrue(trace.size() == WallLayout.MAX_POINTS, "mise en place : " + trace.size() + " points au lieu de " + WallLayout.MAX_POINTS);
        final BlockPos hall = new BlockPos(0, 1, 0);
        flattenRing(helper, half);
        final ServerPlayer owner = ArenaSessionTests.join(helper, new GameProfile(UUID.randomUUID(), "mur_64_" + NEXT.incrementAndGet()));
        owner.setGameMode(GameType.CREATIVE);
        final BlockPos at = helper.absolutePos(hall);
        owner.teleportTo(level, at.getX() + 0.5, at.getY() + 2, at.getZ() + 0.5, 0, 0);
        final RouteRegistry roads = RouteRegistry.get(level.getServer());
        int road = -1;
        IColony town = null;
        try
        {
            town = AdminTests.town(helper, owner, "Muraille 64 " + NEXT.get(), hall);
            town.getBuildingManager().getTownHall().setBuildingLevel(3);
            // Room for a ring of this size: 8 chunks claimed round the town hall, as a grown town has
            if (town instanceof com.minecolonies.core.colony.Colony real)
            {
                com.minecolonies.core.util.ChunkDataHelper.staticClaimInRange(real, true, town.getCenter(), 8, level, false);
            }
            final RoutePlan plan = staircase(helper, half + 30, -half - 30, half - 40, -half + 40);
            roads.record(plan, null, null);
            road = roads.roadCount() - 1;

            Walls.build(owner, new WallBuildPayload(town.getID(), WallTrace.flat(trace), List.of(), true, 1));
            finish(helper, town);
            final WallRegistry registry = WallRegistry.get(level.getServer());
            final WallRegistry.Wall first = registry.of(town);
            helper.assertTrue(first != null, "le tracé de 64 points avec un coin sur la route a été refusé : " + Walls.dernierRefus());
            helper.assertTrue(first.trace().size() == WallLayout.MAX_POINTS, "le dessin enregistré doit garder ses 64 points : " + first.trace().size());
            helper.assertTrue(!first.gates().isEmpty(), "la route n'a pas reçu de porte");
            InterregneMod.LOGGER.info("MurailleRouteTests: 64 points drawn, {} built, gates {}", first.points().size(), first.gates());

            // The upgrade sends the player's drawing again (what the planner loads back): accepted at level 2
            Walls.build(owner, new WallBuildPayload(town.getID(), WallTrace.flat(first.trace()), WallTrace.flat(first.userGates()), true, 2));
            finish(helper, town);
            final WallRegistry.Wall second = registry.of(town);
            helper.assertTrue(second != null && second.level() == 2, "l'amélioration au niveau 2 a été refusée : " + Walls.dernierRefus());
            helper.assertTrue(second.trace().equals(first.trace()), "l'amélioration a changé le dessin du joueur");
            helper.succeed();
        }
        finally
        {
            if (road >= 0)
            {
                roads.erase(road);
            }
            cleanUp(helper, town, owner, () -> {
                flattenRing(helper, half);
                flatten(helper, -3, -3, 3, 3);
            }, -half - 10, -half - 10, half + 10, half + 10);
        }
    }

    /**
     * Sixty-four points round a square of this half-side centred on the test, the north-east corner (on the road)
     * with 40 blocks clear on either side, the others spread evenly along the rest of the way round.
     */
    private static List<WallTrace.Point> ring64(final GameTestHelper helper, final int half)
    {
        final int clear = 40;
        // From 40 blocks south of the corner, clockwise (south, west, north) to 40 blocks west of it
        final int[][] path = {{half, -half + clear}, {half, half}, {-half, half}, {-half, -half}, {half - clear, -half}};
        final double[] lengths = new double[path.length - 1];
        double total = 0;
        for (int i = 0; i < lengths.length; i++)
        {
            lengths[i] = Math.abs(path[i + 1][0] - path[i][0]) + Math.abs(path[i + 1][1] - path[i][1]);
            total += lengths[i];
        }
        final List<WallTrace.Point> points = new ArrayList<>();
        points.add(point(helper, half, -half));
        final int along = WallLayout.MAX_POINTS - 1;
        for (int k = 0; k < along; k++)
        {
            double d = total * k / (along - 1);
            int i = 0;
            while (i < lengths.length - 1 && d > lengths[i])
            {
                d -= lengths[i];
                i++;
            }
            final double t = lengths[i] == 0 ? 0 : Math.min(1, d / lengths[i]);
            final int x = (int) Math.round(path[i][0] + (path[i + 1][0] - path[i][0]) * t);
            final int z = (int) Math.round(path[i][1] + (path[i + 1][1] - path[i][1]) * t);
            points.add(point(helper, x, z));
        }
        return points;
    }

    /**
     * A road from one point to the other, relative to the test, as a staircase hugging the straight line (roads only go
     * in 4 directions), on the test's ground.
     */
    private static RoutePlan staircase(final GameTestHelper helper, final int x0, final int z0, final int x1, final int z1)
    {
        final List<int[]> cells = new ArrayList<>();
        int x = x0;
        int z = z0;
        cells.add(new int[] {x, z});
        while (x != x1 || z != z1)
        {
            final long errX = Math.abs((long) (z1 - z0) * (x + Integer.signum(x1 - x) - x0) - (long) (x1 - x0) * (z - z0));
            final long errZ = Math.abs((long) (z1 - z0) * (x - x0) - (long) (x1 - x0) * (z + Integer.signum(z1 - z) - z0));
            if (x != x1 && (z == z1 || errX <= errZ))
            {
                x += Integer.signum(x1 - x);
            }
            else
            {
                z += Integer.signum(z1 - z);
            }
            cells.add(new int[] {x, z});
        }
        final int n = cells.size();
        final int[] xs = new int[n];
        final int[] ys = new int[n];
        final int[] zs = new int[n];
        for (int i = 0; i < n; i++)
        {
            final BlockPos pos = helper.absolutePos(new BlockPos(cells.get(i)[0], 0, cells.get(i)[1]));
            xs[i] = pos.getX();
            ys[i] = pos.getY();
            zs[i] = pos.getZ();
        }
        final byte[] mode = new byte[n];
        Arrays.fill(mode, RoutePlan.SURFACE);
        final byte[] width = new byte[n];
        Arrays.fill(width, (byte) 3);
        return RoutePlan.restore(xs, zs, ys, mode, new boolean[n], width);
    }

    private static WallTrace.Point point(final GameTestHelper helper, final int x, final int z)
    {
        final BlockPos pos = helper.absolutePos(new BlockPos(x, 0, z));
        return new WallTrace.Point(pos.getX(), pos.getZ());
    }

    /** Grass at y = 0 on dirt, air above, over this rectangle (relative to the test). */
    private static void flatten(final GameTestHelper helper, final int x0, final int z0, final int x1, final int z1)
    {
        for (int x = x0; x <= x1; x++)
        {
            for (int z = z0; z <= z1; z++)
            {
                column(helper, x, z);
            }
        }
    }

    /** The same, only on the band a ring of this half-side stands on. */
    private static void flattenRing(final GameTestHelper helper, final int half)
    {
        final int band = 10;
        for (int x = -half - band; x <= half + band; x++)
        {
            for (int z = -half - band; z <= half + band; z++)
            {
                final boolean onRing = Math.abs(Math.abs(x) - half) <= band && Math.abs(z) <= half + band
                                         || Math.abs(Math.abs(z) - half) <= band && Math.abs(x) <= half + band;
                if (onRing)
                {
                    column(helper, x, z);
                }
            }
        }
    }

    private static void column(final GameTestHelper helper, final int x, final int z)
    {
        final ServerLevel level = helper.getLevel();
        for (int y = -2; y <= 22; y++)
        {
            final BlockState state = y > 0 ? Blocks.AIR.defaultBlockState() : y == 0 ? Blocks.GRASS_BLOCK.defaultBlockState() : Blocks.DIRT.defaultBlockState();
            level.setBlock(helper.absolutePos(new BlockPos(x, y, z)), state, Block.UPDATE_CLIENTS);
        }
    }

    private static void finish(final GameTestHelper helper, final IColony town)
    {
        final ConstructionManager.SiteView site = ConstructionManager.sitesOf(town).stream().filter(ConstructionManager.SiteView::wall).findFirst().orElse(null);
        helper.assertTrue(site != null, "aucun chantier de muraille lancé : " + Walls.dernierRefus());
        helper.assertTrue(ConstructionManager.finishNow(town, site.anchor()), "le chantier de muraille n'a pas fini");
    }

    /** Nothing of the wall, the town or its player may be left for the tests run after it in the same place. */
    private static void cleanUp(final GameTestHelper helper, final IColony town, final ServerPlayer owner, final Runnable flatten, final int x0, final int z0,
      final int x1, final int z1)
    {
        final ServerLevel level = helper.getLevel();
        if (town != null)
        {
            WallRegistry.get(level.getServer()).remove(town);
            Wars.get(level.getServer()).removeColony(town.getID());
            IColonyManager.getInstance().deleteColonyByWorld(town.getID(), false, level);
        }
        flatten.run();
        level.getEntitiesOfClass(net.minecraft.world.entity.item.ItemEntity.class, new net.minecraft.world.phys.AABB(
          helper.absolutePos(new BlockPos(x0, -4, z0)).getCenter(), helper.absolutePos(new BlockPos(x1, 24, z1)).getCenter()))
          .forEach(net.minecraft.world.entity.Entity::discard);
        ArenaSessionTests.leave(owner);
    }
}
