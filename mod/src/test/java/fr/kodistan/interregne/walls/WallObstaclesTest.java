package fr.kodistan.interregne.walls;

import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import org.junit.jupiter.api.Test;

import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

import static org.junit.jupiter.api.Assertions.assertEquals;

/**
 * The wall laid out over terrain read by the real {@link Terrain#probe} (vanilla block states, a fake level): what
 * playtesters saw refused as "obstacles" (pumpkins, kelp, a puddle, a small step) must not make a single cell red,
 * and neither does what a player put there outside any building (the wall replaces it; see {@link WallReglesTest}).
 */
class WallObstaclesTest
{
    private static final int GRASS = 63;
    private static final WallLevels.Level LEVEL = WallLevels.of(1);
    private static final List<WallTrace.Point> TRACE = List.of(new WallTrace.Point(-14, 0), new WallTrace.Point(14, 0));

    private static final BlockState DIRT = Blocks.DIRT.defaultBlockState();
    private static final BlockState GRASS_BLOCK = Blocks.GRASS_BLOCK.defaultBlockState();
    private static final BlockState WATER = Blocks.WATER.defaultBlockState();
    private static final BlockState SAND = Blocks.SAND.defaultBlockState();

    /**
     * Flat grass, y = 63 at the top, over x and z in [-20, 20].
     */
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

    private static WallLayout layout(final FakeLevel level)
    {
        final Map<Long, Terrain.Probe> memo = new HashMap<>();
        final var reader = level.reader();
        final var emprises = WallGround.emprises(List.of());
        final WallLayout.Ground ground = (x, z) -> memo.computeIfAbsent(((long) x << 32) | (z & 0xFFFFFFFFL),
          k -> WallGround.probe(reader, x, z, emprises, false, cell -> false));
        return WallLayout.of(TRACE, false, List.of(), LEVEL, ground, (x, z) -> true);
    }

    private static long red(final WallLayout layout)
    {
        return layout.columns().stream().filter(c -> c.status() != WallLayout.Status.OK).count();
    }

    private static Set<Integer> tops(final WallLayout layout)
    {
        final Set<Integer> tops = new HashSet<>();
        layout.columns().forEach(c -> tops.add(c.top()));
        return tops;
    }

    @Test
    void anEmptyMeadowHasNoObstacle()
    {
        final WallLayout layout = layout(meadow());
        assertEquals(0, layout.blocked());
        assertEquals(1, tops(layout).size(), "flat ground, flat crest");
    }

    /**
     * The citrouille of the playtest: one block on the trace used to turn a 5x5 square red (the wall's margin).
     */
    @Test
    void aLonePumpkinIsClearedNotAnObstacle()
    {
        for (final Block crop : new Block[] {Blocks.PUMPKIN, Blocks.MELON, Blocks.HAY_BLOCK})
        {
            final FakeLevel level = meadow().set(0, GRASS + 1, 0, crop.defaultBlockState());
            assertEquals(0, red(layout(level)), crop + " on the trace must not turn the wall red");
        }
    }

    @Test
    void aPumpkinPatchIsClearedNotAnObstacle()
    {
        final FakeLevel level = meadow();
        for (int x = -6; x <= 6; x += 3)
        {
            for (int z = -2; z <= 2; z += 2)
            {
                level.set(x, GRASS + 1, z, Blocks.PUMPKIN.defaultBlockState());
            }
        }
        assertEquals(0, red(layout(level)));
    }

    /**
     * The algues of the playtest: kelp reaching the surface is one block, not a liquid.
     */
    @Test
    void kelpInALakeIsWaterNotAnObstacle()
    {
        final FakeLevel level = lake(5, 4);
        for (int x = -3; x <= 3; x += 2)
        {
            for (int y = GRASS - 3; y < GRASS; y++)
            {
                level.set(x, y, 0, Blocks.KELP_PLANT.defaultBlockState());
            }
            level.set(x, GRASS, 0, Blocks.KELP.defaultBlockState());
        }
        final WallLayout layout = layout(level);
        assertEquals(0, red(layout));
        assertEquals(1, tops(layout).size(), "kelp does not make a step in the crest: the lake is flat water");
    }

    /**
     * Seagrass is the top of a one-deep water: reading through it dropped the cell onto the seabed, one block under
     * the water around it.
     */
    @Test
    void seagrassInShallowWaterDoesNotDipTheCrest()
    {
        for (final boolean everywhere : new boolean[] {false, true})
        {
            final FakeLevel level = meadow();
            for (int x = -5; x <= 5; x++)
            {
                for (int z = -5; z <= 5; z++)
                {
                    level.set(x, GRASS - 1, z, SAND);
                    level.set(x, GRASS, z, everywhere || (x + z) % 2 == 0 ? Blocks.SEAGRASS.defaultBlockState() : WATER);
                }
            }
            final WallLayout layout = layout(level);
            assertEquals(0, red(layout));
            assertEquals(1, tops(layout).size(), "shallow water with seagrass (everywhere: " + everywhere + "): the crest stays flat");
        }
    }

