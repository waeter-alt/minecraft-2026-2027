package fr.kodistan.interregne.cite;

import fr.kodistan.interregne.cite.CiteCirculation.Path;
import fr.kodistan.interregne.cite.CiteCirculation.Zone;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.concurrent.atomic.AtomicLong;

/**
 * The cells decoration leaves free: path bands (stairs and lanes included), drawn squares, bridges, forecourts and
 * landings. A square that only names an element (the fountain, the crescent, the terrace, the avenue) is reserved only
 * under the paths that cross it: the fountain and the stalls stay where they are. Built once per plan
 * ({@link CitePlan#clearance}); empty when the plan has no logical plan.
 */
public final class CiteClearance
{
    /** Same area as the street grid (rues/Rues): the generation bounds. */
    public static final int MIN_X = CiteBounds.MIN_X;
    public static final int MAX_X = CiteBounds.MAX_X;
    public static final int MIN_Z = CiteBounds.MIN_Z;
    public static final int MAX_Z = CiteBounds.MAX_Z;

    /** What reserves a cell, for the tests' messages. Later kinds win over earlier ones. */
    public enum Kind
    {
        NONE, CHEMIN, PLACE, PARVIS, PALIER, PONT
    }

    private static final int W = MAX_X - MIN_X + 1;
    private static final int D = MAX_Z - MIN_Z + 1;

    private final byte[]       grid = new byte[W * D];
    private final AtomicLong   refused = new AtomicLong();
    private final List<String> refusedSamples = Collections.synchronizedList(new ArrayList<>());

    CiteClearance(final CitePlan plan)
    {
        final CiteCirculation c = plan.circulation;
        if (c == null)
        {
            return;
        }
        for (final Path p : c.paths)
        {
            final double[] b = bounds(p.line(), p.width() / 2);
            mark(b, Kind.CHEMIN, p::containsBlock);
        }
        for (final Zone z : c.squares)
        {
            if (z.drawn())
            {
                mark(z, z.id().startsWith("palier_") ? Kind.PALIER : Kind.PLACE);
            }
        }
        for (final Zone z : c.cleared)
        {
            mark(z, Kind.PARVIS);
        }
        for (final Zone z : c.bridges)
        {
            mark(z, Kind.PONT);
        }
    }

    public boolean reserved(final int x, final int z)
    {
        return kind(x, z) != Kind.NONE;
    }

    /** Whether a reserved cell lies within {@code r} blocks (a tree needs room around its trunk). */
    public boolean reservedNear(final int x, final int z, final int r)
    {
        for (int dx = -r; dx <= r; dx++)
        {
            for (int dz = -r; dz <= r; dz++)
            {
                if (dx * dx + dz * dz <= r * r && reserved(x + dx, z + dz))
                {
                    return true;
                }
            }
        }
        return false;
    }

    public Kind kind(final int x, final int z)
    {
        if (x < MIN_X || x > MAX_X || z < MIN_Z || z > MAX_Z)
        {
            return Kind.NONE;
        }
        return Kind.values()[grid[(z - MIN_Z) * W + (x - MIN_X)]];
    }

    /** Counts a block that the decoration net ({@code build/ClearanceCanvas}) kept off a reserved cell. */
    public void refuse(final String structure, final int x, final int y, final int z, final String block)
    {
        refused.incrementAndGet();
        if (refusedSamples.size() < 50)
        {
            refusedSamples.add(structure + " " + block + " at " + x + " " + y + " " + z + " (" + kind(x, z) + ")");
        }
    }

    /** How many blocks the net refused since the plan was loaded: decoration that still decides to build on a path. */
    public long refused()
    {
        return refused.get();
    }

    /** The first refused blocks, for a test's message. */
    public List<String> refusedSamples()
    {
        synchronized (refusedSamples)
        {
            return List.copyOf(refusedSamples);
        }
    }

    private interface Cells
    {
        boolean contains(int x, int z);
    }

    private void mark(final Zone z, final Kind kind)
    {
        if (!z.drawn())
        {
            return;
        }
        final double[] b = z.shape() != null ? z.shape().bounds() : bounds(z.line(), z.width() / 2);
        mark(b, kind, z::containsBlock);
    }

    private void mark(final double[] b, final Kind kind, final Cells cells)
    {
        final int x0 = Math.max(MIN_X, (int) Math.floor(b[0]) - 1);
        final int z0 = Math.max(MIN_Z, (int) Math.floor(b[1]) - 1);
        final int x1 = Math.min(MAX_X, (int) Math.ceil(b[2]) + 1);
        final int z1 = Math.min(MAX_Z, (int) Math.ceil(b[3]) + 1);
        for (int x = x0; x <= x1; x++)
        {
            for (int z = z0; z <= z1; z++)
            {
                if (cells.contains(x, z))
                {
                    final int i = (z - MIN_Z) * W + (x - MIN_X);
                    grid[i] = (byte) Math.max(grid[i], kind.ordinal());
                }
            }
        }
    }

    private static double[] bounds(final double[][] line, final double margin)
    {
        final double[] b = {Double.MAX_VALUE, Double.MAX_VALUE, -Double.MAX_VALUE, -Double.MAX_VALUE};
        for (final double[] p : line)
        {
            b[0] = Math.min(b[0], p[0] - margin);
            b[1] = Math.min(b[1], p[1] - margin);
            b[2] = Math.max(b[2], p[0] + margin);
            b[3] = Math.max(b[3], p[1] + margin);
        }
        return b;
    }
}
