package fr.kodistan.interregne.cite.build;

import fr.kodistan.interregne.InterregneMod;
import net.minecraft.core.Direction;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.minecraft.world.level.block.state.properties.Half;
import net.minecraft.world.level.block.state.properties.SlabType;
import org.jetbrains.annotations.Nullable;

import java.util.function.Supplier;

/**
 * A building material: a block of the custom kit (interregne:&lt;name&gt;, delivered by fr.kodistan.interregne.cite.kit) or of
 * another mod (a full id such as kirriscasino:crystal_chandelier) when it exists, the vanilla stand-in until then. Resolved on first use, once registries are complete.
 */
public final class Mat implements Supplier<BlockState>
{
    @Nullable
    private final String kit;
    private final Supplier<BlockState> fallback;
    @Nullable
    private BlockState resolved;

    private Mat(@Nullable final String kit, final Supplier<BlockState> fallback)
    {
        this.kit = kit;
        this.fallback = fallback;
    }

    /**
     * interregne:{@code name} if the kit has it, otherwise {@code fallback}.
     */
    public static Mat kit(final String name, final Block fallback)
    {
        return new Mat(name, fallback::defaultBlockState);
    }

    public static Mat kit(final String name, final Mat fallback)
    {
        return new Mat(name, fallback);
    }

    public static Mat of(final Block block)
    {
        return new Mat(null, block::defaultBlockState);
    }

    public static Mat of(final BlockState state)
    {
        return new Mat(null, () -> state);
    }

    @Override
    public BlockState get()
    {
        if (resolved == null)
        {
            resolved = resolve();
        }
        return resolved;
    }

    private BlockState resolve()
    {
        if (kit != null)
        {
            final ResourceLocation id = kit.contains(":") ? ResourceLocation.parse(kit) : ResourceLocation.fromNamespaceAndPath("interregne", kit);
            final Block block = BuiltInRegistries.BLOCK.getOptional(id).orElse(null);
            if (block != null)
            {
                return block.defaultBlockState();
            }
            if (!"interregne".equals(id.getNamespace()))
            {
                // A block of another mod (the casino's): its absence is a setup problem, not a reason to build silently without it
                InterregneMod.LOGGER.warn("Cité : bloc {} introuvable, remplacé par un bloc vanilla (le mod est-il installé ?)", id);
            }
        }
        return fallback.get();
    }

    /**
     * Whether the kit block is used rather than the stand-in.
     */
    public boolean fromKit()
    {
        return kit != null && get() != fallback.get();
    }

    /**
     * A log or beam along this axis (unchanged for a block without an axis).
     */
    public BlockState axis(final Direction.Axis axis)
    {
        final BlockState s = get();
        return s.hasProperty(BlockStateProperties.AXIS) ? s.setValue(BlockStateProperties.AXIS, axis) : s;
    }

    /**
     * Turned toward this direction (stairs, trapdoors, doors, lanterns on walls…), when the block can be.
     */
    public BlockState facing(final Direction facing)
    {
        final BlockState s = get();
        if (s.hasProperty(BlockStateProperties.HORIZONTAL_FACING) && facing.getAxis().isHorizontal())
        {
            return s.setValue(BlockStateProperties.HORIZONTAL_FACING, facing);
        }
        if (s.hasProperty(BlockStateProperties.FACING))
        {
            return s.setValue(BlockStateProperties.FACING, facing);
        }
        return s;
    }

    /**
     * Stairs climbing toward {@code facing}, upside down when {@code top}.
     */
    public BlockState stairs(final Direction facing, final boolean top)
    {
        BlockState s = facing(facing);
        if (s.hasProperty(BlockStateProperties.HALF))
        {
            s = s.setValue(BlockStateProperties.HALF, top ? Half.TOP : Half.BOTTOM);
        }
        return s;
    }

    public BlockState slab(final boolean top)
    {
        final BlockState s = get();
        return s.hasProperty(BlockStateProperties.SLAB_TYPE) ? s.setValue(BlockStateProperties.SLAB_TYPE, top ? SlabType.TOP : SlabType.BOTTOM) : s;
    }

    /**
     * An open trapdoor flat against a wall, showing toward {@code out} (a shutter), or a closed one on top of its block.
     */
    public BlockState trapdoor(final Direction out, final boolean open, final boolean top)
    {
        BlockState s = facing(out);
        if (s.hasProperty(BlockStateProperties.OPEN))
        {
            s = s.setValue(BlockStateProperties.OPEN, open);
        }
        if (s.hasProperty(BlockStateProperties.HALF))
        {
            s = s.setValue(BlockStateProperties.HALF, top ? Half.TOP : Half.BOTTOM);
        }
        return s;
    }
}
