package fr.kodistan.interregne.cite.jeux;

import fr.kodistan.interregne.cite.kit.KitBlocks;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.minecraft.world.phys.Vec3;
import org.jetbrains.annotations.Nullable;

/**
 * The geometry of the archery range, read from its single marker block, the {@code pas_de_tir}, whose {@code facing} is the
 * direction of the shot. Targets slide across the lane, 30 blocks ahead of the block, each at its own speed and phase.
 * Everything here is arithmetic on the game's clock, so the server and the tests agree on where a target is at any tick.
 *
 * @param anchor the pas de tir block: the shooter stands on it, the ground of the lane is at its bottom;
 * @param dir    the direction of the shot.
 */
public record ArcheryRange(BlockPos anchor, Direction dir)
{
    public static final String BLOCK = "pas_de_tir";

    /** Blocks between the pas de tir and the targets. */
    public static final int DISTANCE = 30;
    /** The targets slide this far to each side of the lane's axis. */
    public static final double HALF_WIDTH = 7.0;
    /** Radius of the target's disc, in blocks (the model is drawn twice as big). */
    public static final double RADIUS = 0.75;
    /** Height of the disc's centre above the ground. */
    public static final double CENTRE_HEIGHT = 1.25;
    /** The shooter must stay this close (horizontally) to the pas de tir. */
    public static final double STAY = 4.5;

    public static final int TARGETS = 4;

    /** Blocks per tick, each target its own. */
    private static final double[] SPEED = {0.10, 0.14, 0.18, 0.08};
    /** Where in its to-and-fro each target starts (fraction of a full cycle). */
    private static final double[] PHASE = {0.0, 0.5, 0.25, 0.75};
    /** Distance of each target's lane from the pas de tir: the farthest is 30 blocks, the others a block nearer each, so no two ever overlap. */
    private static final int[] DEPTH = {30, 29, 28, 27};

    /**
     * The pas de tir nearest to this position, if any block is near enough.
     */
    @Nullable
    public static ArcheryRange find(final ServerLevel level, final BlockPos near)
    {
        final Block marker = KitBlocks.get(BLOCK);
        if (marker == null)
        {
            return null;
        }
        BlockPos best = null;
        double bestDistance = Double.MAX_VALUE;
        for (final BlockPos pos : BlockPos.betweenClosed(near.offset(-14, -5, -14), near.offset(14, 5, 14)))
        {
            final BlockState state = level.getBlockState(pos);
            if (state.is(marker))
            {
                final double d = pos.distSqr(near);
                if (d < bestDistance)
                {
                    bestDistance = d;
                    best = pos.immutable();
                }
            }
        }
        if (best == null)
        {
            return null;
        }
        final Direction facing = level.getBlockState(best).getValue(BlockStateProperties.HORIZONTAL_FACING);
        return new ArcheryRange(best, facing);
    }

    /**
     * The side that is positive across the lane (to the shooter's right).
     */
    public Direction side()
    {
        return dir.getClockWise();
    }

    /** Where the shooter stands: the middle of the block, at its bottom. */
    public Vec3 base()
    {
        return new Vec3(anchor.getX() + 0.5, anchor.getY(), anchor.getZ() + 0.5);
    }

    /**
     * The world point at {@code along} blocks ahead of the pas de tir, {@code across} to the right, {@code up} above the ground.
     */
    public Vec3 point(final double along, final double across, final double up)
    {
        return base().add(dir.getStepX() * along + side().getStepX() * across, up, dir.getStepZ() * along + side().getStepZ() * across);
    }

    public double alongOf(final Vec3 p)
    {
        final Vec3 b = base();
        return (p.x - b.x) * dir.getStepX() + (p.z - b.z) * dir.getStepZ();
    }

    public double acrossOf(final Vec3 p)
    {
        final Vec3 b = base();
        return (p.x - b.x) * side().getStepX() + (p.z - b.z) * side().getStepZ();
    }

    /** Distance of target {@code i}'s plane from the pas de tir. */
    public static int depth(final int i)
    {
        return DEPTH[i];
    }

    /**
     * A triangle wave of period 1 between -1 and 1: 1 at 0, -1 at a half.
     */
    static double triangle(final double u)
    {
        final double f = u - Math.floor(u);
        return 4 * Math.abs(f - 0.5) - 1;
    }

    /** Position of target {@code i} across the lane, {@code ticks} after the start of the game. */
    public static double across(final int i, final long ticks)
    {
        return HALF_WIDTH * triangle(PHASE[i] + ticks * SPEED[i] / (4 * HALF_WIDTH));
    }

    /**
     * How many ticks from {@code ticks} until target {@code i} reaches the end of its run (at least 1).
     */
    public static int untilTurn(final int i, final long ticks)
    {
        final double perHalf = 2 * HALF_WIDTH / SPEED[i];
        final double u = PHASE[i] * 4 * HALF_WIDTH / SPEED[i] + ticks;
        final double into = u % perHalf;
        return Math.max(1, (int) Math.ceil(perHalf - into));
    }

    /**
     * What a hit at this distance from the disc's centre is worth: the bull's-eye 10, then 7, 5, and 3 on the rim; 0 outside.
     */
    public static int points(final double distance)
    {
        if (distance <= 0.12)
        {
            return 10;
        }
        if (distance <= 0.30)
        {
            return 7;
        }
        if (distance <= 0.50)
        {
            return 5;
        }
        return distance <= RADIUS ? 3 : 0;
    }
}
