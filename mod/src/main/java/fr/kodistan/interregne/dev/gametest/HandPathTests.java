package fr.kodistan.interregne.dev.gametest;

import com.ldtteam.structurize.storage.StructurePacks;
import com.minecolonies.api.blocks.ModBlocks;
import com.minecolonies.api.colony.IColony;
import com.minecolonies.api.colony.IColonyManager;
import com.minecolonies.api.tileentities.AbstractTileEntityColonyBuilding;
import com.mojang.authlib.GameProfile;
import fr.kodistan.interregne.InterregneMod;
import fr.kodistan.interregne.colony.BuildCosts;
import fr.kodistan.interregne.colony.ConstructionManager;
import fr.kodistan.interregne.colony.RouteSite;
import fr.kodistan.interregne.economy.RegionalTreasury;
import fr.kodistan.interregne.economy.TreasuryPayment;
import fr.kodistan.interregne.economy.Wallet;
import fr.kodistan.interregne.routes.HandPath;
import fr.kodistan.interregne.routes.HandPathPayload;
import fr.kodistan.interregne.routes.HandPaths;
import fr.kodistan.interregne.routes.PathWork;
import fr.kodistan.interregne.routes.RouteStep;
import fr.kodistan.interregne.routes.RouteWork;
import fr.kodistan.interregne.tutorial.Tutorial;
import fr.kodistan.interregne.walls.Terrain;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.Registry;
import net.minecraft.core.registries.Registries;
import net.minecraft.data.worldgen.features.TreeFeatures;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestAssertException;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceKey;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.tags.BlockTags;
import net.minecraft.util.RandomSource;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.LeavesBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.levelgen.feature.ConfiguredFeature;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;
import net.neoforged.neoforge.items.wrapper.PlayerMainInvWrapper;
import net.neoforged.neoforge.network.handling.IPayloadContext;
import org.jetbrains.annotations.Nullable;

import java.lang.reflect.Field;
import java.lang.reflect.Proxy;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.locks.LockSupport;
import java.util.function.IntPredicate;

/**
 * A path traced by hand, laid on real ground: run with {@code ./gradlew runGameTestServer}. Two kinds of tests: the line and
 * what is set, on a meadow whose ground is read by hand because the test structure sits under a roof of barriers that the real
 * reading would take for it; and the whole order as the server receives it ({@link HandPaths#onBuild}), in a town on open
 * ground: time, price, refusals, lock. The pace of {@link RouteSite} itself is checked here too, both ways.
 */
@GameTestHolder(InterregneMod.MODID)
@PrefixGameTestTemplate(false)
public final class HandPathTests
{
    private HandPathTests()
    {
    }

    /** A strip of grass five long and three wide, with a flower on the line. */
    private static void meadow(final GameTestHelper helper)
    {
        for (int x = 0; x < 5; x++)
        {
            for (int z = 1; z <= 3; z++)
            {
                helper.setBlock(new BlockPos(x, 1, z), Blocks.GRASS_BLOCK);
                helper.setBlock(new BlockPos(x, 2, z), Blocks.AIR);
            }
        }
        helper.setBlock(new BlockPos(2, 2, 2), Blocks.DANDELION);
    }

    /** The meadow's ground, and nothing known outside it. */
    private static HandPath.Ground meadowGround(final GameTestHelper helper)
    {
        final BlockPos origin = helper.absolutePos(BlockPos.ZERO);
        final int y = origin.getY() + 1;
        return (x, z) -> x >= origin.getX() && x < origin.getX() + 5 && z >= origin.getZ() + 1 && z <= origin.getZ() + 3
                           ? new Terrain.Probe(y, false, false, true) : Terrain.Probe.UNKNOWN;
    }

    private static void lay(final ServerLevel level, final PathWork work)
    {
        for (int i = 0; i < work.cells(); i++)
        {
            for (final RouteStep step : work.slice(i))
            {
                level.setBlock(step.pos(), step.state(), 3);
            }
        }
    }

    private static List<int[]> acrossTheMeadow(final GameTestHelper helper)
    {
        final BlockPos from = helper.absolutePos(new BlockPos(0, 1, 2));
        final BlockPos to = helper.absolutePos(new BlockPos(4, 1, 2));
        return List.of(new int[] {from.getX(), from.getZ()}, new int[] {to.getX(), to.getZ()});
    }

