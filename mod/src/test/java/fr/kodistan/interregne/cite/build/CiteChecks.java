package fr.kodistan.interregne.cite.build;

import it.unimi.dsi.fastutil.longs.LongArrayFIFOQueue;
import it.unimi.dsi.fastutil.longs.LongOpenHashSet;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.level.EmptyBlockGetter;
import net.minecraft.world.level.block.DoorBlock;
import net.minecraft.world.level.block.StairBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.DoubleBlockHalf;
import net.minecraft.world.level.block.state.properties.Half;

import java.util.ArrayList;
import java.util.List;
import java.util.function.IntBinaryOperator;

/**
 * What every city structure must pass, checked on a memory canvas in plan coordinates. Each check returns the problems
 * it found (empty when fine), worded for the person who has to fix them.
 */
public final class CiteChecks
{
    private CiteChecks()
    {
    }

    /**
     * Every block stands on a column of the plot.
     */
    public static List<String> insidePlot(final MemoryCanvas c, final Site.Area area)
    {
        final List<String> problems = new ArrayList<>();
        c.forEach((x, y, z, s) -> {
            if (!s.isAir() && !area.contains(x, z) && problems.size() < 5)
            {
                problems.add("block outside its plot: " + s.getBlock().getName().getString() + " at " + x + " " + y + " " + z);
            }
        });
        return problems;
    }

    /**
     * Every stair of a roof climbs toward the ridge: the block it faces is at least as high, the one behind it no higher.
     */
    public static List<String> roofsClimb(final MemoryCanvas c)
    {
        final List<String> problems = new ArrayList<>();
        for (final long p : c.roofBlocks())
        {
            final int x = BlockPos.getX(p);
            final int y = BlockPos.getY(p);
            final int z = BlockPos.getZ(p);
            final BlockState s = c.get(x, y, z);
            if (!(s.getBlock() instanceof StairBlock) || s.getValue(StairBlock.HALF) != Half.BOTTOM)
            {
                // Replaced by a chimney, a dormer…: nothing to check
                continue;
            }
            final Direction f = s.getValue(StairBlock.FACING);
            final boolean upAhead = !c.isAir(x + f.getStepX(), y, z + f.getStepZ()) || !c.isAir(x + f.getStepX(), y + 1, z + f.getStepZ());
            // Only the same slope counts behind: the eave of a taller neighbour against this one faces the other way
            final boolean upBehind = sameSlope(c, x - f.getStepX(), y + 1, z - f.getStepZ(), f) || sameSlope(c, x - f.getStepX(), y + 2, z - f.getStepZ(), f);
            if ((!upAhead || upBehind) && problems.size() < 5)
            {
                problems.add("roof stair at " + x + " " + y + " " + z + " faces " + f + (upBehind ? ", away from the ridge" : ", toward the eave"));
            }
        }
        return problems;
    }

    private static boolean sameSlope(final MemoryCanvas c, final int x, final int y, final int z, final Direction f)
    {
        final BlockState s = c.get(x, y, z);
        return c.isRoof(x, y, z) && s.getBlock() instanceof StairBlock && s.getValue(StairBlock.HALF) == Half.BOTTOM && s.getValue(StairBlock.FACING) == f;
    }

