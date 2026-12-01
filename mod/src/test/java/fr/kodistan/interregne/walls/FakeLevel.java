package fr.kodistan.interregne.walls;

import net.minecraft.SharedConstants;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Holder;
import net.minecraft.core.MappedRegistry;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.core.registries.Registries;
import net.minecraft.server.Bootstrap;
import net.minecraft.server.packs.PackType;
import net.minecraft.server.packs.repository.ServerPacksSource;
import net.minecraft.server.packs.resources.MultiPackResourceManager;
import net.minecraft.tags.TagKey;
import net.minecraft.tags.TagLoader;
import net.minecraft.tags.BlockTags;
import net.minecraft.world.level.LevelReader;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.material.Fluid;
import net.neoforged.neoforge.common.Tags;

import java.lang.reflect.Proxy;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.stream.Collectors;

/**
 * A level made of a few hand-placed blocks, just enough for {@link Terrain#probe} to read: the real vanilla block
 * states, no server. Everything not placed is air.
 */
final class FakeLevel
{
    private final Map<BlockPos, BlockState> blocks = new HashMap<>();

    static
    {
        SharedConstants.tryDetectVersion();
        Bootstrap.bootStrap();
        bindVanillaBlockTags();
    }

    /**
     * Loads this class: the game's registries are up and the tags bound.
     */
    static void boot()
    {
    }

    /**
     * Block tags come from the datapack, which a unit test never loads: without this, {@code state.is(BlockTags.DIRT)}
     * is false for every block and {@link Terrain#natural} would call the ground an obstacle. The vanilla tags are read
     * from the game's own data, and NeoForge's few common tags the probe relies on are filled by hand.
     */
    private static void bindVanillaBlockTags()
    {
        if (Blocks.DIRT.defaultBlockState().is(BlockTags.DIRT))
        {
            return;
        }
        final MultiPackResourceManager resources = new MultiPackResourceManager(PackType.SERVER_DATA, List.of(ServerPacksSource.createVanillaPackSource()));
        final TagLoader<Holder<Block>> loader = new TagLoader<>(BuiltInRegistries.BLOCK::getHolder, Registries.tagsDirPath(Registries.BLOCK));
        final Map<TagKey<Block>, List<Holder<Block>>> tags = new HashMap<>();
        loader.loadAndBuild(resources).forEach((id, holders) -> tags.put(TagKey.create(Registries.BLOCK, id), new ArrayList<>(holders)));
        final Map<TagKey<Block>, List<Block>> common = Map.of(
          Tags.Blocks.GRAVELS, List.of(Blocks.GRAVEL),
          Tags.Blocks.ORES, List.of(Blocks.COAL_ORE, Blocks.IRON_ORE, Blocks.DEEPSLATE_GOLD_ORE),
          Tags.Blocks.STONES, List.of(Blocks.STONE, Blocks.GRANITE, Blocks.DIORITE, Blocks.ANDESITE),
          Tags.Blocks.SANDSTONE_BLOCKS, List.of(Blocks.SANDSTONE, Blocks.RED_SANDSTONE, Blocks.CUT_SANDSTONE));
        common.forEach((tag, blocks) -> tags.put(tag, blocks.stream().map(block -> (Holder<Block>) block.builtInRegistryHolder()).collect(Collectors.toList())));
        ((MappedRegistry<Block>) BuiltInRegistries.BLOCK).bindTags(tags);

        // Fluid tags too: a fluid is "water" through FluidTags.WATER
        final TagLoader<Holder<Fluid>> fluidLoader = new TagLoader<>(BuiltInRegistries.FLUID::getHolder, Registries.tagsDirPath(Registries.FLUID));
        final Map<TagKey<Fluid>, List<Holder<Fluid>>> fluids = new HashMap<>();
        fluidLoader.loadAndBuild(resources).forEach((id, holders) -> fluids.put(TagKey.create(Registries.FLUID, id), new ArrayList<>(holders)));
        ((MappedRegistry<Fluid>) BuiltInRegistries.FLUID).bindTags(fluids);
    }

    /**
     * A flat world of the given block up to groundY (inclusive) over a (2 * half + 1) square around the origin.
     */
    static FakeLevel flat(final BlockState ground, final int groundY, final int half)
    {
        final FakeLevel level = new FakeLevel();
        for (int x = -half; x <= half; x++)
        {
            for (int z = -half; z <= half; z++)
            {
                for (int y = 0; y <= groundY; y++)
                {
                    level.set(x, y, z, ground);
                }
            }
        }
        return level;
    }

    FakeLevel set(final int x, final int y, final int z, final BlockState state)
    {
        blocks.put(new BlockPos(x, y, z), state);
        return this;
    }

    BlockState get(final BlockPos pos)
    {
        return blocks.getOrDefault(pos, Blocks.AIR.defaultBlockState());
    }

    /**
     * Same as the game's MOTION_BLOCKING heightmap: the first block from the top that stops a body or holds a fluid.
     */
    private int height(final int x, final int z)
    {
        for (int y = 255; y >= 0; y--)
        {
            final BlockState state = get(new BlockPos(x, y, z));
            if (state.blocksMotion() || !state.getFluidState().isEmpty())
            {
                return y + 1;
            }
        }
        return 0;
    }

    LevelReader reader()
    {
        return (LevelReader) Proxy.newProxyInstance(LevelReader.class.getClassLoader(), new Class<?>[] {LevelReader.class}, (proxy, method, args) -> {
            switch (method.getName())
            {
                case "hasChunk":
                    return true;
                case "getMinBuildHeight":
                    return 0;
                case "getBlockState":
                    return get((BlockPos) args[0]);
                case "getFluidState":
                    return get((BlockPos) args[0]).getFluidState();
                case "getHeight":
                    if (args.length == 3)
                    {
                        return height((int) args[1], (int) args[2]);
                    }
                    break;
                default:
            }
            throw new UnsupportedOperationException("FakeLevel does not implement " + method.getName());
        });
    }

    Terrain.Probe probe(final int x, final int z)
    {
        return Terrain.probe(reader(), x, z);
    }
}
