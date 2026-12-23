package fr.kodistan.interregne.cite.eglise;

import fr.kodistan.interregne.arena.ArenaStash;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.tags.BlockTags;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.Vec3;
import net.minecraft.world.phys.shapes.VoxelShape;
import org.jetbrains.annotations.Nullable;

/**
 * Where a player who went through the arena portal comes back: on the floor in front of it, out of the portal blocks,
 * facing the hall. Back inside the portal block they walked into, the next step would send them straight in again.
 * <p>
 * The side is the one the player came from (the side of the surface their position is on, whichever way they face, so
 * walking in backwards changes nothing); the other side is tried when that one is walled. A spot needs a floor and two
 * free blocks, no fluid, no fire; none within {@link #DISTANCES} blocks on either side: null, and the portal refuses.
 */
public final class PortalExit
{
    /** How far from the surface, tried in this order: two blocks clears the frame and its step, one is the last resort. */
    static final int[] DISTANCES = {2, 3, 1};

    private PortalExit()
    {
    }

    /**
     * The spot in front of the portal whose block {@code touched} the player at {@code from} used, as written by
     * {@link ArenaStash#position}; null when the block is no portal or no spot is safe.
     */
    @Nullable
    public static CompoundTag inFront(final ServerLevel level, final BlockPos touched, final Vec3 from)
    {
        final BlockState state = level.getBlockState(touched);
        if (!(state.getBlock() instanceof PortalBlock))
        {
            return null;
        }
        BlockPos bottom = touched;
        while (level.getBlockState(bottom.below()).getBlock() instanceof PortalBlock)
        {
            bottom = bottom.below();
        }
        // The surface runs along its axis: the player crosses it along the other horizontal one
        final Direction plus = state.getValue(PortalBlock.AXIS) == Direction.Axis.X ? Direction.SOUTH : Direction.EAST;
        final double offset = plus == Direction.SOUTH ? from.z - (touched.getZ() + 0.5) : from.x - (touched.getX() + 0.5);
        final Direction first = offset < 0 ? plus.getOpposite() : plus;
        for (final Direction side : new Direction[] {first, first.getOpposite()})
        {
            for (final int distance : DISTANCES)
            {
                final BlockPos at = bottom.relative(side, distance);
                for (final int dy : new int[] {0, 1, -1})
                {
                    final Double feet = feet(level, at.above(dy));
                    if (feet != null)
                    {
                        return ArenaStash.position(level.dimension(), at.getX() + 0.5, feet, at.getZ() + 0.5, side.toYRot(), 0f);
                    }
                }
            }
        }
        return null;
    }

    /**
     * Where the player stands, when no portal block is involved (the keeper's window): on the floor under them, at
     * most three blocks down (riding, jumping); null when that is no safe spot.
     */
    @Nullable
    public static CompoundTag standing(final ServerPlayer player)
    {
        final ServerLevel level = player.serverLevel();
        final BlockPos at = player.blockPosition();
        // From one block up: on the low step of a stair, the place to stand is on top of it
        for (int dy = 1; dy >= -3; dy--)
        {
            final Double feet = feet(level, at.above(dy));
            if (feet != null)
            {
                return ArenaStash.position(level.dimension(), at.getX() + 0.5, feet, at.getZ() + 0.5, player.getYRot(), 0f);
            }
        }
        return null;
    }

    /**
     * The height of the feet of a player standing in the block {@code pos}, null when they cannot stand there: on a
     * solid floor in an empty block, or on a carpet or a low slab, with a free block above.
     */
    @Nullable
    static Double feet(final ServerLevel level, final BlockPos pos)
    {
        final BlockState foot = level.getBlockState(pos);
        if (!clear(foot) || !free(level, pos.above()))
        {
            return null;
        }
        final VoxelShape shape = foot.getCollisionShape(level, pos);
        if (shape.isEmpty())
        {
            // A floor whose top reaches the full block counts too: the stairs in front of the hall's porter are not « sturdy »
            // on top, and the menu's « Entrer » refused everyone standing there (j4-arene, 110-111)
            final BlockState floor = level.getBlockState(pos.below());
            final VoxelShape under = floor.getCollisionShape(level, pos.below());
            final boolean solid = floor.isFaceSturdy(level, pos.below(), Direction.UP) || !under.isEmpty() && Math.abs(under.max(Direction.Axis.Y) - 1.0) < 1.0E-6;
            return solid && !floor.is(BlockTags.CAMPFIRES) ? (double) pos.getY() : null;
        }
        final double top = shape.max(Direction.Axis.Y);
        return top <= 0.5 ? pos.getY() + top : null;
    }

    private static boolean free(final ServerLevel level, final BlockPos pos)
    {
        final BlockState state = level.getBlockState(pos);
        return clear(state) && state.getCollisionShape(level, pos).isEmpty();
    }

    /** No portal, no fluid, no fire: what may share a block with the player. */
    private static boolean clear(final BlockState state)
    {
        return !(state.getBlock() instanceof PortalBlock) && state.getFluidState().isEmpty() && !state.is(BlockTags.FIRE) && !state.is(BlockTags.CAMPFIRES);
    }
}