    @GameTest(template = "empty")
    public static void pathTreadsGrassAndClearsFlowers(final GameTestHelper helper)
    {
        meadow(helper);
        final ServerLevel level = helper.getLevel();
        final HandPath.Ground ground = meadowGround(helper);
        final HandPath.Plan plan = HandPath.analyse(acrossTheMeadow(helper), ground, (x, z) -> true);
        if (!plan.valid())
        {
            helper.fail("the meadow should be a valid path: " + HandPath.refusal(plan));
            return;
        }
        lay(level, new PathWork(level, plan.cells(), (x, z) -> true, ground));
        for (int x = 0; x < 5; x++)
        {
            for (int z = 1; z <= 3; z++)
            {
                final BlockPos at = helper.absolutePos(new BlockPos(x, 1, z));
                if (!level.getBlockState(at).is(Blocks.DIRT_PATH))
                {
                    helper.fail("column " + x + "," + z + " is not a path: " + level.getBlockState(at));
                    return;
                }
            }
        }
        if (!level.getBlockState(helper.absolutePos(new BlockPos(2, 2, 2))).isAir())
        {
            helper.fail("the flower on the line was not cleared");
            return;
        }
        helper.succeed();
    }

    @GameTest(template = "empty")
    public static void pathStaysInsideTheClaim(final GameTestHelper helper)
    {
        meadow(helper);
        final ServerLevel level = helper.getLevel();
        final HandPath.Ground ground = meadowGround(helper);
        // The colony ends at the middle row: the side columns of z = 3 are not its land
        final int middle = helper.absolutePos(new BlockPos(0, 1, 2)).getZ();
        final HandPath.Claim claim = (x, z) -> z <= middle;
        final HandPath.Plan plan = HandPath.analyse(acrossTheMeadow(helper), ground, claim);
        if (!plan.valid())
        {
            helper.fail("the line itself is inside the claim: " + HandPath.refusal(plan));
            return;
        }
        lay(level, new PathWork(level, plan.cells(), claim, ground));
        if (!level.getBlockState(helper.absolutePos(new BlockPos(2, 1, 3))).is(Blocks.GRASS_BLOCK))
        {
            helper.fail("a column outside the colony was laid");
            return;
        }
        if (!level.getBlockState(helper.absolutePos(new BlockPos(2, 1, 2))).is(Blocks.DIRT_PATH))
        {
            helper.fail("the line was not laid");
            return;
        }
        helper.succeed();
    }

    // --- The whole order, in a town ---

    private static final String PACK = "Medieval Spruce";
    private static final int RX = 24;
    private static final int RZ = 8;
    private static final int LOW = 8;
    private static final int TOP = 30;
    private static final int FLAGS = Block.UPDATE_CLIENTS | Block.UPDATE_KNOWN_SHAPE;

    /** A flat strip of grass in a town of its own, far over the test structures, and the player who orders. */
    private record Town(ServerLevel level, BlockPos o, BlockPos hall, ServerPlayer player, IColony colony)
    {
        int ground()
        {
            return o.getY() + 4;
        }

        BlockPos at(final int dx, final int dz)
        {
            return new BlockPos(o.getX() + dx, ground(), o.getZ() + dz);
        }

        long money()
        {
            return TreasuryPayment.available(player, colony);
        }

        void give(final long amount)
        {
            Wallet.give(new PlayerMainInvWrapper(player.getInventory()), amount, stack -> player.drop(stack, false));
        }

        /** The order as it comes from the client: a straight run along x, at this z. */
        void order(final int dz)
        {
            HandPaths.onBuild(new HandPathPayload(colony.getID(), List.of(o.getX() - 20, o.getZ() + dz, o.getX() + 20, o.getZ() + dz)), from(player));
        }

        /** Columns of the run at this z, three wide, that are trodden and clear above. */
        int laid(final int dz)
        {
            int n = 0;
            for (int x = -20; x <= 20; x++)
            {
                for (int z = dz - 1; z <= dz + 1; z++)
                {
                    if (level.getBlockState(at(x, z)).is(Blocks.DIRT_PATH) && level.getBlockState(at(x, z).above()).isAir())
                    {
                        n++;
                    }
                }
            }
            return n;
        }

