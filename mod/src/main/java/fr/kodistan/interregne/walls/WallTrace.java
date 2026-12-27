package fr.kodistan.interregne.walls;

import javax.annotation.Nullable;
import java.util.ArrayList;
import java.util.List;

/**
 * The points a player places to trace a wall, open or closed. Segments run straight between points; by default each
 * one is pulled north-south or east-west (a diagonal only when clearly meant), since free angles read as jagged stairs
 * and no gate fits on them.
 */
public final class WallTrace
{
    /**
     * A point of the trace, on the block grid.
     */
    public record Point(int x, int z)
    {
        public int distanceSq(final Point other)
        {
            final int dx = x - other.x;
            final int dz = z - other.z;
            return dx * dx + dz * dz;
        }
    }

    private final List<Point> points = new ArrayList<>();
    private boolean closed;
    private boolean finished;
    private int version;

    public List<Point> points()
    {
        return points;
    }

    public boolean closed()
    {
        return closed;
    }

    public boolean isEmpty()
    {
        return points.isEmpty();
    }

    /**
     * Bumped on every change, so callers know when to lay the wall out again.
     */
    public int version()
    {
        return version;
    }

    public void add(final Point point)
    {
        if (done() || (!points.isEmpty() && points.getLast().equals(point)))
        {
            return;
        }
        points.add(point);
        version++;
    }

    public void close()
    {
        if (points.size() >= 3)
        {
            closed = true;
            version++;
        }
    }

    /**
     * Ends an open trace on its last point: no more points follow the mouse.
     */
    public void finish()
    {
        if (points.size() >= 2 && !closed)
        {
            finished = true;
            version++;
        }
    }

    /**
     * No more points can be added: closed into a loop, or ended open on its last tower.
     */
    public boolean done()
    {
        return closed || finished;
    }

    /**
     * Undoes the last action: reopens a closed or ended trace, otherwise removes the last point.
     */
    public void undo()
    {
        if (closed || finished)
        {
            closed = false;
            finished = false;
        }
        else if (!points.isEmpty())
        {
            points.removeLast();
        }
        version++;
    }

    /**
     * Moves one point (a tower dragged elsewhere).
     */
    public void move(final int index, final Point point)
    {
        if (index >= 0 && index < points.size() && !points.get(index).equals(point))
        {
            points.set(index, point);
            version++;
        }
    }

    /**
     * Whether {@link #move} would change the trace: a tower held at another place than its own.
     */
    public boolean bougerait(final int index, @org.jetbrains.annotations.Nullable final Point point)
    {
        return point != null && index >= 0 && index < points.size() && !points.get(index).equals(point);
    }

    /**
     * A new tower on the trace, before the point at this index.
     */
    public void insert(final int index, final Point point)
    {
        points.add(Math.max(0, Math.min(points.size(), index)), point);
        version++;
    }

    /**
     * Takes one tower off, its two neighbours now joined. A trace left with too few towers to stand as it was (two for a
     * finished one, three for a closed one) goes on being drawn.
     */
    public void remove(final int index)
    {
        if (index < 0 || index >= points.size())
        {
            return;
        }
        points.remove(index);
        closed &= points.size() >= 3;
        finished &= points.size() >= 2;
        version++;
    }

    /**
     * The whole trace at one moment, for the planner's undo and its draft.
     */
    public record Etat(List<Point> points, boolean closed, boolean finished)
    {
    }

    public Etat etat()
    {
        return new Etat(List.copyOf(points), closed, finished);
    }

    public void reprendre(final Etat etat)
    {
        points.clear();
        points.addAll(etat.points());
        closed = etat.closed();
        finished = etat.finished();
        version++;
    }

    public void clear()
    {
        points.clear();
        finished = false;
        closed = false;
        version++;
    }

    /**
     * True when the mouse is over the last tower, so that a click ends the trace there: on the tower itself, or where the
     * mouse was when it was put down, since {@link #snap} may have set it some blocks away from the cursor.
     */
    public boolean surDerniereTour(final Point target, @Nullable final Point visee)
    {
        return points.size() >= 2 && (target.distanceSq(points.getLast()) <= 9 || visee != null && target.distanceSq(visee) <= 4);
    }

    /**
     * Past this many degrees from the nearest axis, a stretch is meant as a diagonal: before that it is pulled straight
     * north-south or east-west, where a gate fits and the wall reads clean.
     */
    static final double DIAGONALE = 35;

    /**
     * Where the next point goes when the mouse is over target: pulled onto the north-south or east-west line through the
     * last point, onto the 45° diagonal only when the mouse is far from both axes, and into line with the first point
     * when near it; untouched when free.
     */
    public Point snap(final Point target, final boolean free)
    {
        if (points.isEmpty() || free)
        {
            return target;
        }
        final Point from = points.getLast();
        final Point snapped = snap(from, target);
        // Along its axis the tower stops in line with the first one when it comes near that line: the side that will
        // close the enclosure is then straight too, and takes a gate
        final Point first = points.getFirst();
        if (points.size() >= 2 && snapped.z == from.z && first.x != from.x && Math.abs(snapped.x - first.x) <= AIMANT)
        {
            return new Point(first.x, snapped.z);
        }
        if (points.size() >= 2 && snapped.x == from.x && first.z != from.z && Math.abs(snapped.z - first.z) <= AIMANT)
        {
            return new Point(snapped.x, first.z);
        }
        return snapped;
    }

