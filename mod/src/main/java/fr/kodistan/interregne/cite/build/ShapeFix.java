package fr.kodistan.interregne.cite.build;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.level.EmptyBlockGetter;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.CrossCollisionBlock;
import net.minecraft.world.level.block.FenceBlock;
import net.minecraft.world.level.block.FenceGateBlock;
import net.minecraft.world.level.block.IronBarsBlock;
import net.minecraft.world.level.block.StairBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.minecraft.world.level.block.state.properties.BooleanProperty;
import net.minecraft.world.level.block.state.properties.StairsShape;
import net.minecraft.tags.BlockTags;

/**
 * The city is written without neighbour updates, so the blocks whose look depends on their neighbours are set right in
 * memory first: stair corners (hip and conical roofs), fences, panes and iron bars joined to what is beside them.
 * Mirrors vanilla's own rules (StairBlock.getStairsShape, FenceBlock.connectsTo, IronBarsBlock.attachsTo).
 */
public final class ShapeFix
{
    private ShapeFix()
    {
    }

    public static void apply(final MemoryCanvas canvas)
    {
        canvas.forEach((x, y, z, state) -> {
            if (state.getBlock() instanceof StairBlock)
            {
                canvas.set(x, y, z, state.setValue(StairBlock.SHAPE, stairsShape(canvas, state, x, y, z)));
            }
            else if (state.getBlock() instanceof CrossCollisionBlock)
            {
                canvas.set(x, y, z, links(canvas, state, x, y, z));
            }
        });
    }

    private static boolean isStairs(final BlockState state)
    {
        return state.getBlock() instanceof StairBlock;
    }

    private static BlockState at(final Canvas canvas, final int x, final int y, final int z, final Direction d)
    {
        return canvas.get(x + d.getStepX(), y + d.getStepY(), z + d.getStepZ());
    }

    private static StairsShape stairsShape(final Canvas canvas, final BlockState state, final int x, final int y, final int z)
    {
        final Direction facing = state.getValue(StairBlock.FACING);
        final BlockState front = at(canvas, x, y, z, facing);
        if (isStairs(front) && state.getValue(StairBlock.HALF) == front.getValue(StairBlock.HALF))
        {
            final Direction other = front.getValue(StairBlock.FACING);
            if (other.getAxis() != facing.getAxis() && canTakeShape(canvas, state, x, y, z, other.getOpposite()))
            {
                return other == facing.getCounterClockWise() ? StairsShape.OUTER_LEFT : StairsShape.OUTER_RIGHT;
            }
        }
        final BlockState back = at(canvas, x, y, z, facing.getOpposite());
        if (isStairs(back) && state.getValue(StairBlock.HALF) == back.getValue(StairBlock.HALF))
        {
            final Direction other = back.getValue(StairBlock.FACING);
            if (other.getAxis() != facing.getAxis() && canTakeShape(canvas, state, x, y, z, other))
            {
                return other == facing.getCounterClockWise() ? StairsShape.INNER_LEFT : StairsShape.INNER_RIGHT;
            }
        }
        return StairsShape.STRAIGHT;
    }

    private static boolean canTakeShape(final Canvas canvas, final BlockState state, final int x, final int y, final int z, final Direction face)
    {
        final BlockState side = at(canvas, x, y, z, face);
        return !isStairs(side) || side.getValue(StairBlock.FACING) != state.getValue(StairBlock.FACING)
                 || side.getValue(StairBlock.HALF) != state.getValue(StairBlock.HALF);
    }

    private static BlockState links(final Canvas canvas, final BlockState state, final int x, final int y, final int z)
    {
        BlockState fixed = state;
        for (final Direction d : Direction.Plane.HORIZONTAL)
        {
            final BooleanProperty prop = switch (d)
            {
                case NORTH -> BlockStateProperties.NORTH;
                case SOUTH -> BlockStateProperties.SOUTH;
                case EAST -> BlockStateProperties.EAST;
                default -> BlockStateProperties.WEST;
            };
            if (fixed.hasProperty(prop))
            {
                fixed = fixed.setValue(prop, joins(state, at(canvas, x, y, z, d), d));
            }
        }
        return fixed;
    }

    private static boolean joins(final BlockState self, final BlockState other, final Direction toward)
    {
        if (other.isAir())
        {
            return false;
        }
        final boolean sturdy = !Block.isExceptionForConnection(other) && other.isFaceSturdy(EmptyBlockGetter.INSTANCE, BlockPos.ZERO, toward.getOpposite());
        if (self.getBlock() instanceof FenceBlock)
        {
            final boolean sameFence = other.getBlock() instanceof FenceBlock && other.is(BlockTags.WOODEN_FENCES) == self.is(BlockTags.WOODEN_FENCES);
            final boolean gate = other.getBlock() instanceof FenceGateBlock && FenceGateBlock.connectsToDirection(other, toward);
            return sturdy || sameFence || gate;
        }
        // Panes and iron bars
        return sturdy || other.getBlock() instanceof IronBarsBlock || other.is(BlockTags.WALLS);
    }
}