        void remove()
        {
            ArenaSessionTests.leave(player);
            IColonyManager.getInstance().deleteColonyByWorld(colony.getID(), false, level);
            fill(level, o, RX, RZ, true);
            fill(level, hall.below(4), 4, 4, true);
        }
    }

    private static final int COLUMNS = 41 * 3;

    private static IPayloadContext from(final ServerPlayer player)
    {
        return (IPayloadContext) Proxy.newProxyInstance(HandPathTests.class.getClassLoader(), new Class<?>[] {IPayloadContext.class}, (proxy, method, args) -> {
            if ("player".equals(method.getName()))
            {
                return player;
            }
            throw new UnsupportedOperationException(method.getName());
        });
    }

    private static void fill(final ServerLevel level, final BlockPos o, final int rx, final int rz, final boolean empty)
    {
        for (final BlockPos pos : BlockPos.betweenClosed(o.offset(-rx, -LOW, -rz), o.offset(rx, TOP, rz)))
        {
            final int depth = o.getY() + 4 - pos.getY();
            final Block block = empty || depth < 0 ? Blocks.AIR : depth == 0 ? Blocks.GRASS_BLOCK : Blocks.DIRT;
            if (!level.getBlockState(pos).is(block))
            {
                level.removeBlockEntity(pos);
                level.setBlock(pos, block.defaultBlockState(), FLAGS);
            }
        }
    }

    private static Town town(final GameTestHelper helper, final String name)
    {
        StructurePacks.waitUntilFinishedLoading();
        final ServerLevel level = helper.getLevel();
        final BlockPos o = helper.absolutePos(new BlockPos(1, LOW, 1));
        fill(level, o, RX, RZ, false);
        final ServerPlayer player = ArenaSessionTests.join(helper, new GameProfile(UUID.randomUUID(), name));
        player.moveTo(o.getX() + 0.5, o.getY() + 24, o.getZ() + 0.5);
        final BlockPos hall = o.offset(0, 4, -(RZ + 14));
        for (final BlockPos pos : BlockPos.betweenClosed(hall.offset(-2, -1, -2), hall.offset(2, -1, 2)))
        {
            level.setBlock(pos, Blocks.STONE.defaultBlockState(), Block.UPDATE_ALL);
        }
        final BlockState hut = ModBlocks.blockHutTownHall.defaultBlockState();
        level.setBlock(hall, hut, Block.UPDATE_ALL);
        ModBlocks.blockHutTownHall.setPlacedBy(level, hall, hut, null, ItemStack.EMPTY);
        if (!(level.getBlockEntity(hall) instanceof AbstractTileEntityColonyBuilding entity))
        {
            throw new GameTestAssertException("set-up: no town hall");
        }
        entity.setStructurePack(StructurePacks.getStructurePack(PACK));
        entity.setBlueprintPath("fundamentals/townhall1.blueprint");
        final IColony colony = IColonyManager.getInstance().createColony(level, hall, player, name, PACK);
        if (colony == null)
        {
            throw new GameTestAssertException("set-up: no town");
        }
        colony.getBuildingManager().addNewBuilding(entity, level);
        Tutorial.exempt(colony);
        final Town town = new Town(level, o, hall, player, colony);
        final RegionalTreasury treasury = RegionalTreasury.get(level.getServer());
        treasury.spend(colony, treasury.balance(colony));
        player.getInventory().clearContent();
        return town;
    }

    private static void check(final boolean ok, final String message)
    {
        if (!ok)
        {
            throw new GameTestAssertException(message);
        }
    }

    /** Plays {@code step} each tick with the tick's number until it says it is over, then takes the town away, passed or failed. */
    private static void play(final GameTestHelper helper, final Town town, final IntPredicate step)
    {
        final int[] tick = {0};
        final boolean[] over = {false};
        final CompletableFuture<?>[] light = {null};
        helper.onEachTick(() -> {
            if (over[0])
            {
                // Light still pending would fail the lighting tests after this one
                if (light[0] != null && light[0].isDone())
                {
                    helper.succeed();
                }
                LockSupport.parkNanos(5_000_000L);
                return;
            }
            try
            {
                over[0] = step.test(tick[0]++);
            }
            catch (final RuntimeException e)
            {
                over[0] = true;
                town.remove();
                throw e;
            }
            if (over[0])
            {
                town.remove();
                light[0] = town.level().getChunkSource().getLightEngine().waitForPendingTasks(town.o().getX() >> 4, town.o().getZ() >> 4);
            }
        });
    }

