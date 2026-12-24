package fr.kodistan.interregne.walls;

import net.minecraft.core.BlockPos;
import net.minecraft.tags.BlockTags;
import net.minecraft.tags.FluidTags;
import net.minecraft.world.level.LevelReader;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.LeavesBlock;
import net.minecraft.world.level.block.LiquidBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.levelgen.Heightmap;
import net.neoforged.neoforge.common.Tags;
import org.jetbrains.annotations.Nullable;

import java.util.Set;
import java.util.function.BooleanSupplier;
import java.util.function.Function;
import java.util.function.Predicate;

/**
 * Reads the ground a wall stands on. Trees, grass and flowers are not ground: the wall clears them. Anything else
 * that is not natural terrain (a hut, a path of planks, a farm, a fence) blocks the wall there.
 */
public final class Terrain
{
    /**
     * One column of terrain.
     *
     * @param ground  y of the highest ground block (water surface on water)
     * @param blocked a building or a player's block stands there
     * @param water   the ground is water: the wall will stand on piles
     * @param loaded  false when the chunk is not loaded: nothing is known
     */
    /**
     * @param road the cell is in the walkable core of a trade road: only a gate's passage may stand there
     */
    public record Probe(int ground, boolean blocked, boolean water, boolean loaded, boolean road)
    {
        public static final Probe UNKNOWN = new Probe(0, true, false, false);

        public Probe(final int ground, final boolean blocked, final boolean water, final boolean loaded)
        {
            this(ground, blocked, water, loaded, false);
        }
    }

    private static final int TREE_HEIGHT = 32;

    private Terrain()
    {
    }

    public static Probe probe(final LevelReader level, final int x, final int z)
    {
        return probe(level, x, z, null);
    }

    /**
     * Same, seeing through the blocks ignore accepts as well (the colony's own wall, when it is being retraced).
     */
    public static Probe probe(final LevelReader level, final int x, final int z, @Nullable final Predicate<BlockState> ignore)
    {
        if (!level.hasChunk(x >> 4, z >> 4))
        {
            return Probe.UNKNOWN;
        }
        final int min = level.getMinBuildHeight();
        int y = level.getHeight(Heightmap.Types.MOTION_BLOCKING, x, z) - 1;
        final BlockPos.MutableBlockPos pos = new BlockPos.MutableBlockPos(x, y, z);
        boolean seenThrough = false;
        while (y > min)
        {
            pos.setY(y);
            final BlockState state = level.getBlockState(pos);
            // Kelp or seagrass reaching the surface is the water's own top: reading through it would sink the cell onto
            // the seabed, a block under the water around it
            if (submergedPlant(state))
            {
                break;
            }
            if (!clearable(level, pos, state))
            {
                if (ignore == null || !ignore.test(state))
                {
                    break;
                }
                seenThrough = true;
            }
            y--;
        }
        pos.setY(y);
        final BlockState ground = level.getBlockState(pos);
        final boolean water = ground.getBlock() instanceof LiquidBlock || submergedPlant(ground);
        if (seenThrough && !water)
        {
            // A wall standing in water replaced the water under it with its piles: read through, the cell would sink to
            // the seabed and the crest drop by the water's depth. The water still around it gives the surface back.
            final int surface = waterAround(level, x, y, z);
            if (surface > y)
            {
                return new Probe(surface, false, true, true);
            }
        }
        return new Probe(y, !water && !natural(ground), water, true);
    }

    /**
     * What is known of a column whose chunk is not loaded here and that no building claims: nothing, and nothing against it.
     */
    public static final Probe LIBRE = new Probe(0, false, false, false);

    /**
     * The natural ground under whatever stands there: read through trees and grass as {@link #probe}, and through
     * anything that is not natural terrain as well (a player's lone block, a hand-laid path, placed leaves, a bare trunk),
     * which the wall replaces. Never used inside a building's footprint: there the wall is refused instead.
     */
    public static Probe through(final LevelReader level, final int x, final int z, @Nullable final Predicate<BlockState> ignore)
    {
        if (!level.hasChunk(x >> 4, z >> 4))
        {
            return LIBRE;
        }
        final int min = level.getMinBuildHeight();
        int y = level.getHeight(Heightmap.Types.MOTION_BLOCKING, x, z) - 1;
        final BlockPos.MutableBlockPos pos = new BlockPos.MutableBlockPos(x, y, z);
        boolean seenThrough = false;
        while (y > min)
        {
            pos.setY(y);
            final BlockState state = level.getBlockState(pos);
            if (submergedPlant(state) || state.getBlock() instanceof LiquidBlock
                  || natural(state) && !clearable(level, pos, state) && (ignore == null || !ignore.test(state)))
            {
                break;
            }
            seenThrough |= !clearable(level, pos, state);
            y--;
        }
        pos.setY(y);
        final BlockState ground = level.getBlockState(pos);
        final boolean water = ground.getBlock() instanceof LiquidBlock || submergedPlant(ground);
        if (seenThrough && !water)
        {
            // As in probe: under a wall's piles (or a player's pillar) standing in water, the water around is the surface
            final int surface = waterAround(level, x, y, z);
            if (surface > y)
            {
                return new Probe(surface, false, true, true);
            }
        }
        return new Probe(y, false, water, true);
    }