    /**
     * The flaque d'eau: water flush with the ground, laid over a few cells of the wall's width.
     */
    @Test
    void aFlushPuddleIsNotAnObstacle()
    {
        for (int half = 0; half <= 4; half++)
        {
            final FakeLevel level = meadow();
            for (int x = -half; x <= half; x++)
            {
                for (int z = -half; z <= half; z++)
                {
                    level.set(x, GRASS, z, WATER);
                }
            }
            final WallLayout layout = layout(level);
            assertEquals(0, red(layout), "puddle of " + (2 * half + 1));
            assertEquals(1, tops(layout).size(), "a puddle flush with the ground is flat, not a step");
        }
    }

    /**
     * A puddle in a hollow: the water sits a block under the banks; the wall steps down to it by a ramp.
     */
    @Test
    void aSunkenPuddleIsARampNotAnObstacle()
    {
        final FakeLevel level = meadow();
        for (int x = -3; x <= 3; x++)
        {
            for (int z = -3; z <= 3; z++)
            {
                level.set(x, GRASS, z, Blocks.AIR.defaultBlockState());
                level.set(x, GRASS - 1, z, WATER);
            }
        }
        final WallLayout layout = layout(level);
        assertEquals(0, red(layout));
    }

    /**
     * The petite butée: a natural step in the ground, one block, two blocks, a lone bump, a ledge across the trace.
     */
    @Test
    void naturalStepsAndBumpsAreNotObstacles()
    {
        final FakeLevel lone = meadow().set(0, GRASS + 1, 0, DIRT);
        assertEquals(0, red(layout(lone)), "a lone bump");

        final FakeLevel ledge = meadow();
        for (int x = 0; x <= 20; x++)
        {
            for (int z = -20; z <= 20; z++)
            {
                ledge.set(x, GRASS + 1, z, GRASS_BLOCK);
            }
        }
        assertEquals(0, red(layout(ledge)), "a one-block ledge across the trace");

        final FakeLevel snowy = meadow();
        for (int x = -3; x <= 3; x++)
        {
            snowy.set(x, GRASS + 1, 0, Blocks.SNOW.defaultBlockState());
            snowy.set(x, GRASS + 1, 1, Blocks.POWDER_SNOW.defaultBlockState());
        }
        assertEquals(0, red(layout(snowy)), "snow layers and powder snow");
    }

    /**
     * What a player left outside any building is no obstacle any more, and there is no margin round it: the wall takes
     * its place. Only a building of the town stops a wall ({@link WallReglesTest}).
     */
    @Test
    void aPlayersBlockIsReplacedNotAnObstacle()
    {
        final FakeLevel level = meadow().set(0, GRASS + 1, 0, Blocks.OAK_PLANKS.defaultBlockState());
        final WallLayout layout = layout(level);
        assertEquals(0, red(layout));
        assertEquals(1, tops(layout).size(), "and the crest does not step over it");
    }

    @Test
    void aFarmPlotOutsideAnyBuildingIsReplaced()
    {
        final FakeLevel level = meadow();
        for (int x = -2; x <= 2; x++)
        {
            for (int z = -2; z <= 2; z++)
            {
                level.set(x, GRASS, z, Blocks.FARMLAND.defaultBlockState());
                level.set(x, GRASS + 1, z, Blocks.WHEAT.defaultBlockState());
            }
        }
        assertEquals(0, red(layout(level)));
    }

    @Test
    void aCarvedPumpkinIsReplacedToo()
    {
        final FakeLevel level = meadow().set(0, GRASS + 1, 0, Blocks.CARVED_PUMPKIN.defaultBlockState());
        assertEquals(0, red(layout(level)));
    }

    /**
     * A lake across the trace: grass dirt up to y = 59, water 60..63, flush with the meadow, width 2 * half + 1 along
     * the trace and the whole depth across it.
     */
    private static FakeLevel lake(final int half, final int depth)
    {
        final FakeLevel level = meadow();
        for (int x = -half; x <= half; x++)
        {
            for (int z = -20; z <= 20; z++)
            {
                for (int y = GRASS - depth + 1; y <= GRASS; y++)
                {
                    level.set(x, y, z, WATER);
                }
                level.set(x, GRASS - depth, z, SAND);
            }
        }
        return level;
    }
}
