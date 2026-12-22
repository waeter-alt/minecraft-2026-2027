package fr.kodistan.interregne.cite.build;

import it.unimi.dsi.fastutil.ints.IntArrayList;
import it.unimi.dsi.fastutil.longs.Long2IntOpenHashMap;
import it.unimi.dsi.fastutil.longs.Long2ObjectOpenHashMap;
import it.unimi.dsi.fastutil.longs.LongArrayFIFOQueue;
import it.unimi.dsi.fastutil.longs.LongOpenHashSet;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.level.EmptyBlockGetter;
import net.minecraft.world.level.block.DoorBlock;
import net.minecraft.world.level.block.SlabBlock;
import net.minecraft.world.level.block.StairBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.DoubleBlockHalf;
import net.minecraft.world.level.block.state.properties.Half;
import net.minecraft.world.level.block.state.properties.SlabType;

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

    /**
     * Roofs are closed and stay over their walls. Three things, each worded where it fails:
     * <ul>
     * <li>no roof block stands more than {@link #MAX_OVERHANG} blocks out from a wall or a floor under it;</li>
     * <li>no rive, the edge of a slope with no roof or a lower roof beside it, shows more than {@link #MAX_RIVE} full blocks
     * of roof under its stair (a gable walled up in tiles, a wing standing out of a lower slope in steps);</li>
     * <li>at a gable end, the wall goes up to just under the roof: no gap between them, no wall through the roof;</li>
     * <li>on a steep slope, the riser between two courses is roof, the gable's plane included.</li>
     * </ul>
     */
    public static List<String> roofsClosed(final MemoryCanvas c)
    {
        final List<String> problems = new ArrayList<>();
        // Per column, the lowest full block that is not roof: what a roof block can stand out from
        final Long2IntOpenHashMap lowestWall = new Long2IntOpenHashMap();
        lowestWall.defaultReturnValue(Integer.MAX_VALUE);
        // Per column, the Y of its roof surfaces
        final Long2ObjectOpenHashMap<IntArrayList> surfaces = new Long2ObjectOpenHashMap<>();
        final Long2ObjectOpenHashMap<IntArrayList> roofed = new Long2ObjectOpenHashMap<>();
        c.forEach((x, y, z, s) -> {
            final long col = column(x, z);
            if (c.isRoof(x, y, z))
            {
                roofed.computeIfAbsent(col, k -> new IntArrayList()).add(y);
                if (surface(s))
                {
                    surfaces.computeIfAbsent(col, k -> new IntArrayList()).add(y);
                }
            }
            else if (full(s) && y < lowestWall.get(col))
            {
                lowestWall.put(col, y);
            }
        });

        int outside = 0;
        for (final long p : c.roofBlocks())
        {
            final int x = BlockPos.getX(p);
            final int y = BlockPos.getY(p);
            final int z = BlockPos.getZ(p);
            if (c.isAir(x, y, z) || supported(lowestWall, x, y, z))
            {
                continue;
            }
            if (outside++ < 3)
            {
                problems.add("roof block at " + x + " " + y + " " + z + " stands more than " + MAX_OVERHANG + " blocks out from any wall");
            }
        }
        if (outside > 3)
        {
            problems.add("… " + outside + " roof blocks out of their walls in all");
        }

        int rives = 0;
        int gables = 0;
        int risers = 0;
        for (final long p : c.roofBlocks())
        {
            final int x = BlockPos.getX(p);
            final int t = BlockPos.getY(p);
            final int z = BlockPos.getZ(p);
            final BlockState s = c.get(x, t, z);
            if (!(s.getBlock() instanceof StairBlock) || s.getValue(StairBlock.HALF) != Half.BOTTOM)
            {
                continue;
            }
            final Direction f = s.getValue(StairBlock.FACING);
            // On a steep slope the riser above the course below shows its face: a wall block there, where the rows
            // beside have their tiles, is a square of plaster in the roof. Air is an eave over a lower roof, not a riser
            for (int y = t - 1; y >= t - 4; y--)
            {
                if (!sameSlope(c, x - f.getStepX(), y, z - f.getStepZ(), f))
                {
                    continue;
                }
                for (int r = y + 1; r < t; r++)
                {
                    final BlockState riser = c.get(x, r, z);
                    if (riser.isAir() || c.isRoof(x, r, z) || underside(riser))
                    {
                        continue;
                    }
                    boolean square = false;
                    for (final Direction side : new Direction[] {f.getClockWise(), f.getCounterClockWise()})
                    {
                        final int bx = x + side.getStepX();
                        final int bz = z + side.getStepZ();
                        square |= c.isRoofFill(bx, r, bz) && c.get(bx, r, bz).getBlock() != riser.getBlock();
                    }
                    if (square && risers++ < 3)
                    {
                        problems.add("riser at " + x + " " + r + " " + z + " is " + riser.getBlock() + ", not roof");
                    }
                }
                break;
            }
            for (final Direction side : new Direction[] {f.getClockWise(), f.getCounterClockWise()})
            {
                final long beside = column(x + side.getStepX(), z + side.getStepZ());
                // The roof beside: its highest block near this one, a chimney through it included
                final int hn = highest(roofed.get(beside), t);
                if (hn != Integer.MIN_VALUE && hn >= t)
                {
                    continue;
                }
                int full = 0;
                for (int y = t - 1; y > hn && c.isRoofFill(x, y, z); y--)
                {
                    full++;
                }
                if (full > MAX_RIVE && rives++ < 3)
                {
                    problems.add("rive at " + x + " " + t + " " + z + " shows " + full + " full blocks of roof toward " + side + " (at most " + MAX_RIVE + ")");
                }
                // An eave course (nothing below it on its slope) has no gable: its corner is not a rive
                if (nearest(roofed.get(beside), t) != Integer.MIN_VALUE || nearest(roofed.get(column(x - f.getStepX(), z - f.getStepZ())), t) == Integer.MIN_VALUE)
                {
                    continue;
                }
                // The edge of the roof: the gable wall is this column (no overhang) or the one inside it
                final int ix = x - side.getStepX();
                final int iz = z - side.getStepZ();
                final int ti = nearest(surfaces.get(column(ix, iz)), t);
                final String gable = gableProblem(c, x, t, z, ti == Integer.MIN_VALUE ? null : new int[] {ix, ti, iz});
                if (gable != null && gables++ < 3)
                {
                    problems.add(gable);
                }
            }
        }
        if (rives > 3)
        {
            problems.add("… " + rives + " rives too thick in all");
        }
        if (gables > 3)
        {
            problems.add("… " + gables + " gables not closed in all");
        }
        if (risers > 3)
        {
            problems.add("… " + risers + " risers not roof in all");
        }
        return problems;
    }

    /**
     * How far a roof may stand out from the walls under it: the overhang of every roof is one block, with one to spare.
     */
    private static final int MAX_OVERHANG = 2;

    /**
     * A rive is a stair and its riser: one or two full blocks under the stair on a steep roof, never a wall of tiles.
     */
    private static final int MAX_RIVE = 2;

    private static long column(final int x, final int z)
    {
        return ((long) x << 32) | (z & 0xFFFFFFFFL);
    }

    private static boolean surface(final BlockState s)
    {
        return (s.getBlock() instanceof StairBlock && s.getValue(StairBlock.HALF) == Half.BOTTOM)
                 || (s.getBlock() instanceof SlabBlock && s.getValue(SlabBlock.TYPE) == SlabType.BOTTOM);
    }

    private static boolean full(final BlockState s)
    {
        return !s.isAir() && s.isCollisionShapeFullBlock(EmptyBlockGetter.INSTANCE, BlockPos.ZERO);
    }

    private static boolean supported(final Long2IntOpenHashMap lowestWall, final int x, final int y, final int z)
    {
        for (int dx = -MAX_OVERHANG; dx <= MAX_OVERHANG; dx++)
        {
            for (int dz = -MAX_OVERHANG; dz <= MAX_OVERHANG; dz++)
            {
                if (lowestWall.get(column(x + dx, z + dz)) < y)
                {
                    return true;
                }
            }
        }
        return false;
    }

    /**
     * The highest Y in this column within the height of one roof around {@code t}; Integer.MIN_VALUE when none.
     */
    private static int highest(final IntArrayList ys, final int t)
    {
        int best = Integer.MIN_VALUE;
        if (ys != null)
        {
            for (int i = 0; i < ys.size(); i++)
            {
                final int y = ys.getInt(i);
                if (Math.abs(y - t) <= 16)
                {
                    best = Math.max(best, y);
                }
            }
        }
        return best;
    }

    /**
     * The Y in this column closest to {@code t}, within the height of one roof; Integer.MIN_VALUE when none.
     */
    private static int nearest(final IntArrayList ys, final int t)
    {
        if (ys == null)
        {
            return Integer.MIN_VALUE;
        }
        int best = Integer.MIN_VALUE;
        for (int i = 0; i < ys.size(); i++)
        {
            final int y = ys.getInt(i);
            if (Math.abs(y - t) <= 16 && (best == Integer.MIN_VALUE || Math.abs(y - t) < Math.abs(best - t)))
            {
                best = y;
            }
        }
        return best;
    }

    /**
     * At the edge (x, t, z) of a roof, with {@code inner} the column just inside it: the gable wall reaches the underside
     * of the roof in one of them, and rises through it in neither. Null when fine.
     */
    private static String gableProblem(final MemoryCanvas c, final int x, final int t, final int z, final int[] inner)
    {
        final int[][] columns = inner == null ? new int[][] {{x, t, z}} : new int[][] {{x, t, z}, inner};
        for (final int[] col : columns)
        {
            final BlockState above = c.get(col[0], col[1] + 1, col[2]);
            if (full(above) && !c.isRoof(col[0], col[1] + 1, col[2]))
            {
                return "gable wall rises through the roof at " + col[0] + " " + (col[1] + 1) + " " + col[2];
            }
        }
        final int[] under = new int[columns.length];
        for (int n = 0; n < columns.length; n++)
        {
            final int[] col = columns[n];
            int y = col[1] - 1;
            while (y > col[1] - 16 && (c.isRoof(col[0], y, col[2]) || underside(c.get(col[0], y, col[2]))))
            {
                y--;
            }
            if (!c.isAir(col[0], y, col[2]))
            {
                // The wall touches the roof here
                return null;
            }
            under[n] = y;
        }
        if (inner == null)
        {
            return null;
        }
        // A wall up to three blocks under the roof is a gable left short; further down, an open shed on its posts
        for (int y = under[1] - 1; y >= under[1] - 3; y--)
        {
            final BlockState s = c.get(inner[0], y, inner[2]);
            if (full(s) && !c.isRoof(inner[0], y, inner[2]))
            {
                return "gable wall at " + inner[0] + " " + inner[2] + " stops at Y" + y + ", " + (inner[1] - y - 1) + " blocks under its roof";
            }
        }
        return null;
    }

    private static boolean underside(final BlockState s)
    {
        return (s.getBlock() instanceof StairBlock && s.getValue(StairBlock.HALF) == Half.TOP) || (s.getBlock() instanceof SlabBlock
                                                                                                   && s.getValue(SlabBlock.TYPE) == SlabType.TOP);
    }

    private static boolean sameSlope(final MemoryCanvas c, final int x, final int y, final int z, final Direction f)
    {
        final BlockState s = c.get(x, y, z);
        return c.isRoof(x, y, z) && s.getBlock() instanceof StairBlock && s.getValue(StairBlock.HALF) == Half.BOTTOM && s.getValue(StairBlock.FACING) == f;
    }

    /**
     * Blocks that may float by design, each with its reason (conception B2b §7): nothing else is exempted.
     * <ul>
     *   <li>{@code cristal_flottant}: the mage's tower crystals float on purpose (concept 8);</li>
     *   <li>{@code foyer_effets}: an invisible particle source with no collision, counted as air everywhere.</li>
     * </ul>
     */
    private static final java.util.Set<String> MAY_FLOAT = java.util.Set.of("cristal_flottant", "foyer_effets");

    /** Whether the checks take this block for air: an invisible particle source ({@code foyer_effets}). */
    public static boolean countsAsAir(final BlockState s)
    {
        return s.isAir() || "foyer_effets".equals(blockId(s));
    }

    static String blockId(final BlockState s)
    {
        return net.minecraft.core.registries.BuiltInRegistries.BLOCK.getKey(s.getBlock()).getPath();
    }

    /**
     * No block floats: each touches, through other blocks, one standing on the ground. The blocks of {@link #MAY_FLOAT}
     * are left out: they neither float nor hold anything up. The cells of one giant piece ({@link Geant}) hold together
     * as a single block: a tile anchored in an empty corner of its piece touches none of the others, yet is part of it.
     */
    public static List<String> nothingFloats(final MemoryCanvas c, final IntBinaryOperator ground)
    {
        final LongOpenHashSet solid = new LongOpenHashSet();
        final LongArrayFIFOQueue queue = new LongArrayFIFOQueue();
        final LongOpenHashSet reached = new LongOpenHashSet();
        final Long2ObjectOpenHashMap<long[]> pieces = new Long2ObjectOpenHashMap<>();
        c.forEach((x, y, z, s) -> {
            if (!s.isAir() && !MAY_FLOAT.contains(blockId(s)))
            {
                final long p = BlockPos.asLong(x, y, z);
                solid.add(p);
                if (y <= ground.applyAsInt(x, z) + 1)
                {
                    reached.add(p);
                    queue.enqueue(p);
                }
                if (s.getBlock() instanceof fr.kodistan.interregne.cite.kit.GeantBlock g)
                {
                    final Geant.Pose pose = Geant.poseOf(Geant.piece(g.piece()), new BlockPos(x, y, z), s.getValue(fr.kodistan.interregne.cite.kit.GeantBlock.PART),
                      s.getValue(fr.kodistan.interregne.cite.kit.GeantBlock.FACING));
                    final long[] cells = pose.cellules().stream().mapToLong(m -> pose.monde(m).asLong()).toArray();
                    for (final long w : cells)
                    {
                        pieces.put(w, cells);
                    }
                }
            }
        });
        while (!queue.isEmpty())
        {
            final long p = queue.dequeueLong();
            final long[] piece = pieces.get(p);
            if (piece != null)
            {
                for (final long w : piece)
                {
                    if (solid.contains(w) && reached.add(w))
                    {
                        queue.enqueue(w);
                    }
                }
            }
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

    /**
     * The way in of a building: a door opening toward {@code entrance} ({@link #doorOnEntrance}), or, for a building whose
     * way in is an open threshold ({@link CiteStructure#entreeOuverte()}), {@link #openEntrance}.
     */
    public static List<String> entrance(final MemoryCanvas c, final CiteStructure structure, final Direction entrance, final Site.Area area,
      final IntBinaryOperator ground)
    {
        return structure.entreeOuverte() ? openEntrance(c, entrance, area, ground) : doorOnEntrance(c, entrance, area, ground);
    }

    /**
     * An open threshold toward {@code entrance}: a cell with two free blocks above its floor, covered (something drawn
     * within six blocks over the head), room to stand behind it, and a walkable way out in front until past the plot, as
     * for a door. No door block needed.
     */
    public static List<String> openEntrance(final MemoryCanvas c, final Direction entrance, final Site.Area area, final IntBinaryOperator ground)
    {
        final List<long[]> sills = new ArrayList<>();
        c.forEach((x, y, z, s) -> {
            final int feet = y + 1;
            if (!standing(c, x, y, z, ground) || !area.contains(x, z) || !passable(c, x, feet, z, ground) || !passable(c, x, feet + 1, z, ground))
            {
                return;
            }
            for (int h = 2; h <= 7; h++)
            {
                if (c.drawn(x, feet + h, z) && !c.get(x, feet + h, z).isAir())
                {
                    sills.add(new long[] {x, feet, z});
                    return;
                }
            }
        });
        for (final long[] sill : sills)
        {
            if (walkOut(c, (int) sill[0], (int) sill[1], (int) sill[2], entrance, area, ground))
            {
                return List.of();
            }
        }
        return List.of("open entrance: no covered threshold two blocks high with a free way out toward " + entrance + " (" + sills.size() + " covered cells)");
    }

    /**
     * The side of its cell a door's closed leaf lies on, read on the game's own shape for the closed door (the lesson of
     * the roofs: calibrate on the game, never on one's own convention). A door opens away from this side.
     */
    public static Direction closedSide(final BlockState door)
    {
        return thinSide(door.setValue(DoorBlock.OPEN, false));
    }

    /** The side of its cell the hinge of a door is on: where the open leaf lies, read on the game's shape for the open door. */
    public static Direction hingeSide(final BlockState door)
    {
        return thinSide(door.setValue(DoorBlock.OPEN, true));
    }

    private static Direction thinSide(final BlockState s)
    {
        final net.minecraft.world.phys.AABB b = s.getShape(EmptyBlockGetter.INSTANCE, BlockPos.ZERO).bounds();
        if (b.maxZ - b.minZ < 0.5)
        {
            return b.minZ > 0.5 ? Direction.SOUTH : Direction.NORTH;
        }
        return b.minX > 0.5 ? Direction.EAST : Direction.WEST;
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
