package fr.kodistan.interregne.routes;

import fr.kodistan.interregne.walls.Terrain;

import java.util.ArrayList;
import java.util.List;

/**
 * A path a player traces by hand inside their colony: a few points on the ground, joined by straight runs. The client
 * draws it and quotes its price with this class; the server runs the very same analysis on the points it receives, so the
 * preview and the verdict cannot disagree. Pure geometry and terrain reading: no side effects.
 */
public final class HandPath
{
    public static final int MAX_POINTS = 32;
    /** Longest centre line, in blocks: a path is a street, not a trade road. */
    public static final int MAX_LENGTH = 320;
    /** Blocks laid each side of the centre line: the path is three wide. */
    public static final int HALF_WIDTH = 1;
    /** The most the ground may rise or fall between two neighbouring cells of the line: one step a player walks up. */
    private static final int MAX_STEP = 1;

    /**
     * What is wrong with a cell of the centre line, worst first.
     */
    public enum Status
    {
        OK,
        /** The ground is not known (chunk not loaded). */
        UNLOADED,
        /** The cell is outside the colony. */
        OUTSIDE,
        /** A building or a block a player set stands there. */
        BLOCKED,
        /** The ground is water: a path does not make a bridge. */
        WATER,
        /** The ground changes by more than a step from the previous cell. */
        STEEP
    }

    /** One cell of the centre line, with the height of the ground it lies on. */
    public record Cell(int x, int z, int ground, Status status)
    {
    }

    /**
     * The analysed trace.
     *
     * @param cells the centre line, from the first point to the last
     * @param bad   how many cells are not {@link Status#OK}
     */
    public record Plan(List<Cell> cells, int bad)
    {
        public int length()
        {
            return cells.size();
        }

        public boolean valid()
        {
            return bad == 0 && cells.size() >= 2;
        }
    }

    /** Reads the ground at a column. */
    @FunctionalInterface
    public interface Ground
    {
        Terrain.Probe at(int x, int z);
    }

    /** Whether a column belongs to the colony. */
    @FunctionalInterface
    public interface Claim
    {
        boolean covers(int x, int z);
    }

    private HandPath()
    {
    }

    /**
     * The cells under the straight runs between the points, in order, each once (8-connected: a run may step diagonally).
     * {@code points} are x, z pairs.
     */
    public static List<int[]> line(final List<int[]> points)
    {
        final List<int[]> out = new ArrayList<>();
        for (int i = 0; i < points.size(); i++)
        {
            final int[] to = points.get(i);
            if (i == 0)
            {
                out.add(new int[] {to[0], to[1]});
                continue;
            }
            final int[] from = points.get(i - 1);
            final int dx = Math.abs(to[0] - from[0]);
            final int dz = Math.abs(to[1] - from[1]);
            final int sx = Integer.compare(to[0], from[0]);
            final int sz = Integer.compare(to[1], from[1]);
            int err = dx - dz;
            int x = from[0];
            int z = from[1];
            while (x != to[0] || z != to[1])
            {
                final int e2 = 2 * err;
                if (e2 > -dz)
                {
                    err -= dz;
                    x += sx;
                }
                if (e2 < dx)
                {
                    err += dx;
                    z += sz;
                }
                if (out.getLast()[0] != x || out.getLast()[1] != z)
                {
                    out.add(new int[] {x, z});
                }
                if (out.size() > MAX_LENGTH + 1)
                {
                    return out;
                }
            }
        }
        return out;
    }

    /**
     * Reads the ground under the line and says what is wrong with each cell.
     */
    public static Plan analyse(final List<int[]> points, final Ground ground, final Claim claim)
    {
        final List<int[]> line = line(points);
        final List<Cell> cells = new ArrayList<>(line.size());
        int bad = 0;
        int previous = Integer.MIN_VALUE;
        for (final int[] at : line)
        {
            final Terrain.Probe probe = ground.at(at[0], at[1]);
            final Status status;
            if (!probe.loaded())
            {
                status = Status.UNLOADED;
            }
            else if (!claim.covers(at[0], at[1]))
            {
                status = Status.OUTSIDE;
            }
            else if (probe.water())
            {
                status = Status.WATER;
            }
            else if (probe.blocked())
            {
                status = Status.BLOCKED;
            }
            else if (previous != Integer.MIN_VALUE && Math.abs(probe.ground() - previous) > MAX_STEP)
            {
                status = Status.STEEP;
            }
            else
            {
                status = Status.OK;
            }
            if (status != Status.OK)
            {
                bad++;
            }
            if (probe.loaded())
            {
                previous = probe.ground();
            }
            cells.add(new Cell(at[0], at[1], probe.ground(), status));
        }
        return new Plan(cells, bad);
    }

    /**
     * What the player is told about a plan that cannot be built, or null when it can.
     */
    public static String refusal(final Plan plan)
    {
        if (plan.length() < 2)
        {
            return "Un chemin a besoin d'au moins deux points.";
        }
        if (plan.length() > MAX_LENGTH)
        {
            return "Chemin trop long : " + MAX_LENGTH + " blocs au plus.";
        }
        int unloaded = 0;
        int outside = 0;
        int blocked = 0;
        int water = 0;
        int steep = 0;
        for (final Cell cell : plan.cells())
        {
            switch (cell.status())
            {
                case UNLOADED -> unloaded++;
                case OUTSIDE -> outside++;
                case BLOCKED -> blocked++;
                case WATER -> water++;
                case STEEP -> steep++;
                default ->
                {
                }
            }
        }
        if (unloaded > 0)
        {
            return "Le terrain n'est pas chargé sur tout le chemin : rapproche-toi.";
        }
        if (outside > 0)
        {
            return "Le chemin sort de la colonie.";
        }
        if (blocked > 0)
        {
            return "Le chemin touche un bâtiment ou un bloc posé.";
        }
        if (water > 0)
        {
            return "Le chemin passe sur l'eau : un chemin ne fait pas pont.";
        }
        if (steep > 0)
        {
            return "Le chemin est trop raide : une marche d'un bloc au plus entre deux cases.";
        }
        return null;
    }

    /**
     * Seconds the works take: ten, plus a little per block, at most a minute.
     */
    public static int seconds(final int length)
    {
        return Math.min(60, 10 + length / 6);
    }
}
