package fr.kodistan.interregne.colony;

import com.ldtteam.structurize.api.RotationMirror;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import org.jetbrains.annotations.Nullable;

import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.List;
import java.util.Set;

/**
 * Which side of a hut blueprint its entrance is on, for the green arrow on the ghost (tutoriel 1b, point 8: every
 * building, every style). Read from the blocks only, without Structurize, so the catalogue test checks it on every
 * plan without a game. Rules, first that concludes:
 * <ol>
 * <li>{@link Rule#PORTE}: a real door ({@code *_door}, lower half) with its foot at the hut's level (one block up or
 * down allowed) that gives onto the outside: going straight from it, along its facing or the opposite way, the edge of
 * the box is reached through cells a body can walk through, or cells with nothing over them. The door nearest the hut
 * wins, the side is the edge reached.</li>
 * <li>{@link Rule#PASSAGE}: no such door (most MineColonies plans have none, or an open bay): the shortest way out of
 * the hut to the edge of the box, walking, stepping one block up, dropping down and using ladders, counted in cells
 * under a roof. The last roofed cell of that way is the opening, the side is the way it leaves it. This is the bay rule
 * of {@code check_blueprints.py entrance()} made general: the bay is only kept if a body really gets out through it.</li>
 * <li>{@link Rule#FACADE}: the way out never passes under anything, the hut stands in the open (mystical site, fisher's
 * pier, crusher...): no opening exists, the side is the one the hut block faces. Not in the conception (2.10 wants
 * {@code null} here): a guess, so DoorSideCatalogueTest writes every such plan to {@code build/doorside-facade.txt} for
 * the report. Keeping the rule is Duncan's call.</li>
 * </ol>
 * Otherwise {@code null}: a hut shut in at its level (listed by DoorSideCatalogueTest, never guessed).
 * <p>
 * The result is in the frame of the blueprint as stored, not rotated: {@link #rotate} turns it with the ghost.
 */
public final class DoorSide
{
    /**
     * A blueprint seen as a box of named blocks, x and z horizontal. Outside the box is air.
     */
    public interface BlockGrid
    {
        int sizeX();

        int sizeY();

        int sizeZ();

        /** Registry name of the block, e.g. {@code minecraft:oak_door}. */
        String name(int x, int y, int z);

        /** A block state property as written in the blueprint, or null. */
        @Nullable
        String property(int x, int y, int z, String key);

        /** Where the hut block is in the box. */
        BlockPos hut();
    }

    public enum Rule
    {
        PORTE, PASSAGE, FACADE
    }

    /**
     * @param side side of the box the entrance faces, unrotated frame
     * @param cell the door, or the last roofed cell of the way out, or the hut for {@link Rule#FACADE}
     */
    public record Result(Direction side, BlockPos cell, Rule rule)
    {
    }

    private static final Set<String> EMPTY = Set.of("minecraft:air", "minecraft:cave_air", "minecraft:void_air", "structurize:blocksubstitution");
    /** Blocks a body walks through: same list as check_blueprints.py and BlueprintEntranceTest. */
    private static final String[] FREE = {"_door", "fence_gate", "ladder", "banner", "carpet", "button", "pressure_plate", "_sign", "torch"};
    private static final Direction[] SIDES = {Direction.NORTH, Direction.SOUTH, Direction.EAST, Direction.WEST};

    private DoorSide()
    {
    }

    @Nullable
    public static Result find(final BlockGrid grid)
    {
        final Box box = new Box(grid);
        final Result door = door(box);
        Result found = door != null ? door : passage(box);
        if (found == null)
        {
            // A hut shut in by fences or battlements: rather the way over them than no side at all
            box.enjambe = true;
            found = passage(box);
        }
        return found == null || found.rule() == Rule.FACADE || !box.fenced(found) ? found : gate(box, found);
    }

