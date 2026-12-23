package fr.kodistan.interregne.dev.gametest;

import com.minecolonies.api.colony.IColony;
import com.minecolonies.api.colony.IColonyManager;
import com.mojang.authlib.GameProfile;
import fr.kodistan.interregne.InterregneMod;
import fr.kodistan.interregne.colony.ConstructionManager;
import fr.kodistan.interregne.network.WallBuildPayload;
import fr.kodistan.interregne.politics.Wars;
import fr.kodistan.interregne.walls.Terrain;
import fr.kodistan.interregne.walls.WallBlocks;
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

import java.util.HashMap;
import java.util.List;
import java.util.UUID;
import java.util.concurrent.atomic.AtomicInteger;

/**
 * A wall once placed is improvable whatever happens (Duncan, 2026-12-22, screen05): a real colony builds a level-1
 * wall half in a lake, a player then clutters it (a breach filled with planks and a chest, a crafting table against
 * it), and its upgrade to level 2 must go through with no refusal, no red cell and no breach, the lake included.
 */
@GameTestHolder(InterregneMod.MODID)
@PrefixGameTestTemplate(false)
public final class WallUpgradeTests
{
    private static final AtomicInteger NEXT = new AtomicInteger();

    /** The trace, relative to the test: west on the meadow, east in the lake. */
    private static final int WEST = -14;
    private static final int EAST = 26;
    /** The lake: x from LAKE to EAST + 6, the whole width of the area, 6 deep under the meadow's level (y = 0). */
    private static final int LAKE = 8;
    private static final int DEPTH = 6;

    private static final BlockPos HALL = new BlockPos(4, 1, -48);

    private WallUpgradeTests()
    {
    }

