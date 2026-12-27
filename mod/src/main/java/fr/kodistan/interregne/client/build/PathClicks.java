package fr.kodistan.interregne.client.build;

import fr.kodistan.interregne.routes.HandPath;
import net.minecraft.core.BlockPos;
import org.jetbrains.annotations.Nullable;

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
    private final Historique<Etat> historique = new Historique<>();

    /** The line at one moment, for Ctrl+Z and Ctrl+Y. */
    private record Etat(List<BlockPos> points, boolean open)
    {
    }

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
            historique.noter(etat());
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
        historique.noter(etat());
        points.add(at);
        open = false;
    }

    /**
     * One notch back: the bend just started if there is one, otherwise the last point. The first one, left alone, waits again
     * for its run's end, and goes last (R31). False when there was nothing.
     */
    boolean undo()
    {
        if (points.isEmpty())
        {
            return false;
        }
        historique.noter(etat());
        if (open)
        {
            open = false;
            if (points.size() == 1)
            {
                points.clear();
            }
            return true;
        }
        points.removeLast();
        open = points.size() == 1;
        return true;
    }

    /** The player wipes the whole line: a gesture like another, that Ctrl+Z gives back. */
    void effacer()
    {
        if (!points.isEmpty())
        {
            historique.noter(etat());
            points.clear();
            open = false;
        }
    }

    /** Ctrl+Z: the line as it was before the last gesture. */
    void annuler()
    {
        remettre(historique.annuler(etat()));
    }

    /** Ctrl+Y. */
    void retablir()
    {
        remettre(historique.retablir(etat()));
    }

    boolean annulable()
    {
        return historique.annulable(etat());
    }

    boolean retablissable()
    {
        return historique.retablissable();
    }

    private Etat etat()
    {
        return new Etat(List.copyOf(points), open);
    }

    private void remettre(@Nullable final Etat etat)
    {
        if (etat != null)
        {
            points.clear();
            points.addAll(etat.points());
            open = etat.open();
        }
    }

    /** The line is gone for good (sent, or the tool left): Ctrl+Z must not give it back, it would be paid twice. */
    void clear()
    {
        points.clear();
        open = false;
        historique.vider();
    }

    /** Runs already set down come back as they were (path refused), with nothing to undo. */
    void restore(final List<BlockPos> trace)
    {
        clear();
        points.addAll(trace);
    }

    static boolean same(final BlockPos a, final BlockPos b)
    {
        return a.getX() == b.getX() && a.getZ() == b.getZ();
    }
}