    /**
     * The door gives onto a yard and its fence stands straight ahead: the entrance is where a body walking from the door leaves
     * the box, by the gate. The door's own side when no way out is found.
     */
    private static Result gate(final Box box, final Result door)
    {
        final BlockPos from = door.cell();
        final int start = box.index(from.getX(), from.getY(), from.getZ());
        final boolean[] seen = new boolean[box.sx * box.sy * box.sz];
        final ArrayDeque<Integer> queue = new ArrayDeque<>();
        seen[start] = true;
        queue.add(start);
        while (!queue.isEmpty())
        {
            final BlockPos c = box.pos(queue.poll());
            for (final Direction d : SIDES)
            {
                final int nx = c.getX() + d.getStepX();
                final int nz = c.getZ() + d.getStepZ();
                if (nx < 0 || nx >= box.sx || nz < 0 || nz >= box.sz)
                {
                    return new Result(d, c, door.rule());
                }
                final int n = box.move(c.getX(), c.getY(), c.getZ(), nx, nz);
                if (n >= 0 && !seen[n])
                {
                    seen[n] = true;
                    queue.add(n);
                }
            }
        }
        return door;
    }

    /**
     * The side once the blueprint is turned and mirrored as Structurize does it ({@code StructureTemplate.transform}:
     * mirror first, then rotation).
     */
    public static Direction rotate(final Direction side, final RotationMirror rotationMirror)
    {
        return rotationMirror.rotation().rotate(rotationMirror.mirror().mirror(side));
    }

    /** The side the hut block faces, or null if it has no horizontal facing. */
    @Nullable
    public static Direction hutFacing(final BlockGrid grid)
    {
        final BlockPos hut = grid.hut();
        final String facing = grid.property(hut.getX(), hut.getY(), hut.getZ(), "facing");
        final Direction direction = facing == null ? null : Direction.byName(facing);
        return direction != null && direction.getAxis().isHorizontal() ? direction : null;
    }

    @Nullable
    private static Result door(final Box box)
    {
        final BlockPos hut = box.grid.hut();
        Result best = null;
        int bestDistance = Integer.MAX_VALUE;
        for (int y = Math.max(0, hut.getY() - 1); y <= Math.min(box.sy - 1, hut.getY() + 1); y++)
        {
            for (int z = 0; z < box.sz; z++)
            {
                for (int x = 0; x < box.sx; x++)
                {
                    if (!box.grid.name(x, y, z).endsWith("_door") || !"lower".equals(box.grid.property(x, y, z, "half")))
                    {
                        continue;
                    }
                    final String facing = box.grid.property(x, y, z, "facing");
                    final Direction front = facing == null ? null : Direction.byName(facing);
                    if (front == null || !front.getAxis().isHorizontal())
                    {
                        continue;
                    }
                    final int distance = Math.abs(x - hut.getX()) + Math.abs(y - hut.getY()) + Math.abs(z - hut.getZ());
                    if (distance >= bestDistance)
                    {
                        continue;
                    }
                    final boolean ahead = box.ray(x, y, z, front);
                    final boolean behind = box.ray(x, y, z, front.getOpposite());
                    if (!ahead && !behind)
                    {
                        continue;
                    }
                    Direction side = ahead ? front : front.getOpposite();
                    if (ahead && behind)
                    {
                        // A door in a lone wall: the side away from the hut
                        final int away = front.getStepX() * (x - hut.getX()) + front.getStepZ() * (z - hut.getZ());
                        side = away >= 0 ? front : front.getOpposite();
                    }
                    best = new Result(side, new BlockPos(x, y, z), Rule.PORTE);
                    bestDistance = distance;
                }
            }
        }
        return best;
    }