    @GameTest(template = "empty", batch = "murailleAmelioration", timeoutTicks = 400)
    public static void anUpgradeGoesThroughClutterAndWater(final GameTestHelper helper)
    {
        final ServerLevel level = helper.getLevel();
        terrain(helper);
        final ServerPlayer owner = ArenaSessionTests.join(helper, new GameProfile(UUID.randomUUID(), "muraille_" + NEXT.incrementAndGet()));
        owner.setGameMode(GameType.CREATIVE);
        // Away from the trace: a new wall is refused inside the town hall's footprint, taken at its highest level
        final BlockPos at = helper.absolutePos(HALL);
        owner.teleportTo(level, at.getX() + 0.5, at.getY() + 2, at.getZ() + 0.5, 0, 0);
        IColony town = null;
        try
        {
            town = AdminTests.town(helper, owner, "Muraille " + NEXT.get(), HALL);
            town.getBuildingManager().getTownHall().setBuildingLevel(3);

            final List<WallTrace.Point> points = List.of(point(helper, WEST, 0), point(helper, EAST, 0));
            final List<WallTrace.Point> gates = List.of(point(helper, -2, 0));

            // Level 1, on the meadow and into the lake
            Walls.build(owner, new WallBuildPayload(town.getID(), WallTrace.flat(points), WallTrace.flat(gates), false, 1));
            finish(helper, town);
            final WallRegistry registry = WallRegistry.get(level.getServer());
            final WallRegistry.Wall first = registry.of(town);
            helper.assertTrue(first != null && first.level() == 1, "la muraille de niveau 1 n'a pas été bâtie : " + first);
            noBreach(helper, town, first, "niveau 1");
            nothingDropped(helper, "niveau 1");

            // The player's clutter: a breach filled with planks and a chest, a crafting table right against the wall
            final BlockPos breach = helper.absolutePos(new BlockPos(-8, 1, 0));
            for (int dx = 0; dx <= 1; dx++)
            {
                for (int dz = -1; dz <= 1; dz++)
                {
                    for (int y = 0; y < 14; y++)
                    {
                        level.setBlock(breach.offset(dx, y, dz), Blocks.AIR.defaultBlockState(), Block.UPDATE_CLIENTS);
                    }
                }
            }
            level.setBlock(breach, Blocks.OAK_PLANKS.defaultBlockState(), Block.UPDATE_ALL);
            level.setBlock(breach.above(), Blocks.OAK_PLANKS.defaultBlockState(), Block.UPDATE_ALL);
            level.setBlock(breach.offset(1, 0, 1), Blocks.CHEST.defaultBlockState(), Block.UPDATE_ALL);
            level.setBlock(helper.absolutePos(new BlockPos(4, 1, 4)), Blocks.CRAFTING_TABLE.defaultBlockState(), Block.UPDATE_ALL);

            nothingDropped(helper, "encombrement");
            // What a new wall would see there (the planner before the fix): obstacles
            final java.util.Set<Long> own = WallLayout.ownCells(first.points(), first.closed());
            final WallLayout strict = WallLayout.of(first.points(), false, first.gates(), WallLevels.of(2),
              (x, z) -> Terrain.probe(level, x, z, own.contains(WallRegistry.cell(x, z)) ? WallBlocks::isWallBlock : null),
              (x, z) -> true);
            helper.assertTrue(strict.blocked() > 0, "la scène doit contenir des obstacles pour une muraille neuve");

            // The upgrade: no refusal, level 2 everywhere, no breach left, the lake included
            // The planner sends the player's drawing again, never the wall as it stands
            Walls.build(owner, new WallBuildPayload(town.getID(), WallTrace.flat(first.trace()), WallTrace.flat(first.userGates()), false, 2));
            finish(helper, town);
            final WallRegistry.Wall second = registry.of(town);
            helper.assertTrue(second != null && second.level() == 2, "l'amélioration a été refusée : " + second);
            noBreach(helper, town, second, "niveau 2");
            final BlockState plank = level.getBlockState(breach);
            helper.assertTrue(plank.is(Blocks.COBBLESTONE) || plank.is(Blocks.MOSSY_COBBLESTONE),
              "la brèche bouchée de planches doit être remaçonnée en pierre : " + plank);
            final BlockState pile = level.getBlockState(helper.absolutePos(new BlockPos(LAKE + 8, -2, 0)));
            helper.assertTrue(pile.getFluidState().isEmpty(), "la muraille dans le lac doit reposer sur des pilotis : " + pile);
            nothingDropped(helper, "amélioration");
            helper.succeed();
        }
        finally
        {
            // Nothing of this wall may be left for the tests run after it in the same place
            for (int x = WEST - 8; x <= EAST + 6; x++)
            {
                for (int z = -16; z <= 10; z++)
                {
                    for (int y = -DEPTH - 2; y <= 30; y++)
                    {
                        level.setBlock(helper.absolutePos(new BlockPos(x, y, z)), Blocks.AIR.defaultBlockState(), Block.UPDATE_CLIENTS);
                    }
                }
            }
            level.setBlock(helper.absolutePos(HALL), Blocks.AIR.defaultBlockState(), Block.UPDATE_CLIENTS);
            level.setBlock(helper.absolutePos(HALL).below(), Blocks.AIR.defaultBlockState(), Block.UPDATE_CLIENTS);
            level.getEntitiesOfClass(net.minecraft.world.entity.item.ItemEntity.class, new net.minecraft.world.phys.AABB(
              helper.absolutePos(new BlockPos(WEST - 10, -DEPTH - 4, -18)).getCenter(), helper.absolutePos(new BlockPos(EAST + 8, 32, 12)).getCenter()))
              .forEach(net.minecraft.world.entity.Entity::discard);
            if (town != null)
            {
                WallRegistry.get(level.getServer()).remove(town);
                Wars.get(level.getServer()).removeColony(town.getID());
                IColonyManager.getInstance().deleteColonyByWorld(town.getID(), false, level);
            }
            ArenaSessionTests.leave(owner);
        }
    }

