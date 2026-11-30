package fr.kodistan.interregne.walls;

import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import org.junit.jupiter.api.Test;

import java.util.ArrayList;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * What the wall clears on its way and what it takes for terrain, block by block, on vanilla block states. A block
 * missing from {@link Terrain#clearable} or {@link Terrain#natural} shows up here by name (the playtest found
 * pumpkins, kelp and more by walking into them): to give the wall one more block, add it to the matching list.
 */
class TerrainTest
{
    private static final int GRASS = 63;

    /**
     * Soft or loose things lying on natural ground: the wall breaks them, they are never an obstacle.
     */
    private static final Block[] CLEARED = {
      Blocks.PUMPKIN, Blocks.MELON, Blocks.HAY_BLOCK, Blocks.PUMPKIN_STEM, Blocks.ATTACHED_PUMPKIN_STEM, Blocks.MELON_STEM, Blocks.ATTACHED_MELON_STEM,
      Blocks.SHORT_GRASS, Blocks.TALL_GRASS, Blocks.FERN, Blocks.LARGE_FERN, Blocks.DEAD_BUSH, Blocks.SNOW, Blocks.POWDER_SNOW,
      Blocks.DANDELION, Blocks.POPPY, Blocks.ROSE_BUSH, Blocks.SUNFLOWER, Blocks.OAK_SAPLING, Blocks.CHERRY_SAPLING, Blocks.PINK_PETALS,
      Blocks.SWEET_BERRY_BUSH, Blocks.SUGAR_CANE, Blocks.CACTUS, Blocks.BAMBOO, Blocks.BAMBOO_SAPLING,
      Blocks.BROWN_MUSHROOM, Blocks.RED_MUSHROOM, Blocks.BROWN_MUSHROOM_BLOCK, Blocks.RED_MUSHROOM_BLOCK, Blocks.MUSHROOM_STEM,
      Blocks.VINE, Blocks.CAVE_VINES, Blocks.CAVE_VINES_PLANT, Blocks.WEEPING_VINES, Blocks.WEEPING_VINES_PLANT, Blocks.TWISTING_VINES, Blocks.TWISTING_VINES_PLANT,
      Blocks.GLOW_LICHEN, Blocks.MOSS_CARPET, Blocks.HANGING_ROOTS, Blocks.SPORE_BLOSSOM, Blocks.BIG_DRIPLEAF, Blocks.BIG_DRIPLEAF_STEM, Blocks.SMALL_DRIPLEAF,
      Blocks.AZALEA, Blocks.FLOWERING_AZALEA, Blocks.COCOA, Blocks.POINTED_DRIPSTONE, Blocks.LILY_PAD, Blocks.FROGSPAWN, Blocks.TURTLE_EGG, Blocks.BEE_NEST,
      Blocks.KELP, Blocks.KELP_PLANT, Blocks.SEAGRASS, Blocks.TALL_SEAGRASS, Blocks.SEA_PICKLE,
      Blocks.TUBE_CORAL, Blocks.BRAIN_CORAL_FAN, Blocks.FIRE_CORAL_WALL_FAN
    };

    /**
     * Ground, built things and a player's decor: never cleared, the wall stops at them.
     */
    private static final Block[] KEPT = {
      Blocks.GRASS_BLOCK, Blocks.DIRT, Blocks.SAND, Blocks.GRAVEL, Blocks.STONE, Blocks.DEEPSLATE, Blocks.SNOW_BLOCK, Blocks.ICE,
      Blocks.OAK_PLANKS, Blocks.COBBLESTONE, Blocks.STONE_BRICKS, Blocks.BRICKS, Blocks.GLASS, Blocks.OAK_FENCE, Blocks.OAK_DOOR,
      Blocks.CHEST, Blocks.CRAFTING_TABLE, Blocks.FARMLAND, Blocks.CARVED_PUMPKIN, Blocks.JACK_O_LANTERN, Blocks.WHITE_WOOL,
      Blocks.TORCH, Blocks.OAK_SLAB, Blocks.OAK_STAIRS
    };