    /**
     * 0-1 breadth-first search from the cells next to the hut to the edge of the box, a roofed cell costing 1 and an
     * open one 0: the way found crosses as few roofed cells as possible, so it leaves the building by its opening and
     * not through a wall or over the roof.
     */
    @Nullable
    private static Result passage(final Box box)
    {
        final BlockPos hut = box.grid.hut();
        final int size = box.sx * box.sy * box.sz;
        final int[] cost = new int[size];
        final int[] parent = new int[size];
        final boolean[] done = new boolean[size];
        Arrays.fill(cost, Integer.MAX_VALUE);
        final ArrayDeque<Integer> queue = new ArrayDeque<>();
        for (final Direction d : SIDES)
        {
            for (final int dy : new int[] {0, -1, 1})
            {
                final int x = hut.getX() + d.getStepX();
                final int y = hut.getY() + dy;
                final int z = hut.getZ() + d.getStepZ();
                if (box.inside(x, y, z) && box.walkable(x, y, z))
                {
                    final int i = box.index(x, y, z);
                    final int k = box.roofed(x, y, z) ? 1 : 0;
                    if (k < cost[i])
                    {
                        cost[i] = k;
                        parent[i] = -1;
                        if (k == 0)
                        {
                            queue.addFirst(i);
                        }
                        else
                        {
                            queue.addLast(i);
                        }
                    }
                    break;
                }
            }
        }
        while (!queue.isEmpty())
        {
            final int c = queue.pollFirst();
            if (done[c])
            {
                continue;
            }
            done[c] = true;
            final int x = c % box.sx;
            final int z = (c / box.sx) % box.sz;
            final int y = c / (box.sx * box.sz);
            for (final Direction d : SIDES)
            {
                final int nx = x + d.getStepX();
                final int nz = z + d.getStepZ();
                if (nx < 0 || nx >= box.sx || nz < 0 || nz >= box.sz)
                {
                    return way(box, parent, c, d);
                }
                final int n = box.move(x, y, z, nx, nz);
                if (n >= 0)
                {
                    relax(box, cost, parent, queue, c, n);
                }
            }
            if (box.climbable(x, y, z) || box.climbable(x, y + 1, z))
            {
                for (final int ny : new int[] {y + 1, y - 1})
                {
                    if (ny >= 0 && ny < box.sy - 1 && box.walkable(x, ny, z))
                    {
                        relax(box, cost, parent, queue, c, box.index(x, ny, z));
                    }
                }
            }
        }
        return null;
    }

    private static void relax(final Box box, final int[] cost, final int[] parent, final ArrayDeque<Integer> queue, final int from, final int to)
    {
        final int k = cost[from] + (box.roofed(to) ? 1 : 0);
        if (k < cost[to])
        {
            cost[to] = k;
            parent[to] = from;
            if (k == cost[from])
            {
                queue.addFirst(to);
            }
            else
            {
                queue.addLast(to);
            }
        }
    }

    /** The way that left the box from {@code end} toward {@code out}: where it last was under a roof, and which way it went on. */
    @Nullable
    private static Result way(final Box box, final int[] parent, final int end, final Direction out)
    {
        final List<Integer> path = new ArrayList<>();
        for (int c = end; c >= 0; c = parent[c])
        {
            path.add(c);
        }
        Collections.reverse(path);
        int last = -1;
        for (int i = 0; i < path.size(); i++)
        {
            if (box.roofed(path.get(i)))
            {
                last = i;
            }
        }
        if (last < 0)
        {
            final Direction facing = hutFacing(box.grid);
            return facing == null ? null : new Result(facing, box.grid.hut(), Rule.FACADE);
        }
        final int a = path.get(last);
        final BlockPos cell = box.pos(a);
        for (int i = last + 1; i < path.size(); i++)
        {
            final BlockPos b = box.pos(path.get(i));
            if (b.getX() != cell.getX() || b.getZ() != cell.getZ())
            {
                for (final Direction side : SIDES)
                {
                    if (side.getStepX() == b.getX() - cell.getX() && side.getStepZ() == b.getZ() - cell.getZ())
                    {
                        return new Result(side, cell, Rule.PASSAGE);
                    }
                }
            }
        }
        return new Result(out, cell, Rule.PASSAGE);
    }

    /** The grid with what the rules ask of each cell. */
    private static final class Box
    {
        final BlockGrid grid;
        final int sx;
        final int sy;
        final int sz;
        /** Highest non-empty block of each column, -1 for none; MIN_VALUE until read. */
        private final int[] top;
        /** Whether a body may step over a fence. */
        boolean enjambe;

        Box(final BlockGrid grid)
        {
            this.grid = grid;
            this.sx = grid.sizeX();
            this.sy = grid.sizeY();
            this.sz = grid.sizeZ();
            this.top = new int[sx * sz];
            Arrays.fill(top, Integer.MIN_VALUE);
        }

        boolean inside(final int x, final int y, final int z)
        {
            return x >= 0 && x < sx && y >= 0 && y < sy && z >= 0 && z < sz;
        }

        int index(final int x, final int y, final int z)
        {
            return (y * sz + z) * sx + x;
        }

        BlockPos pos(final int i)
        {
            return new BlockPos(i % sx, i / (sx * sz), (i / sx) % sz);
        }