    private static void nothingDropped(final GameTestHelper helper, final String when)
    {
        final net.minecraft.world.phys.AABB area = new net.minecraft.world.phys.AABB(helper.absolutePos(new BlockPos(WEST - 8, -DEPTH - 2, -16)).getCenter(),
          helper.absolutePos(new BlockPos(EAST + 6, 30, 10)).getCenter()).inflate(2);
        final StringBuilder found = new StringBuilder();
        for (final net.minecraft.world.entity.item.ItemEntity item : helper.getLevel().getEntitiesOfClass(net.minecraft.world.entity.item.ItemEntity.class, area))
        {
            final BlockPos rel = helper.relativePos(item.blockPosition());
            found.append(' ').append(item.getItem().getItem()).append('@').append(rel.getX()).append(',').append(rel.getY()).append(',').append(rel.getZ());
        }
        helper.assertTrue(found.isEmpty(), when + " : objets tombés au sol" + found);
    }

    private static WallTrace.Point point(final GameTestHelper helper, final int x, final int z)
    {
        final BlockPos pos = helper.absolutePos(new BlockPos(x, 0, z));
        return new WallTrace.Point(pos.getX(), pos.getZ());
    }

    /**
     * A meadow from x = WEST - 8 to EAST + 6, z = -16 to 10, grass at y = 0 on dirt; a lake from x = LAKE east.
     */
    private static void terrain(final GameTestHelper helper)
    {
        final ServerLevel level = helper.getLevel();
        for (int x = WEST - 8; x <= EAST + 6; x++)
        {
            for (int z = -16; z <= 10; z++)
            {
                for (int y = -DEPTH - 2; y <= 24; y++)
                {
                    final BlockPos pos = helper.absolutePos(new BlockPos(x, y, z));
                    final BlockState state = y > 0 ? Blocks.AIR.defaultBlockState()
                                               : x >= LAKE && y > -DEPTH ? Blocks.WATER.defaultBlockState()
                                                   : y == 0 ? Blocks.GRASS_BLOCK.defaultBlockState() : Blocks.DIRT.defaultBlockState();
                    level.setBlock(pos, state, Block.UPDATE_CLIENTS);
                }
            }
        }
    }

    /**
     * Finishes the colony's wall site at once, as /admin does.
     */
    private static void finish(final GameTestHelper helper, final IColony town)
    {
        final ConstructionManager.SiteView site = ConstructionManager.sitesOf(town).stream().filter(ConstructionManager.SiteView::wall).findFirst().orElse(null);
        helper.assertTrue(site != null, "aucun chantier de muraille lancé : " + Walls.dernierRefus());
        helper.assertTrue(ConstructionManager.finishNow(town, site.anchor()), "le chantier de muraille n'a pas fini");
    }

    /**
     * Every column of the standing wall is masonry from its foot to its crest: no gap, no water.
     */
    private static void noBreach(final GameTestHelper helper, final IColony town, final WallRegistry.Wall wall, final String what)
    {
        final ServerLevel level = helper.getLevel();
        final WallLayout layout = WallLayout.of(wall.points(), wall.closed(), wall.gates(), WallLevels.of(wall.level()),
          Walls.forgivingReader(level, new HashMap<>(wall.ground())), (x, z) -> true, Walls.huts(town));
        helper.assertTrue(layout.blocked() == 0, what + " : " + layout.blocked() + " cellules en obstacle");
        int lake = 0;
        for (final WallLayout.Column column : layout.columns())
        {
            if (column.x() >= helper.absolutePos(new BlockPos(LAKE, 0, 0)).getX())
            {
                lake++;
            }
            // The ways up beside a gate are carved into the wall (ladders, stairs, their headroom): not a breach
            if (layout.gates().stream().anyMatch(gate -> Math.abs(gate.index() - column.index()) <= 10))
            {
                continue;
            }
            for (int y = column.bottom(); y <= column.top(); y++)
            {
                final BlockState state = level.getBlockState(new BlockPos(column.x(), y, column.z()));
                if (state.isAir() || !state.getFluidState().isEmpty() && !state.hasProperty(net.minecraft.world.level.block.state.properties.BlockStateProperties.WATERLOGGED))
                {
                    helper.fail(what + " : brèche en " + column.x() + " " + y + " " + column.z() + " (" + state + ")");
                }
            }
        }
        helper.assertTrue(lake > 0, what + " : aucune colonne dans le lac");
    }
}