    /**
     * How far around a column the water left beside a wall's piles is looked for: past the wall's half width.
     */
    private static final int PILE_REACH = 6;

    /**
     * The surface of the water standing right above {@code y} in the nearest column around (x, z), or
     * {@link Integer#MIN_VALUE} when there is none.
     */
    private static int waterAround(final LevelReader level, final int x, final int y, final int z)
    {
        final BlockPos.MutableBlockPos pos = new BlockPos.MutableBlockPos();
        for (int d = 1; d <= PILE_REACH; d++)
        {
            for (final int[] dir : new int[][] {{1, 0}, {-1, 0}, {0, 1}, {0, -1}})
            {
                final int nx = x + dir[0] * d;
                final int nz = z + dir[1] * d;
                if (!level.hasChunk(nx >> 4, nz >> 4))
                {
                    continue;
                }
                pos.set(nx, y + 1, nz);
                if (!level.getFluidState(pos).is(FluidTags.WATER))
                {
                    continue;
                }
                while (pos.getY() < y + 64 && level.getFluidState(pos.above()).is(FluidTags.WATER))
                {
                    pos.move(0, 1, 0);
                }
                return pos.getY();
            }
        }
        return Integer.MIN_VALUE;
    }

    /**
     * A plant that grows under water, in the water block itself (kelp, seagrass, sea pickles, corals): not a liquid
     * block, but the wall reads it as water.
     */
    public static boolean submergedPlant(final BlockState state)
    {
        return state.getFluidState().is(FluidTags.WATER)
                 && (Plants.UNDERWATER.contains(state.getBlock()) || state.is(BlockTags.CORALS) || state.is(BlockTags.WALL_CORALS));
    }

    /**
     * Plants and natural decor the wall clears (or reads through) by name. Held apart so the blocks are only looked up
     * when first needed.
     */
    private static final class Plants
    {
        static final Set<Block> UNDERWATER = Set.of(Blocks.KELP, Blocks.KELP_PLANT, Blocks.SEAGRASS, Blocks.TALL_SEAGRASS, Blocks.SEA_PICKLE);

        /**
         * Crops that grow loose on natural ground (pumpkins and melons, hay bales left in the open), vines, small
         * mushrooms and the other soft decor of caves and swamps, powder snow. Those that are not solid are never seen
         * by the probe (the heightmap skips them) but are still cleared where the wall stands.
         */
        static final Set<Block> DECOR = Set.of(Blocks.PUMPKIN, Blocks.MELON, Blocks.HAY_BLOCK, Blocks.PUMPKIN_STEM, Blocks.ATTACHED_PUMPKIN_STEM,
          Blocks.MELON_STEM, Blocks.ATTACHED_MELON_STEM, Blocks.LILY_PAD, Blocks.COCOA, Blocks.BROWN_MUSHROOM, Blocks.RED_MUSHROOM,
          Blocks.POINTED_DRIPSTONE, Blocks.POWDER_SNOW, Blocks.MOSS_CARPET, Blocks.BIG_DRIPLEAF, Blocks.BIG_DRIPLEAF_STEM, Blocks.SMALL_DRIPLEAF,
          Blocks.SPORE_BLOSSOM, Blocks.HANGING_ROOTS, Blocks.CAVE_VINES, Blocks.CAVE_VINES_PLANT, Blocks.WEEPING_VINES, Blocks.WEEPING_VINES_PLANT,
          Blocks.TWISTING_VINES, Blocks.TWISTING_VINES_PLANT, Blocks.VINE, Blocks.GLOW_LICHEN, Blocks.FROGSPAWN, Blocks.TURTLE_EGG,
          Blocks.BAMBOO_SAPLING, Blocks.AZALEA, Blocks.FLOWERING_AZALEA);
    }

    /** Rocks other mods put in the ground (Create's scoria…): in no common tag, one at the bottom of a pit passed for a build. */
    public static final net.minecraft.tags.TagKey<Block> ROCHES_NATURELLES = BlockTags.create(
      net.minecraft.resources.ResourceLocation.fromNamespaceAndPath("interregne", "roches_naturelles"));