    /**
     * Too poor: refused, nothing taken, nothing laid. Then paid: the exact price, the whole path with its tree down in less
     * than 20 ticks, a second order refused free of charge meanwhile and accepted afterwards.
     */
    @GameTest(template = "empty", batch = "chemin_commande", timeoutTicks = 1200)
    public static void anOrderedPathIsLaidWithinTheSecond(final GameTestHelper helper)
    {
        final Town town = town(helper, "chemin_commande");
        final long price = BuildCosts.forPath(41);
        final ServerLevel level = town.level();
        // On the side of the run: its centre line is clear, the column beside it carries the trunk
        final BlockPos trunk = town.at(6, -3).above();
        level.registryAccess().registryOrThrow(Registries.CONFIGURED_FEATURE).getOrThrow(TreeFeatures.OAK)
          .place(level, level.getChunkSource().getGenerator(), RandomSource.create(7), trunk);
        final int[] doneAt = {-1};
        final int start = 20;
        play(helper, town, tick -> {
            if (tick == 0)
            {
                check(price > 1, "set-up: a path must cost something, got " + price);
                check(level.getBlockState(trunk).is(BlockTags.LOGS), "set-up: no tree");
                town.give(price - 1);
                town.order(-4);
                check(town.money() == price - 1, "a refused order took money: " + town.money());
            }
            else if (tick == start)
            {
                check(town.laid(-4) == 0, "a refused order laid " + town.laid(-4) + " columns");
                town.give(2 * price + 1);
                final long before = town.money();
                town.order(-4);
                check(before - town.money() == price, "took " + (before - town.money()) + " instead of " + price);
                final long after = town.money();
                town.order(4);
                check(town.money() == after, "a second order during the laying took money");
            }
            else if (tick > start && doneAt[0] < 0)
            {
                if (town.laid(-4) == COLUMNS)
                {
                    doneAt[0] = tick - start;
                    check(doneAt[0] < 20, "laid in " + doneAt[0] + " ticks");
                    InterregneMod.LOGGER.info("[chemin] 41 cells and a tree laid in {} ticks", doneAt[0]);
                }
                check(tick - start < 20, "after 20 ticks, " + town.laid(-4) + " columns of " + COLUMNS);
            }
            else if (tick == start + 25)
            {
                check(level.getBlockState(trunk).isAir(), "the tree on the path still stands");
                check(town.laid(4) == 0, "the order refused during the laying was laid");
                final long before = town.money();
                town.order(4);
                check(before - town.money() == price, "the second path was not accepted once the first was laid");
            }
            else if (tick == start + 45)
            {
                check(town.laid(4) == COLUMNS, "the second path is not whole: " + town.laid(4));
                return true;
            }
            return false;
        });
    }

    /** The lock goes with a path given up half way: the town can order again. */
    @GameTest(template = "empty", batch = "chemin_abandon", timeoutTicks = 1200)
    public static void aPathGivenUpFreesTheTown(final GameTestHelper helper)
    {
        final Town town = town(helper, "chemin_abandon");
        final long price = BuildCosts.forPath(41);
        play(helper, town, tick -> {
            if (tick == 0)
            {
                town.give(2 * price);
                town.order(-4);
            }
            else if (tick == 4)
            {
                final int laid = town.laid(-4);
                check(laid > 0 && laid < COLUMNS, "set-up: the path should be half laid, got " + laid);
                ConstructionManager.abandonRoads();
                town.order(4);
                check(town.money() == 0, "the town is still locked after a path given up");
            }
            else if (tick == 24)
            {
                check(town.laid(4) == COLUMNS, "the path ordered next is not whole: " + town.laid(4));
                return true;
            }
            return false;
        });
    }

    // --- Through a wood ---

    private static final int WOOD_RZ = 16;
    private static final int HEADROOM = 3;

