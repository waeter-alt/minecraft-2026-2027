package fr.kodistan.interregne.client.build;

import fr.kodistan.interregne.routes.HandPath;
import net.minecraft.core.BlockPos;

import java.util.ArrayList;
import java.util.List;

/**
 * The clicks of the path traced by hand, two per straight run: the first starts a run and the line follows the mouse from it,
 * the second sets its end and nothing follows the mouse any more (so « Valider » is clicked in peace). For a bend, two clicks
 * again: the next run starts from the end of the last one, wherever its first click lands, since the server takes one
 * unbroken line of points.
 */
final class PathClicks
{
    private final List<BlockPos> points = new ArrayList<>();
    /** A run is started and waits for its end: the line follows the mouse from the last point. */
    private boolean open;

    List<BlockPos> points()
    {
        return points;
    }

    /** Whether the line to the mouse is drawn. */
    boolean open()
    {
        return open;
    }

    /** The number of runs set down (an open run is not counted). */
    int runs()
    {
        return Math.max(0, points.size() - 1);
    }

    /** One click on this ground block. */
    void click(final BlockPos at)
    {
        if (!open)
        {
            if (points.isEmpty())
            {
                points.add(at);
            }
            // Otherwise the new run starts from the end of the last one
            open = true;
            return;
        }
        if (same(points.getLast(), at) || points.size() >= HandPath.MAX_POINTS)
        {
            return;
        }
        points.add(at);
        open = false;
    }

    /**
     * Takes back the run being traced if there is one, otherwise the last run set down; false when there was nothing.
     */
    boolean undo()
    {
        if (open)
        {
            open = false;
            if (points.size() == 1)
            {
                points.clear();
            }
            return true;
        }
        if (points.isEmpty())
        {
            return false;
        }
        points.removeLast();
        if (points.size() == 1)
        {
            points.clear();
        }
        return true;
    }

    void clear()
    {
        points.clear();
        open = false;
    }

    /** Runs already set down come back as they were. */
    void restore(final List<BlockPos> trace)
    {
        points.clear();
        points.addAll(trace);
        open = false;
    }

    static boolean same(final BlockPos a, final BlockPos b)
    {
        return a.getX() == b.getX() && a.getZ() == b.getZ();
    }
}
