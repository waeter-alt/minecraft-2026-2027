package fr.kodistan.interregne.walls;

import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import org.junit.jupiter.api.Test;

import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.function.Predicate;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * A wall once placed is improvable whatever happens (Duncan, 2026-12-22): the forgiving layout of an upgrade or a
 * repair never shows an obstacle, and a wall standing in water still reads the water's surface under its own piles.
 */
class WallUpgradeTest
{
    private static final int GRASS = 63;
    private static final List<WallTrace.Point> TRACE = List.of(new WallTrace.Point(-14, 0), new WallTrace.Point(14, 0));

    private static final BlockState DIRT = Blocks.DIRT.defaultBlockState();
    private static final BlockState GRASS_BLOCK = Blocks.GRASS_BLOCK.defaultBlockState();
    private static final BlockState WATER = Blocks.WATER.defaultBlockState();
    private static final BlockState COBBLE = Blocks.COBBLESTONE.defaultBlockState();

    private static FakeLevel meadow()
    {
        final FakeLevel level = FakeLevel.flat(DIRT, GRASS - 1, 20);
        for (int x = -20; x <= 20; x++)
        {
            for (int z = -20; z <= 20; z++)
            {
                level.set(x, GRASS, z, GRASS_BLOCK);
            }
        }
        return level;
    }

    private static WallLayout layout(final FakeLevel level, final int wallLevel, final Predicate<BlockState> through, final WallLayout.Keep forgiving)
    {
        final Map<Long, Terrain.Probe> memo = new HashMap<>();
        final var reader = level.reader();
        final WallLayout.Ground ground = (x, z) -> memo.computeIfAbsent(((long) x << 32) | (z & 0xFFFFFFFFL), k -> Terrain.probe(reader, x, z, through));
        return WallLayout.of(TRACE, false, List.of(), WallLevels.of(wallLevel), ground, (x, z) -> true, forgiving);
    }

    private static Predicate<BlockState> forgivable()
    {
        return state -> WallBlocks.isWallBlock(state) || !Terrain.natural(state);
    }

    /**
     * A lake 8 deep under the whole east half, whose wall cells were filled with the level-2 piles (cobblestone, the
     * same block as the body) up to the surface, then the body on top: what a built wall in water leaves.
     */
    private static FakeLevel lakeWithBuiltWall()
    {
        final FakeLevel level = meadow();
        for (int x = 0; x <= 20; x++)
        {
            for (int z = -20; z <= 20; z++)
            {
                for (int y = GRASS - 7; y <= GRASS; y++)
                {
                    level.set(x, y, z, WATER);
                }
            }
        }
        for (int x = 0; x <= 14; x++)
        {
            for (int z = -3; z <= 3; z++)
            {
                for (int y = GRASS - 7; y <= GRASS + 5; y++)
                {
                    level.set(x, y, z, COBBLE);
                }
            }
        }
        return level;
    }

    @Test
    void theWaterUnderAWallsPilesIsStillWater()
    {
        final FakeLevel level = lakeWithBuiltWall();
        final Terrain.Probe probe = Terrain.probe(level.reader(), 6, 0, WallBlocks::isWallBlock);
        assertTrue(probe.water(), "read through its piles, a wall cell in a lake is water, not the lake's bed: " + probe);
        assertEquals(GRASS, probe.ground(), "the ground under a wall in water is the water's surface");
    }

    /**
     * Screen05: the wall in water was red on its upgrade. Read through its own piles, the cells there sank to the lake
     * bed, so the crest above them stood too far over the ground ("trop profond") and blocked.
     */
    @Test
    void aWallInWaterUpgradesWithNoRedCell()
    {
        final WallLayout strict = layout(lakeWithBuiltWall(), 3, WallBlocks::isWallBlock, null);
        assertEquals(0, strict.blocked(), "a wall standing in water must never read as an obstacle to itself");
        final WallLayout forgiving = layout(lakeWithBuiltWall(), 3, forgivable(), WallLayout.Keep.NOTHING);
        assertEquals(0, forgiving.blocked());
        final int top = forgiving.columns().getFirst().top();
        assertTrue(forgiving.columns().stream().allMatch(c -> c.top() == top), "a flat crest from the meadow into the lake");
    }

    /**
     * A player's crate on the trace, a fence beside it, a ravine 20 deep: every one of them stops a new wall, none of
     * them may stop the upgrade of a standing one.
     */
    @Test
    void anUpgradeBuildsThroughEveryObstacle()
    {
        final FakeLevel level = meadow();
        level.set(-4, GRASS + 1, 0, Blocks.OAK_PLANKS.defaultBlockState());
        level.set(-4, GRASS + 2, 0, Blocks.OAK_PLANKS.defaultBlockState());
        level.set(2, GRASS + 1, 5, Blocks.OAK_FENCE.defaultBlockState());
        for (int x = 7; x <= 9; x++)
        {
            for (int z = -20; z <= 20; z++)
            {
                for (int y = GRASS - 20; y <= GRASS; y++)
                {
                    level.set(x, y, z, Blocks.AIR.defaultBlockState());
                }
            }
        }
        final WallLayout strict = layout(level, 2, WallBlocks::isWallBlock, null);
        assertTrue(strict.blocked() > 0, "the scene must hold obstacles for a new wall");
        final WallLayout forgiving = layout(level, 2, forgivable(), WallLayout.Keep.NOTHING);
        assertEquals(0, forgiving.blocked(), "an upgrade has no obstacle");
        assertEquals(strict.columns().size(), forgiving.columns().size(), "every cell of the wall is built");
        final WallLayout.Column crate = forgiving.columns().stream().filter(c -> c.x() == -4 && c.z() == 0).findFirst().orElseThrow();
        assertEquals(GRASS + 1, crate.bottom(), "the wall goes down to the real ground through the crate and replaces it");
    }

    /**
     * A hut's own cells are never built over: the wall leaves them open without a word, and stays whole elsewhere.
     */
    @Test
    void anUpgradeLeavesAHutOpenSilently()
    {
        final FakeLevel level = meadow();
        for (int z = -1; z <= 1; z++)
        {
            level.set(0, GRASS + 1, z, Blocks.OAK_PLANKS.defaultBlockState());
        }
        final WallLayout.Keep hut = (x, z) -> x == 0 && z >= -1 && z <= 1;
        final WallLayout forgiving = layout(level, 2, forgivable(), hut);
        assertEquals(0, forgiving.blocked());
        assertTrue(forgiving.columns().stream().noneMatch(c -> hut.keep(c.x(), c.z())), "no masonry on the hut");
        assertTrue(forgiving.columns().stream().anyMatch(c -> c.x() == 0 && c.z() == 2), "the wall runs on beside it");
    }
}