    /**
     * No block floats: each touches, through other blocks, one standing on the ground.
     */
    public static List<String> nothingFloats(final MemoryCanvas c, final IntBinaryOperator ground)
    {
        final LongOpenHashSet solid = new LongOpenHashSet();
        final LongArrayFIFOQueue queue = new LongArrayFIFOQueue();
        final LongOpenHashSet reached = new LongOpenHashSet();
        c.forEach((x, y, z, s) -> {
            if (!s.isAir())
            {
                final long p = BlockPos.asLong(x, y, z);
                solid.add(p);
                if (y <= ground.applyAsInt(x, z) + 1)
                {
                    reached.add(p);
                    queue.enqueue(p);
                }
            }
        });
        while (!queue.isEmpty())
        {
            final long p = queue.dequeueLong();
            for (final Direction d : Direction.values())
            {
                final long n = BlockPos.offset(p, d);
                if (solid.contains(n) && reached.add(n))
                {
                    queue.enqueue(n);
                }
            }
        }
        final List<String> problems = new ArrayList<>();
        for (final long p : solid)
        {
            if (!reached.contains(p))
            {
                if (problems.size() < 5)
                {
                    problems.add("floating block: " + c.get(BlockPos.getX(p), BlockPos.getY(p), BlockPos.getZ(p)).getBlock().getName().getString() + " at "
                                   + BlockPos.getX(p) + " " + BlockPos.getY(p) + " " + BlockPos.getZ(p));
                }
            }
        }
        if (solid.size() - reached.size() > 5)
        {
            problems.add("… " + (solid.size() - reached.size()) + " floating blocks in all");
        }
        return problems;
    }

    /**
     * At least one door opens toward {@code entrance}: free to step in behind it, and a walkable way out in front, one
     * block up or down at a time with headroom, until past the plot.
     */
    public static List<String> doorOnEntrance(final MemoryCanvas c, final Direction entrance, final Site.Area area, final IntBinaryOperator ground)
    {
        final List<long[]> doors = new ArrayList<>();
        c.forEach((x, y, z, s) -> {
            if (s.getBlock() instanceof DoorBlock && s.getValue(DoorBlock.HALF) == DoubleBlockHalf.LOWER)
            {
                doors.add(new long[] {x, y, z});
            }
        });
        if (doors.isEmpty())
        {
            return List.of("no door at all");
        }
        for (final long[] door : doors)
        {
            if (walkOut(c, (int) door[0], (int) door[1], (int) door[2], entrance, area, ground))
            {
                return List.of();
            }
        }
        return List.of(doors.size() + " door(s), none with a free way out toward " + entrance + " (first at " + doors.get(0)[0] + " " + doors.get(0)[1] + " "
                         + doors.get(0)[2] + ")");
    }

    private static boolean walkOut(final MemoryCanvas c, final int x, final int y, final int z, final Direction out, final Site.Area area, final IntBinaryOperator ground)
    {
        // Somebody can stand behind the door
        if (!passable(c, x - out.getStepX(), y, z - out.getStepZ(), ground) || !passable(c, x - out.getStepX(), y + 1, z - out.getStepZ(), ground))
        {
            return false;
        }
        int feet = y;
        int px = x;
        int pz = z;
        for (int step = 1; step < 64; step++)
        {
            px += out.getStepX();
            pz += out.getStepZ();
            boolean moved = false;
            for (final int dy : new int[] {0, -1, 1})
            {
                final int f = feet + dy;
                if (passable(c, px, f, pz, ground) && passable(c, px, f + 1, pz, ground) && standing(c, px, f - 1, pz, ground))
                {
                    feet = f;
                    moved = true;
                    break;
                }
            }
            if (!moved)
            {
                return false;
            }
            if (!area.contains(px, pz))
            {
                return true;
            }
        }
        return false;
    }

    private static boolean passable(final MemoryCanvas c, final int x, final int y, final int z, final IntBinaryOperator ground)
    {
        if (!c.drawn(x, y, z))
        {
            return y > ground.applyAsInt(x, z);
        }
        final BlockState s = c.get(x, y, z);
        return s.isAir() || (s.getCollisionShape(EmptyBlockGetter.INSTANCE, BlockPos.ZERO).isEmpty() && s.getFluidState().isEmpty());
    }

    private static boolean standing(final MemoryCanvas c, final int x, final int y, final int z, final IntBinaryOperator ground)
    {
        if (c.drawn(x, y, z))
        {
            final BlockState s = c.get(x, y, z);
            return !s.getCollisionShape(EmptyBlockGetter.INSTANCE, BlockPos.ZERO).isEmpty();
        }
        return y <= ground.applyAsInt(x, z);
    }
}
