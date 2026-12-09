package fr.kodistan.interregne.cite.build;

import net.minecraft.world.level.block.DoorBlock;
import net.minecraft.world.level.block.FenceGateBlock;
import net.minecraft.world.level.block.state.BlockState;

import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Collections;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/**
 * A walker on the whole city ({@link CiteScene}), with a player's rules: a step goes to one of the four neighbouring
 * columns and climbs or drops one block at most; the feet cell may hold something low (carpet, pressure plate, slab, a
 * stair the player walks up: collision top at most 0.5) and the head cell nothing at all; no water, no lava. A fence,
 * wall or lantern post below (collision 1.5) lifts the body half a block, and no step may rise more than a jump
 * ({@link #MAX_RISE}): a fence is never climbed from the ground beside it. Doors and
 * fence gates count as open, unless the walker is told to keep doors closed. Shared by the path tests (doors to their path, south gate to the palace).
 */
public final class SceneWalker
{
    /** A standing place: the feet cell. */
    public record Cell(int x, int y, int z)
    {
    }

    /** What a walk found: the cells from start to goal (both included), or none, and how many cells it explored. */
    public record Walk(List<Cell> path, int explored)
    {
        public boolean found()
        {
            return !path.isEmpty();
        }

        /** Steps taken (cells minus one), or -1 when the goal was not reached. */
        public int steps()
        {
            return path.size() - 1;
        }
    }

    public interface Goal
    {
        boolean reached(int x, int y, int z);
    }

    /** The highest feet a body may have on a block: a slab or a stair's low half, not a fence. */
    public static final double MAX_FEET = 0.5;

    /** The highest rise of one step, feet to feet: a jump (about 1.25 blocks), so a block yes, a fence or a slab on a block no. */
    public static final double MAX_RISE = 1.25;

    private static final int[][] SIDES = {{1, 0}, {-1, 0}, {0, 1}, {0, -1}};

    private final CiteScene scene;
    private final boolean   doorsClosed;

    public SceneWalker(final CiteScene scene)
    {
        this(scene, false);
    }

    /**
     * With {@code doorsClosed}, a door is a wall (fence gates still open): the walk tells which side of a door can be
     * reached from the street without going through a door ({@link CiteDoorsTest#doorsOpenInward}).
     */
    public SceneWalker(final CiteScene scene, final boolean doorsClosed)
    {
        this.scene = scene;
        this.doorsClosed = doorsClosed;
    }

    /** Collision height of a cell, gates open, doors open unless this walker keeps them closed. */
    public double collision(final int x, final int y, final int z)
    {
        final double c = scene.collision(x, y, z);
        if (c > 0)
        {
            final BlockState s = scene.drawnState(x, y, z);
            if (s != null && ((!doorsClosed && s.getBlock() instanceof DoorBlock) || s.getBlock() instanceof FenceGateBlock))
            {
                return 0;
            }
        }
        return c;
    }

    /** Whether a body can stand with its feet in this cell. */
    public boolean standable(final int x, final int y, final int z)
    {
        if (scene.fluid(x, y, z) || scene.fluid(x, y + 1, z))
        {
            return false;
        }
        final double feet = collision(x, y, z);
        if (feet > MAX_FEET || collision(x, y + 1, z) > 0)
        {
            return false;
        }
        if (feet > 0)
        {
            // Standing on a slab: the head reaches into the second block above
            return collision(x, y + 2, z) <= 0;
        }
        final double below = collision(x, y - 1, z);
        if (below <= 0 || scene.fluid(x, y - 1, z))
        {
            return false;
        }
        // On a fence or a wall the body stands half a block up, as on a slab
        return below <= 1 || collision(x, y + 2, z) <= 0;
    }

    /** How high above the bottom of this feet cell the body stands: a slab in it, or a fence below it. */
    public double floor(final int x, final int y, final int z)
    {
        final double feet = collision(x, y, z);
        if (feet > 0)
        {
            return feet;
        }
        return Math.max(0, collision(x, y - 1, z) - 1);
    }

    /**
     * The feet cell of the column closest to {@code y} (searched {@code reach} blocks up and down), or null when none is
     * standable.
     */
    public Cell stand(final int x, final int z, final int y, final int reach)
    {
        for (int d = 0; d <= reach; d++)
        {
            if (standable(x, y + d, z))
            {
                return new Cell(x, y + d, z);
            }
            if (d > 0 && standable(x, y - d, z))
            {
                return new Cell(x, y - d, z);
            }
        }
        return null;
    }

    /**
     * Breadth-first walk from {@code start} to the nearest cell that meets the goal, in at most {@code maxSteps} steps and
     * {@code maxCells} explored cells. The path is empty when it fails.
     */
    public Walk walk(final Cell start, final Goal goal, final int maxSteps, final int maxCells)
    {
        final Map<Long, Long> parent = new HashMap<>();
        final ArrayDeque<long[]> queue = new ArrayDeque<>();
        final long s = key(start.x(), start.y(), start.z());
        parent.put(s, s);
        queue.add(new long[] {s, 0});
        while (!queue.isEmpty() && parent.size() < maxCells)
        {
            final long[] head = queue.poll();
            final int x = x(head[0]);
            final int y = y(head[0]);
            final int z = z(head[0]);
            if (goal.reached(x, y, z))
            {
                return new Walk(path(parent, head[0]), parent.size());
            }
            if (head[1] >= maxSteps)
            {
                continue;
            }
            for (final int[] side : SIDES)
            {
                final int nx = x + side[0];
                final int nz = z + side[1];
                for (final int dy : new int[] {0, 1, -1})
                {
                    final long k = key(nx, y + dy, nz);
                    if (parent.containsKey(k) || !standable(nx, y + dy, nz))
                    {
                        continue;
                    }
                    if (dy + floor(nx, y + dy, nz) - floor(x, y, z) > MAX_RISE + 1e-9)
                    {
                        // Higher than a jump: a fence, a wall or a slab on a block
                        continue;
                    }
                    if (dy > 0 && collision(x, y + 2, z) > 0)
                    {
                        // No room to jump up from here
                        continue;
                    }
                    if (dy < 0 && collision(nx, y + 1, nz) > 0)
                    {
                        // Dropping down needs the cell at the starting height free as well
                        continue;
                    }
                    parent.put(k, head[0]);
                    queue.add(new long[] {k, head[1] + 1});
                }
            }
        }
        return new Walk(List.of(), parent.size());
    }

    private static List<Cell> path(final Map<Long, Long> parent, final long end)
    {
        final List<Cell> cells = new ArrayList<>();
        long k = end;
        while (true)
        {
            cells.add(new Cell(x(k), y(k), z(k)));
            final long p = parent.get(k);
            if (p == k)
            {
                break;
            }
            k = p;
        }
        Collections.reverse(cells);
        return cells;
    }

    private static long key(final int x, final int y, final int z)
    {
        return ((long) (x + (1 << 20)) << 38) | ((long) (z + (1 << 20)) << 17) | (y + 512);
    }

    private static int x(final long k)
    {
        return (int) (k >>> 38) - (1 << 20);
    }

    private static int z(final long k)
    {
        return (int) ((k >>> 17) & ((1L << 21) - 1)) - (1 << 20);
    }

    private static int y(final long k)
    {
        return (int) (k & ((1 << 17) - 1)) - 512;
    }
}