    /** The logs and natural leaves standing over the strip. */
    private static void standingWood(final Town ground, final Set<BlockPos> logs, final Set<BlockPos> leaves)
    {
        for (final BlockPos pos : BlockPos.betweenClosed(ground.o().offset(-RX - 8, 0, -WOOD_RZ - 8), ground.o().offset(RX + 8, TOP + 8, WOOD_RZ + 8)))
        {
            final BlockState state = ground.level().getBlockState(pos);
            if (state.is(BlockTags.LOGS))
            {
                logs.add(pos.immutable());
            }
            else if (state.getBlock() instanceof LeavesBlock)
            {
                leaves.add(pos.immutable());
            }
        }
    }

    /** Those of these leaves that these logs hold, by the game's rule: six leaves from a log at most. */
    private static Set<BlockPos> held(final Set<BlockPos> logs, final Set<BlockPos> leaves)
    {
        final Set<BlockPos> out = new HashSet<>();
        Set<BlockPos> ring = logs;
        for (int reach = 0; reach < 6; reach++)
        {
            final Set<BlockPos> next = new HashSet<>();
            for (final BlockPos from : ring)
            {
                for (final Direction dir : Direction.values())
                {
                    final BlockPos near = from.relative(dir);
                    if (leaves.contains(near) && out.add(near))
                    {
                        next.add(near);
                    }
                }
            }
            ring = next;
        }
        return out;
    }

    /** Trees whose crowns touch, on the run and beside it; the birches of the two far rows are never on it. */
    private static void plant(final Town ground, final long seed)
    {
        final RandomSource random = RandomSource.create(seed);
        final List<ResourceKey<ConfiguredFeature<?, ?>>> kinds = List.of(TreeFeatures.OAK, TreeFeatures.FANCY_OAK, TreeFeatures.BIRCH, TreeFeatures.OAK, TreeFeatures.DARK_OAK);
        final Registry<ConfiguredFeature<?, ?>> trees = ground.level().registryAccess().registryOrThrow(Registries.CONFIGURED_FEATURE);
        for (int x = -20; x <= 20; x += 4)
        {
            for (int z = -8; z <= 8; z += 4)
            {
                final ResourceKey<ConfiguredFeature<?, ?>> kind = Math.abs(z) == 8 ? TreeFeatures.BIRCH : kinds.get(random.nextInt(kinds.size()));
                final BlockPos foot = ground.at(x + random.nextInt(2), z + (Math.abs(z) == 8 ? 0 : random.nextInt(3) - 1)).above();
                trees.getOrThrow(kind).place(ground.level(), ground.level().getChunkSource().getGenerator(), random, foot);
            }
        }
    }

    /**
     * Right as the laying ends, not a leaf hangs from nothing, and nothing else is gone: every leaf that the trees left
     * standing still hold is there. The felled trees share their crowns, and several fall in the same tick.
     */
    @GameTest(template = "empty", batch = "chemin_foret", timeoutTicks = 1200)
    public static void aPathThroughAWoodLeavesNoHangingLeaves(final GameTestHelper helper)
    {
        final ServerLevel level = helper.getLevel();
        final BlockPos o = helper.absolutePos(new BlockPos(1, LOW, 1));
        final Town ground = new Town(level, o, o, null, null);
        final int woods = 4;
        final int each = 80;
        final Set<BlockPos> logs = new HashSet<>();
        final Set<BlockPos> leaves = new HashSet<>();
        final int[] doneAt = {-1};
        final String[] fault = {null};
        for (int wood = 0; wood < woods; wood++)
        {
            final int seed = wood + 1;
            helper.runAfterDelay(wood * each + 1, () -> {
                fill(level, o, RX + 8, WOOD_RZ + 8, true);
                fill(level, o, RX, WOOD_RZ, false);
                plant(ground, seed);
            });
            // The game has settled the leaves' own distances by then
            helper.runAfterDelay(wood * each + 40, () -> {
                logs.clear();
                leaves.clear();
                standingWood(ground, logs, leaves);
                doneAt[0] = -1;
                final HandPath.Ground reader = (x, z) -> Terrain.probe(level, x, z);
                final HandPath.Plan plan = HandPath.analyse(List.of(new int[] {o.getX() - 20, o.getZ()}, new int[] {o.getX() + 20, o.getZ()}), reader, (x, z) -> true);
                check(plan.valid(), "set-up: " + HandPath.refusal(plan));
                final long start = helper.getTick();
                RouteSite.poser(level, new PathWork(level, plan.cells(), (x, z) -> true, reader), () -> {
                    doneAt[0] = (int) (helper.getTick() - start);
                    fault[0] = woodAfter(ground, seed, logs, leaves);
                });
            });
            helper.runAfterDelay(wood * each + 70, () -> {
                check(doneAt[0] >= 0 && doneAt[0] < 20, "wood " + seed + ": laid in " + doneAt[0] + " ticks");
                if (fault[0] != null)
                {
                    fill(level, o, RX + 8, WOOD_RZ + 8, true);
                    helper.fail(fault[0]);
                }
            });
        }
        helper.runAfterDelay(woods * each, () -> {
            fill(level, o, RX + 8, WOOD_RZ + 8, true);
            helper.succeed();
        });
    }