    static Point snap(final Point from, final Point target)
    {
        final int dx = target.x - from.x;
        final int dz = target.z - from.z;
        if (dx == 0 && dz == 0)
        {
            return target;
        }
        final int ax = Math.abs(dx);
        final int az = Math.abs(dz);
        final double offAxis = Math.toDegrees(Math.atan2(Math.min(ax, az), Math.max(ax, az)));
        if (offAxis < DIAGONALE)
        {
            return ax >= az ? new Point(target.x, from.z) : new Point(from.x, target.z);
        }
        final int steps = (int) Math.round((ax + az) / 2.0);
        return new Point(from.x + Integer.signum(dx) * steps, from.z + Integer.signum(dz) * steps);
    }

    /**
     * How near (in blocks) a dragged tower must come to the line of a neighbour to be pulled onto it.
     */
    static final int AIMANT = 3;

    /**
     * Where the tower at this index goes when dragged over target: pulled into line (same x, or same z) with the tower
     * before or after it when within a few blocks of that line, so a straight stretch stays straight; untouched when free.
     */
    public Point snapMove(final int index, final Point target, final boolean free)
    {
        final int n = points.size();
        if (free || index < 0 || index >= n || n < 2)
        {
            return target;
        }
        int x = target.x;
        int z = target.z;
        int bestX = AIMANT + 1;
        int bestZ = AIMANT + 1;
        for (final int step : new int[] {-1, 1})
        {
            final int other = index + step;
            if (!closed && (other < 0 || other >= n))
            {
                continue;
            }
            final Point neighbour = points.get(Math.floorMod(other, n));
            if (Math.abs(target.x - neighbour.x) < bestX)
            {
                bestX = Math.abs(target.x - neighbour.x);
                x = neighbour.x;
            }
            if (Math.abs(target.z - neighbour.z) < bestZ)
            {
                bestZ = Math.abs(target.z - neighbour.z);
                z = neighbour.z;
            }
        }
        return new Point(x, z);
    }

    /**
     * Brings a point back where a tower fits ({@code fits}: inside the town, with room for the tower): the nearest
     * such cell on the straight line from target back to {@code towards} (the previous tower, or the town hall).
     * Target itself when it fits; null when nothing on the way does.
     */
    @Nullable
    public static Point ramener(final Point target, final Point towards, final java.util.function.Predicate<Point> fits)
    {
        for (final Point cell : line(target, towards))
        {
            if (fits.test(cell))
            {
                return cell;
            }
        }
        return null;
    }

    /**
     * The cells of a straight line from a to b, 4-connected (never a diagonal step) so the wall has no gap a player
     * could slip through. Includes both ends.
     */
    public static List<Point> line(final Point a, final Point b)
    {
        final List<Point> cells = new ArrayList<>();
        int x = a.x;
        int z = a.z;
        final int dx = Math.abs(b.x - a.x);
        final int dz = Math.abs(b.z - a.z);
        final int sx = Integer.signum(b.x - a.x);
        final int sz = Integer.signum(b.z - a.z);
        cells.add(new Point(x, z));
        int ix = 0;
        int iz = 0;
        while (ix < dx || iz < dz)
        {
            // Step along the axis whose next crossing comes first
            if ((0.5 + ix) * dz < (0.5 + iz) * dx)
            {
                x += sx;
                ix++;
            }
            else
            {
                z += sz;
                iz++;
            }
            cells.add(new Point(x, z));
        }
        return cells;
    }

    /** Whether a footprint meets a wall along this trace, in its whole thickness. */
    public static boolean touche(final List<Point> points, final boolean closed, final int minX, final int minZ, final int maxX, final int maxZ)
    {
        final int demi = WallLevels.WIDTH / 2;
        for (int i = 0; i < points.size(); i++)
        {
            if (i + 1 >= points.size() && !(closed && points.size() > 2))
            {
                break;
            }
            for (final Point p : line(points.get(i), points.get((i + 1) % points.size())))
            {
                if (p.x >= minX - demi && p.x <= maxX + demi && p.z >= minZ - demi && p.z <= maxZ + demi)
                {
                    return true;
                }
            }
        }
        return false;
    }

    /**
     * Points as flat x, z pairs, for the network.
     */
    public static List<Integer> flat(final List<Point> points)
    {
        final List<Integer> flat = new ArrayList<>(points.size() * 2);
        for (final Point point : points)
        {
            flat.add(point.x);
            flat.add(point.z);
        }
        return flat;
    }

    public static List<Point> unflat(final List<Integer> flat)
    {
        final List<Point> points = new ArrayList<>(flat.size() / 2);
        for (int i = 0; i + 1 < flat.size(); i += 2)
        {
            points.add(new Point(flat.get(i), flat.get(i + 1)));
        }
        return points;
    }
}