    /**
     * Natural ground: soil, sand, stone, ice, snow, ores, fluids.
     */
    public static boolean natural(final BlockState state)
    {
        return state.getBlock() instanceof LiquidBlock
                 || state.is(BlockTags.DIRT) || state.is(BlockTags.SAND) || state.is(BlockTags.BASE_STONE_OVERWORLD)
                 || state.is(BlockTags.BASE_STONE_NETHER) || state.is(BlockTags.TERRACOTTA) || state.is(BlockTags.ICE)
                 || state.is(BlockTags.SNOW) || state.is(Tags.Blocks.ORES) || state.is(Tags.Blocks.GRAVELS)
                 || state.is(Tags.Blocks.SANDSTONE_BLOCKS) || state.is(Tags.Blocks.STONES)
                 || state.is(Blocks.CLAY) || state.is(Blocks.DIRT_PATH) || state.is(Blocks.CALCITE) || state.is(Blocks.DRIPSTONE_BLOCK)
                 || state.is(Blocks.MAGMA_BLOCK) || state.is(Blocks.OBSIDIAN) || state.is(Blocks.BEDROCK)
                 || state.is(Blocks.SUSPICIOUS_GRAVEL) || state.is(Blocks.SMOOTH_BASALT) || state.is(Blocks.MANGROVE_ROOTS)
                 || state.is(BlockTags.CORAL_BLOCKS) || state.is(Blocks.AMETHYST_BLOCK) || state.is(Blocks.BUDDING_AMETHYST)
                 || state.is(Blocks.SCULK) || state.is(ROCHES_NATURELLES);
    }

    /**
     * What the wall clears on its way: air, grass, flowers, saplings, natural trees (logs under natural leaves, never
     * leaves a player placed).
     */
    public static boolean clearable(final LevelReader level, final BlockPos pos, final BlockState state)
    {
        return clearable(state, () -> treeLog(level, pos));
    }

    /**
     * Same, the caller saying how to tell whether a log belongs to a natural tree (only asked for a log).
     */
    public static boolean clearable(final BlockState state, final BooleanSupplier naturalLog)
    {
        if (state.isAir())
        {
            return true;
        }
        if (state.getBlock() instanceof LiquidBlock)
        {
            return false;
        }
        if (state.getBlock() instanceof LeavesBlock)
        {
            return !state.getValue(LeavesBlock.PERSISTENT);
        }
        if (state.is(BlockTags.LOGS))
        {
            return naturalLog.getAsBoolean();
        }
        return state.canBeReplaced() || state.is(BlockTags.FLOWERS) || state.is(BlockTags.SAPLINGS)
                 || state.is(Blocks.BAMBOO) || state.is(Blocks.SUGAR_CANE) || state.is(Blocks.CACTUS) || state.is(Blocks.SWEET_BERRY_BUSH)
                 || state.is(Blocks.BROWN_MUSHROOM_BLOCK) || state.is(Blocks.RED_MUSHROOM_BLOCK) || state.is(Blocks.MUSHROOM_STEM)
                 || state.is(Blocks.BEE_NEST) || state.is(Blocks.SNOW)
                 || Plants.DECOR.contains(state.getBlock()) || Plants.UNDERWATER.contains(state.getBlock())
                 || state.is(BlockTags.CORALS) || state.is(BlockTags.WALL_CORALS);
    }

    /**
     * A log belongs to a natural tree when natural (non persistent) leaves grow around the top of its trunk.
     */
    public static boolean treeLog(final LevelReader level, final BlockPos pos)
    {
        return treeLog(level::getBlockState, pos);
    }

    /**
     * An acacia's trunk leans: its next log is one step aside. Moves the cursor onto it.
     */
    private static boolean bend(final Function<BlockPos, BlockState> blocks, final BlockPos.MutableBlockPos cursor)
    {
        final BlockState log = blocks.apply(cursor);
        if (log == null)
        {
            return false;
        }
        for (final BlockPos aside : BlockPos.betweenClosed(cursor.offset(-1, 1, -1), cursor.offset(1, 1, 1)))
        {
            final BlockState state = blocks.apply(aside);
            if (state != null && state.is(BlockTags.LOGS) && state.is(log.getBlock()))
            {
                cursor.set(aside);
                return true;
            }
        }
        return false;
    }

    /**
     * Same, reading blocks through the given function; a block it cannot tell (null) counts as natural leaves, so
     * a tree at the edge of what is known is still a tree.
     */
    public static boolean treeLog(final Function<BlockPos, BlockState> blocks, final BlockPos pos)
    {
        final BlockPos.MutableBlockPos cursor = pos.mutable();
        int climbed = 0;
        while (climbed < TREE_HEIGHT)
        {
            final BlockState above = blocks.apply(cursor.above());
            if (above == null)
            {
                break;
            }
            if (above.is(BlockTags.LOGS))
            {
                cursor.move(0, 1, 0);
            }
            else if (!bend(blocks, cursor))
            {
                break;
            }
            climbed++;
        }
        final BlockPos top = cursor.immutable();
        for (final BlockPos near : BlockPos.betweenClosed(top.offset(-2, -1, -2), top.offset(2, 2, 2)))
        {
            final BlockState state = blocks.apply(near);
            if (state == null || (state.getBlock() instanceof LeavesBlock && !state.getValue(LeavesBlock.PERSISTENT)))
            {
                return true;
            }
        }
        return false;
    }
}