    /**
     * Ground the wall may stand on.
     */
    private static final Block[] NATURAL = {
      Blocks.GRASS_BLOCK, Blocks.DIRT, Blocks.COARSE_DIRT, Blocks.PODZOL, Blocks.MYCELIUM, Blocks.ROOTED_DIRT, Blocks.MUD, Blocks.MOSS_BLOCK, Blocks.DIRT_PATH,
      Blocks.SAND, Blocks.RED_SAND, Blocks.SUSPICIOUS_SAND, Blocks.GRAVEL, Blocks.SUSPICIOUS_GRAVEL, Blocks.CLAY,
      Blocks.STONE, Blocks.GRANITE, Blocks.DIORITE, Blocks.ANDESITE, Blocks.DEEPSLATE, Blocks.TUFF, Blocks.CALCITE, Blocks.DRIPSTONE_BLOCK,
      Blocks.BASALT, Blocks.SMOOTH_BASALT, Blocks.SANDSTONE, Blocks.RED_SANDSTONE, Blocks.TERRACOTTA, Blocks.ORANGE_TERRACOTTA,
      Blocks.ICE, Blocks.PACKED_ICE, Blocks.BLUE_ICE, Blocks.SNOW_BLOCK, Blocks.POWDER_SNOW, Blocks.COAL_ORE, Blocks.IRON_ORE, Blocks.OBSIDIAN,
      Blocks.MANGROVE_ROOTS, Blocks.MUDDY_MANGROVE_ROOTS, Blocks.TUBE_CORAL_BLOCK, Blocks.AMETHYST_BLOCK, Blocks.BUDDING_AMETHYST, Blocks.SCULK,
      Blocks.WATER, Blocks.LAVA
    };

    private static String name(final Block block)
    {
        return block.builtInRegistryHolder().key().location().getPath();
    }

    private static boolean cleared(final BlockState state)
    {
        return Terrain.clearable(state, () -> true);
    }

    @Test
    void everyListedPlantAndDecorIsCleared()
    {
        final List<String> missing = new ArrayList<>();
        FakeLevel.boot();
        for (final Block block : CLEARED)
        {
            if (!cleared(block.defaultBlockState()))
            {
                missing.add(name(block));
            }
        }
        assertTrue(missing.isEmpty(), "not in Terrain.clearable: " + missing);
    }

    @Test
    void groundAndBuiltThingsAreNeverCleared()
    {
        final List<String> wrong = new ArrayList<>();
        FakeLevel.boot();
        for (final Block block : KEPT)
        {
            if (cleared(block.defaultBlockState()))
            {
                wrong.add(name(block));
            }
        }
        assertTrue(wrong.isEmpty(), "cleared by Terrain.clearable although it must stop the wall: " + wrong);
    }

    @Test
    void everyListedGroundIsNatural()
    {
        final List<String> missing = new ArrayList<>();
        FakeLevel.boot();
        for (final Block block : NATURAL)
        {
            if (!Terrain.natural(block.defaultBlockState()))
            {
                missing.add(name(block));
            }
        }
        assertTrue(missing.isEmpty(), "not in Terrain.natural: " + missing);
    }

    /**
     * On dry land: the ground is read under the plant, whatever the plant.
     */
    @Test
    void aPlantOnTheGroundLeavesTheGroundFree()
    {
        final List<String> wrong = new ArrayList<>();
        for (final Block block : CLEARED)
        {
            if (Terrain.submergedPlant(block.defaultBlockState()))
            {
                // Waterlogged by default: its place is in the water, see aSubmergedPlantIsTheWaterSurface
                continue;
            }
            final FakeLevel level = FakeLevel.flat(Blocks.DIRT.defaultBlockState(), GRASS - 1, 2).set(0, GRASS, 0, Blocks.GRASS_BLOCK.defaultBlockState());
            level.set(0, GRASS + 1, 0, block.defaultBlockState());
            final Terrain.Probe probe = level.probe(0, 0);
            if (probe.blocked() || probe.ground() != GRASS || probe.water())
            {
                wrong.add(name(block) + " -> " + probe);
            }
        }
        assertTrue(wrong.isEmpty(), "on grass, these were not read as free grass: " + wrong);
    }