    /**
     * A path through a trunk of the tallest kinds, a giant mushroom or a tree that carries a bee nest leaves nothing up there:
     * logs, stems and caps never fall by themselves.
     */
    @GameTest(template = "empty", batch = "chemin_geants", timeoutTicks = 1200)
    public static void aPathThroughAGiantLeavesNothingInTheAir(final GameTestHelper helper)
    {
        final ServerLevel level = helper.getLevel();
        final BlockPos o = helper.absolutePos(new BlockPos(1, LOW, 1));
        final Town ground = new Town(level, o, o, null, null);
        final List<ResourceKey<ConfiguredFeature<?, ?>>> kinds =
          List.of(TreeFeatures.MEGA_SPRUCE, TreeFeatures.MEGA_JUNGLE_TREE, TreeFeatures.HUGE_RED_MUSHROOM, TreeFeatures.HUGE_BROWN_MUSHROOM);
        final Registry<ConfiguredFeature<?, ?>> features = level.registryAccess().registryOrThrow(Registries.CONFIGURED_FEATURE);
        final int each = 60;
        for (int k = 0; k < kinds.size(); k++)
        {
            final ResourceKey<ConfiguredFeature<?, ?>> kind = kinds.get(k);
            final boolean tree = k < 2;
            final BlockPos nest = ground.at(-1, 0).above(9);
            final int[] before = {0};
            helper.runAfterDelay(k * each + 1, () -> {
                emptyAbove(ground);
                fill(level, o, RX, WOOD_RZ, false);
                // The tallest of a few draws: a short one would prove nothing
                for (int seed = 1; seed < 60 && before[0] < (tree ? 80 : 1); seed++)
                {
                    emptyAbove(ground);
                    features.getOrThrow(kind).place(level, level.getChunkSource().getGenerator(), RandomSource.create(seed), ground.at(0, 0).above());
                    before[0] = aloft(ground).size();
                }
                if (tree)
                {
                    level.setBlock(nest, Blocks.BEE_NEST.defaultBlockState(), FLAGS);
                }
            });
            helper.runAfterDelay(k * each + 10, () -> {
                check(before[0] >= (tree ? 80 : 10), "set-up: " + kind.location() + " of " + before[0] + " blocks");
                final HandPath.Ground reader = (x, z) -> Terrain.probe(level, x, z);
                final HandPath.Plan plan = HandPath.analyse(List.of(new int[] {o.getX() - 20, o.getZ()}, new int[] {o.getX() + 20, o.getZ()}), reader, (x, z) -> true);
                check(plan.valid(), "set-up: " + HandPath.refusal(plan));
                RouteSite.poser(level, new PathWork(level, plan.cells(), (x, z) -> true, reader), () -> { });
            });
            helper.runAfterDelay(k * each + 40, () -> {
                final List<BlockPos> left = aloft(ground);
                InterregneMod.LOGGER.info("[chemin] {}: {} blocks, {} left", kind.location(), before[0], left.size());
                emptyAbove(ground);
                check(left.isEmpty(), kind.location() + ": " + left.size() + " blocks of " + before[0] + " left in the air, from " + (left.isEmpty() ? "" : left.getFirst().subtract(o)));
            });
        }
        helper.runAfterDelay(kinds.size() * each, () -> {
            emptyAbove(ground);
            fill(level, o, RX, WOOD_RZ, true);
            helper.succeed();
        });
    }