        boolean empty(final int x, final int y, final int z)
        {
            return !inside(x, y, z) || EMPTY.contains(grid.name(x, y, z));
        }

        boolean passable(final int x, final int y, final int z)
        {
            if (!inside(x, y, z))
            {
                return true;
            }
            final String name = grid.name(x, y, z);
            if (EMPTY.contains(name))
            {
                return true;
            }
            if (name.endsWith("_trapdoor"))
            {
                return "true".equals(grid.property(x, y, z, "open"));
            }
            for (final String word : FREE)
            {
                if (name.contains(word))
                {
                    return true;
                }
            }
            return false;
        }

        boolean walkable(final int x, final int y, final int z)
        {
            return passable(x, y, z) && passable(x, y + 1, z);
        }

        boolean climbable(final int x, final int y, final int z)
        {
            if (!inside(x, y, z))
            {
                return false;
            }
            final String name = grid.name(x, y, z);
            return name.contains("ladder") || name.contains("scaffolding") || name.endsWith("vine") || name.endsWith("vines");
        }

        /** Something at height y or above in the column. */
        boolean covered(final int x, final int y, final int z)
        {
            if (x < 0 || x >= sx || z < 0 || z >= sz)
            {
                return false;
            }
            final int column = z * sx + x;
            if (top[column] == Integer.MIN_VALUE)
            {
                int found = -1;
                for (int h = sy - 1; h >= 0; h--)
                {
                    if (!EMPTY.contains(grid.name(x, h, z)))
                    {
                        found = h;
                        break;
                    }
                }
                top[column] = found;
            }
            return top[column] >= y;
        }

        /** A body standing at y has something over its head. */
        boolean roofed(final int x, final int y, final int z)
        {
            return covered(x, y + 2, z);
        }

        boolean roofed(final int i)
        {
            final BlockPos p = pos(i);
            return roofed(p.getX(), p.getY(), p.getZ());
        }

        /** Straight from a door: every cell walkable, or with nothing over a body's head. */
        boolean ray(final int x, final int y, final int z, final Direction d)
        {
            for (int cx = x + d.getStepX(), cz = z + d.getStepZ(); cx >= 0 && cx < sx && cz >= 0 && cz < sz; cx += d.getStepX(), cz += d.getStepZ())
            {
                if (!walkable(cx, y, cz) && covered(cx, y + 2, cz))
                {
                    return false;
                }
            }
            return true;
        }

        /** A fence or a low wall: nobody steps over it. */
        boolean fence(final int x, final int y, final int z)
        {
            if (!inside(x, y, z))
            {
                return false;
            }
            final String name = grid.name(x, y, z);
            return name.endsWith("_fence") || name.endsWith("_wall");
        }

        /** A fence stands straight ahead of the door, before the edge of the box. */
        boolean fenced(final Result door)
        {
            final Direction d = door.side();
            final BlockPos c = door.cell();
            for (int x = c.getX() + d.getStepX(), z = c.getZ() + d.getStepZ(); x >= 0 && x < sx && z >= 0 && z < sz; x += d.getStepX(), z += d.getStepZ())
            {
                if (fence(x, c.getY(), z) || fence(x, c.getY() - 1, z))
                {
                    return true;
                }
            }
            return false;
        }

        /** Where a body standing at x, y, z ends up stepping into column nx, nz: one block up, level, or dropping; -1 if it cannot. */
        int move(final int x, final int y, final int z, final int nx, final int nz)
        {
            if (y + 2 < sy && y + 1 < sy - 1 && passable(x, y + 2, z) && !passable(nx, y, nz) && (enjambe || !fence(nx, y, nz)) && walkable(nx, y + 1, nz))
            {
                return index(nx, y + 1, nz);
            }
            if (!walkable(nx, y, nz))
            {
                return -1;
            }
            int ny = y;
            while (ny - 1 >= 0 && passable(nx, ny - 1, nz) && !climbable(nx, ny, nz))
            {
                ny--;
            }
            // Nothing under it down to the bottom of the box: the plan's ground is not in it, stay level
            if (ny == 0 && passable(nx, 0, nz))
            {
                ny = y;
            }
            return index(nx, ny, nz);
        }
    }
}