    /**
     * Built things and a player's decor on the ground stop the wall, on top of themselves.
     */
    @Test
    void builtThingsOnTheGroundBlockTheWall()
    {
        final List<String> wrong = new ArrayList<>();
        for (final Block block : new Block[] {Blocks.OAK_PLANKS, Blocks.COBBLESTONE, Blocks.STONE_BRICKS, Blocks.GLASS, Blocks.OAK_FENCE, Blocks.CHEST,
          Blocks.CRAFTING_TABLE, Blocks.CARVED_PUMPKIN, Blocks.JACK_O_LANTERN, Blocks.WHITE_WOOL, Blocks.OAK_SLAB})
        {
            final FakeLevel level = FakeLevel.flat(Blocks.DIRT.defaultBlockState(), GRASS - 1, 2).set(0, GRASS, 0, Blocks.GRASS_BLOCK.defaultBlockState());
            level.set(0, GRASS + 1, 0, block.defaultBlockState());
            if (!level.probe(0, 0).blocked())
            {
                wrong.add(name(block));
            }
        }
        assertTrue(wrong.isEmpty(), "must block the wall: " + wrong);
    }

    /**
     * A farm keeps blocking the wall, crops or not: the ground under them is farmland.
     */
    @Test
    void aFarmBlocksTheWall()
    {
        final FakeLevel level = FakeLevel.flat(Blocks.DIRT.defaultBlockState(), GRASS - 1, 2).set(0, GRASS, 0, Blocks.FARMLAND.defaultBlockState());
        level.set(0, GRASS + 1, 0, Blocks.PUMPKIN.defaultBlockState());
        assertTrue(level.probe(0, 0).blocked(), "a pumpkin on farmland: the farmland is the obstacle");
    }

    /**
     * The algae of the playtest, and anything that grows in the water block itself: the top of the water is the
     * ground, flush with the water around it, never the seabed under it.
     */
    @Test
    void aSubmergedPlantIsTheWaterSurface()
    {
        final List<String> wrong = new ArrayList<>();
        for (final Block block : new Block[] {Blocks.KELP, Blocks.KELP_PLANT, Blocks.SEAGRASS, Blocks.TALL_SEAGRASS, Blocks.SEA_PICKLE, Blocks.TUBE_CORAL, Blocks.BRAIN_CORAL_FAN, Blocks.FIRE_CORAL_WALL_FAN})
        {
            final FakeLevel level = FakeLevel.flat(Blocks.SAND.defaultBlockState(), GRASS - 4, 2);
            for (int x = -2; x <= 2; x++)
            {
                for (int z = -2; z <= 2; z++)
                {
                    for (int y = GRASS - 3; y <= GRASS; y++)
                    {
                        level.set(x, y, z, Blocks.WATER.defaultBlockState());
                    }
                }
            }
            final Terrain.Probe plain = level.probe(1, 0);
            for (int y = GRASS - 3; y <= GRASS; y++)
            {
                level.set(0, y, 0, block.defaultBlockState());
            }
            final Terrain.Probe probe = level.probe(0, 0);
            if (probe.blocked() || !probe.water() || probe.ground() != plain.ground())
            {
                wrong.add(name(block) + " -> " + probe + " (open water: " + plain + ")");
            }
        }
        assertTrue(wrong.isEmpty(), "not read as the water surface: " + wrong);
    }

    @Test
    void openWaterIsStillWater()
    {
        final FakeLevel level = FakeLevel.flat(Blocks.SAND.defaultBlockState(), GRASS - 4, 2);
        for (int y = GRASS - 3; y <= GRASS; y++)
        {
            level.set(0, y, 0, Blocks.WATER.defaultBlockState());
        }
        final Terrain.Probe probe = level.probe(0, 0);
        assertEquals(GRASS, probe.ground());
        assertTrue(probe.water() && !probe.blocked());
    }
}