    private static Iterable<BlockPos> above(final Town ground)
    {
        return BlockPos.betweenClosed(ground.at(-12, -12).above(), ground.at(12, 12).above(45));
    }

    private static void emptyAbove(final Town ground)
    {
        for (final BlockPos pos : above(ground))
        {
            if (!ground.level().getBlockState(pos).isAir())
            {
                ground.level().removeBlockEntity(pos);
                ground.level().setBlock(pos, Blocks.AIR.defaultBlockState(), FLAGS);
            }
        }
    }

    /** What never falls by itself. */
    private static List<BlockPos> aloft(final Town ground)
    {
        final List<BlockPos> out = new java.util.ArrayList<>();
        for (final BlockPos pos : above(ground))
        {
            final BlockState state = ground.level().getBlockState(pos);
            if (state.is(BlockTags.LOGS) || state.is(Blocks.MUSHROOM_STEM) || state.is(Blocks.RED_MUSHROOM_BLOCK) || state.is(Blocks.BROWN_MUSHROOM_BLOCK) || state.is(Blocks.BEE_NEST))
            {
                out.add(pos.immutable());
            }
        }
        return out;
    }

    /** What is wrong with the wood once the path is laid, null for nothing. */
    @Nullable
    private static String woodAfter(final Town ground, final int seed, final Set<BlockPos> logsBefore, final Set<BlockPos> leavesBefore)
    {
        final Set<BlockPos> logs = new HashSet<>();
        final Set<BlockPos> leaves = new HashSet<>();
        standingWood(ground, logs, leaves);
        final Set<BlockPos> kept = new HashSet<>(leavesBefore);
        kept.removeIf(pos -> Math.abs(pos.getZ() - ground.o().getZ()) <= 1 && Math.abs(pos.getX() - ground.o().getX()) <= 21
                               && pos.getY() > ground.ground() && pos.getY() <= ground.ground() + HEADROOM);
        final Set<BlockPos> expected = held(logs, kept);
        final Set<BlockPos> hanging = new HashSet<>(leaves);
        hanging.removeAll(held(logs, leaves));
        final Set<BlockPos> stripped = new HashSet<>(expected);
        stripped.removeAll(leaves);
        final long birches = logsBefore.stream().filter(pos -> Math.abs(pos.getZ() - ground.o().getZ()) == 8 && !logs.contains(pos)).count();
        InterregneMod.LOGGER.info("[chemin] wood {}: {} logs of {} and {} leaves of {} left, {} hanging, {} stripped", seed, logs.size(), logsBefore.size(), leaves.size(), leavesBefore.size(), hanging.size(), stripped.size());
        if (logs.size() == logsBefore.size())
        {
            return "set-up: wood " + seed + " had no tree on the path";
        }
        return hanging.isEmpty() && stripped.isEmpty() && birches == 0 ? null
                 : "wood " + seed + ": " + hanging.size() + " leaves hang from nothing, " + stripped.size() + " taken from standing trees, " + birches + " logs of the far rows felled";
    }

    // --- The pace of the site ---

    /** Cobblestone in a row; the cells of {@code failing} throw when their turn comes. */
    private static RouteWork row(final GameTestHelper helper, final int cells, final IntPredicate failing)
    {
        final BlockPos from = helper.absolutePos(new BlockPos(0, 1, 0));
        return new RouteWork()
        {
            @Override
            public int cells()
            {
                return cells;
            }

            @Override
            public BlockPos cell(final int i)
            {
                return from.offset(i % 5, i / 25, i / 5 % 5);
            }

            @Override
            public List<RouteStep> slice(final int i)
            {
                if (failing.test(i))
                {
                    throw new IllegalStateException("cell " + i + " fails on purpose");
                }
                return List.of(new RouteStep(cell(i), Blocks.COBBLESTONE.defaultBlockState()));
            }
        };
    }

    private static int standing(final GameTestHelper helper, final RouteWork work)
    {
        int n = 0;
        for (int i = 0; i < work.cells(); i++)
        {
            n += helper.getLevel().getBlockState(work.cell(i)).is(Blocks.COBBLESTONE) ? 1 : 0;
        }
        return n;
    }

