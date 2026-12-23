package fr.kodistan.interregne.war;

import java.util.ArrayList;
import java.util.List;

/**
 * The rules of a player's wall in an assault (validated by Duncan on 2026-12-19), without the world: when the troops
 * go straight through instead of walking around, how long a block holds, how the delay is capped, and which
 * corridor they cut. {@link PlayerWalls} and {@link WallBreaker} apply them to the world.
 * <ul>
 * <li>Troops never solve a maze: a detour more than {@link #DETOUR_FACTOR} times the straight line, or no way at
 * all, and they cut straight through.</li>
 * <li>Wood gives way fast, stone holds longer, nothing is unbreakable (obsidian included).</li>
 * <li>The assault's clock stands still while they break a player's wall, for {@link #DELAY_CAP} ticks at most per
 * assault: they break faster and faster ({@link #speed}), then an explosive charge opens the rest.</li>
 * <li>One corridor, one block wide and two high: the rest of the construction stands.</li>
 * <li>Natural terrain is never touched: the corridor stops at it, and the troops' old teleport stays the last
 * resort.</li>
 * </ul>
 * Starting values, to be tuned after an in-game try.
 */
public final class WallPierce
{
    /** A path longer than this many times the straight line is a maze: the troops cut through instead. */
    public static final double DETOUR_FACTOR = 2.0D;
    /** Closer than this to its goal, a troop never cuts anything: it is there. */
    public static final double MIN_STRAIGHT = 3.0D;
    /** How long the clock may stand still for walls in one assault, in ticks (about a minute). */
    public static final long DELAY_CAP = 20L * 60;
    /** How much faster the last blows land than the first, once the delay is nearly used up. */
    public static final double MAX_SPEEDUP = 4.0D;
    /** The charge's fuse, in ticks, between the hiss and the blast. */
    public static final int FUSE = 20;
    /** The hardest block takes this long to break by hand (ticks, at speed 1). */
    public static final int MAX_BLOCK_TICKS = 20 * 15;
    /** How far ahead a corridor is planned, in columns. */
    public static final int MAX_COLUMNS = 48;
    /** How far the corridor may step down from one column to the next. */
    public static final int MAX_DROP = 3;

    private WallPierce()
    {
    }

    /** Rule 2: whether the way round ({@code pathLength} blocks, or none) is too long against the straight line. */
    public static boolean detourTooLong(final double pathLength, final double straight)
    {
        return straight >= MIN_STRAIGHT && pathLength > DETOUR_FACTOR * straight;
    }

    /**
     * Rule 1: ticks a troop needs to break one block, at speed 1. Wood, glass, wool and the like ({@code soft}: no
     * pickaxe needed) give way fast; what needs a pickaxe holds longer, the harder the longer, up to
     * {@link #MAX_BLOCK_TICKS}; an "unbreakable" block (negative hardness) is the hardest, never immune.
     */
    public static int breakTicks(final float hardness, final boolean soft)
    {
        if (hardness < 0)
        {
            return MAX_BLOCK_TICKS;
        }
        final double ticks = soft ? 20 + 10 * hardness : 40 + 20 * hardness;
        return (int) Math.max(10, Math.min(MAX_BLOCK_TICKS, Math.round(ticks)));
    }

    /** Rule 4: how fast the troops break, given how long the clock has already stood still for walls. */
    public static double speed(final long delay)
    {
        return 1.0D + (MAX_SPEEDUP - 1.0D) * Math.min(1.0D, Math.max(0L, delay) / (double) DELAY_CAP);
    }

    /** Rule 4: the delay is used up, the next wall is opened by a charge and the clock no longer stops. */
    public static boolean charged(final long delay)
    {
        return delay >= DELAY_CAP;
    }

    /** What stands at one spot, as the corridor sees it. */
    public enum Cell
    {
        /** Nothing a troop bumps into: air, grass, water. */
        FREE,
        /** Built by a player: the troops break it. */
        PLAYER,
        /** Natural terrain: never touched. */
        NATURAL,
        /** Never cut by a corridor: a building of the town, its rampart. */
        KEPT
    }