    @GameTest(template = "empty", batch = "chemin_rythme", timeoutTicks = 100)
    public static void layingEndsOnce(final GameTestHelper helper)
    {
        final RouteWork work = row(helper, 50, i -> false);
        final int[] done = {0};
        RouteSite.poser(helper.getLevel(), work, () -> done[0]++);
        helper.runAfterDelay(3, () -> check(done[0] == 0 && standing(helper, work) < 50, "everything was laid at once: the server would freeze on a long path"));
        helper.runAfterDelay(19, () -> check(done[0] == 1 && standing(helper, work) == 50, "after 19 ticks: " + standing(helper, work) + " blocks of 50, ended " + done[0] + " times"));
        helper.runAfterDelay(60, () -> {
            check(done[0] == 1, "ended " + done[0] + " times");
            helper.succeed();
        });
    }

    /** What the server does with every site when it stops, here on this one only. */
    @GameTest(template = "empty", batch = "chemin_finir", timeoutTicks = 100)
    public static void finishingHalfWayLaysTheRestAndEndsOnce(final GameTestHelper helper)
    {
        final RouteWork work = row(helper, 50, i -> false);
        final int[] done = {0};
        RouteSite.poser(helper.getLevel(), work, () -> done[0]++);
        helper.runAfterDelay(4, () -> {
            final int before = standing(helper, work);
            check(before > 0 && before < 50, "set-up: half laid, got " + before);
            final RouteSite site = lastSite();
            site.finishNow();
            check(standing(helper, work) == 50 && done[0] == 1, "finished: " + standing(helper, work) + " blocks of 50, ended " + done[0] + " times");
            site.finishNow();
        });
        helper.runAfterDelay(40, () -> {
            check(done[0] == 1, "ended " + done[0] + " times");
            helper.succeed();
        });
    }

    private static RouteSite lastSite()
    {
        try
        {
            final Field field = ConstructionManager.class.getDeclaredField("SITES");
            field.setAccessible(true);
            return (RouteSite) ((List<?>) field.get(null)).getLast();
        }
        catch (final ReflectiveOperationException e)
        {
            throw new GameTestAssertException("sites unreadable: " + e);
        }
    }

    /** One bad cell: the rest is laid. Every cell bad from the middle on: given up. Both end once, so the town is freed. */
    @GameTest(template = "empty", batch = "chemin_echec", timeoutTicks = 100)
    public static void aFailedLayingStillEndsOnce(final GameTestHelper helper)
    {
        final RouteWork one = row(helper, 50, i -> i == 10);
        final int[] done = {0, 0};
        RouteSite.poser(helper.getLevel(), one, () -> done[0]++);
        RouteSite.poser(helper.getLevel(), row(helper, 50, i -> i >= 10), () -> done[1]++);
        helper.runAfterDelay(30, () -> {
            check(done[0] == 1 && standing(helper, one) == 49, "one bad cell: " + standing(helper, one) + " blocks of 49, ended " + done[0] + " times");
            check(done[1] == 1, "a laying that fails for good ended " + done[1] + " times");
            helper.succeed();
        });
    }

    /** The other roads keep their works: two seconds asked are two seconds, and never less than one. */
    @GameTest(template = "empty", batch = "chemin_route", timeoutTicks = 200)
    public static void aTradeRoadKeepsItsPace(final GameTestHelper helper)
    {
        final RouteWork work = row(helper, 50, i -> false);
        final long start = helper.getTick();
        final long[] done = {-1};
        RouteSite.launch(helper.getLevel(), work, 2, Component.literal("Route d'essai"), () -> done[0] = helper.getTick() - start);
        helper.runAfterDelay(20, () -> {
            final int half = standing(helper, work);
            check(half >= 22 && half <= 28, "half way, " + half + " blocks of 50");
        });
        helper.runAfterDelay(80, () -> {
            check(done[0] >= 38 && done[0] <= 60, "two seconds of works ended after " + done[0] + " ticks");
            final long again = helper.getTick();
            RouteSite.launch(helper.getLevel(), row(helper, 5, i -> false), 0, Component.literal("Route d'essai"), () -> done[0] = helper.getTick() - again);
            done[0] = -1;
        });
        helper.runAfterDelay(130, () -> {
            check(done[0] >= 18 && done[0] <= 40, "the shortest works ended after " + done[0] + " ticks");
            helper.succeed();
        });
    }
}