    /** What the world holds at a spot (y up). */
    @FunctionalInterface
    public interface Grid
    {
        Cell at(int x, int y, int z);
    }

    /**
     * The corridor from a troop's feet to its goal: the columns it walks (feet positions, {x, y, z}, the start
     * first) and the player blocks to break, in order, each with the index of the column to stand on while
     * breaking it.
     */
    public record Plan(List<int[]> columns, List<int[]> blocks, List<Integer> standAt)
    {
        public boolean pierces()
        {
            return !blocks.isEmpty();
        }
    }

    /**
     * Rule 5: one corridor one block wide, two high, along a 4-connected straight line (each step walkable, no
     * corner to squeeze through), following the ground up one block or down {@link #MAX_DROP}. It stops at natural
     * terrain, at a kept block (building, rampart), at a fall too deep, at the goal or after {@link #MAX_COLUMNS}:
     * only the part before is cut.
     */
    public static Plan plan(final int sx, final int sy, final int sz, final int gx, final int gz, final Grid grid)
    {
        final List<int[]> columns = new ArrayList<>();
        final List<int[]> blocks = new ArrayList<>();
        final List<Integer> standAt = new ArrayList<>();
        int x = sx;
        int y = sy;
        int z = sz;
        columns.add(new int[] {x, y, z});
        final int dx = Math.abs(gx - sx);
        final int dz = Math.abs(gz - sz);
        final int stepX = Integer.signum(gx - sx);
        final int stepZ = Integer.signum(gz - sz);
        int doneX = 0;
        int doneZ = 0;
        while ((doneX < dx || doneZ < dz) && columns.size() <= MAX_COLUMNS)
        {
            // 4-connected line: step along the axis that lags most behind the straight line
            final boolean alongX = doneZ >= dz || (doneX < dx && (doneX + 0.5D) * dz < (doneZ + 0.5D) * dx);
            final int nx = alongX ? x + stepX : x;
            final int nz = alongX ? z : z + stepZ;
            final List<int[]> toBreak = new ArrayList<>();
            int ny = y;
            final Cell feet = grid.at(nx, y, nz);
            if (feet == Cell.NATURAL || feet == Cell.KEPT)
            {
                // A step up onto it: room above it, and above the troop's head where it stands now
                if (!clearable(grid.at(nx, y + 1, nz)) || !clearable(grid.at(nx, y + 2, nz)) || !clearable(grid.at(x, y + 2, z)))
                {
                    break;
                }
                addIfPlayer(grid, toBreak, x, y + 2, z);
                ny = y + 1;
            }
            else if (!clearable(feet) || !clearable(grid.at(nx, y + 1, nz)))
            {
                break;
            }
            else
            {
                int drop = 0;
                while (drop <= MAX_DROP && grid.at(nx, ny - 1, nz) == Cell.FREE)
                {
                    ny--;
                    drop++;
                }
                if (drop > MAX_DROP)
                {
                    break;
                }
            }
            if (!clearable(grid.at(nx, ny, nz)) || !clearable(grid.at(nx, ny + 1, nz)))
            {
                break;
            }
            addIfPlayer(grid, toBreak, nx, ny, nz);
            addIfPlayer(grid, toBreak, nx, ny + 1, nz);
            for (final int[] block : toBreak)
            {
                blocks.add(block);
                standAt.add(columns.size() - 1);
            }
            x = nx;
            y = ny;
            z = nz;
            if (alongX)
            {
                doneX++;
            }
            else
            {
                doneZ++;
            }
            columns.add(new int[] {x, y, z});
        }
        return new Plan(columns, blocks, standAt);
    }

    private static boolean clearable(final Cell cell)
    {
        return cell == Cell.FREE || cell == Cell.PLAYER;
    }

    private static void addIfPlayer(final Grid grid, final List<int[]> into, final int x, final int y, final int z)
    {
        if (grid.at(x, y, z) == Cell.PLAYER)
        {
            into.add(new int[] {x, y, z});
        }
    }
}
