package fr.kodistan.interregne.war;

import org.jetbrains.annotations.Nullable;

import java.util.List;

/** Walking round the buildings between a troop and its target, seen from above: boxes are {minX, minZ, maxX, maxZ}. */
final class Contournement
{
    /** How far off a building's corner the troop passes. */
    static final int MARGE = 3;
    /** This close to a corner, it is behind the troop: on to the next one. */
    private static final int ATTEINT = 5;

    private Contournement()
    {
    }

    /** The corner to walk to first, or null when nothing stands on the straight line (or no corner helps). */
    @Nullable
    static int[] etape(final List<int[]> boites, final int x, final int z, final int butX, final int butZ)
    {
        int[] obstacle = null;
        double entree = 2;
        for (final int[] b : boites)
        {
            if (dans(b, butX, butZ) || dans(b, x, z))
            {
                continue;
            }
            final double t = entree(b, x, z, butX, butZ);
            if (t < entree)
            {
                entree = t;
                obstacle = b;
            }
        }
        if (obstacle == null)
        {
            return null;
        }
        int[] best = null;
        double bestLen = Double.MAX_VALUE;
        for (final int cx : new int[] {obstacle[0] - MARGE, obstacle[2] + MARGE})
        {
            for (final int cz : new int[] {obstacle[1] - MARGE, obstacle[3] + MARGE})
            {
                final double aller = Math.hypot(cx - x, cz - z);
                if (aller < ATTEINT || entree(obstacle, x, z, cx, cz) <= 1)
                {
                    continue;
                }
                // The far side of the box still to go round from there counts too
                final double reste = Math.hypot(butX - cx, butZ - cz) + (entree(obstacle, cx, cz, butX, butZ) <= 1 ? 2 * MARGE + obstacle[2] - obstacle[0] : 0);
                if (aller + reste < bestLen)
                {
                    bestLen = aller + reste;
                    best = new int[] {cx, cz};
                }
            }
        }
        return best;
    }

    private static boolean dans(final int[] b, final int x, final int z)
    {
        return x >= b[0] && x <= b[2] && z >= b[1] && z <= b[3];
    }

    /** Where along the segment (0 to 1) it enters the box, or 2 when it misses it. */
    private static double entree(final int[] b, final double x0, final double z0, final double x1, final double z1)
    {
        double min = 0;
        double max = 1;
        for (int axe = 0; axe < 2; axe++)
        {
            final double from = axe == 0 ? x0 : z0;
            final double d = (axe == 0 ? x1 : z1) - from;
            if (Math.abs(d) < 1.0E-6)
            {
                if (from < b[axe] || from > b[axe + 2])
                {
                    return 2;
                }
                continue;
            }
            final double t0 = (b[axe] - from) / d;
            final double t1 = (b[axe + 2] - from) / d;
            min = Math.max(min, Math.min(t0, t1));
            max = Math.min(max, Math.max(t0, t1));
        }
        return min <= max ? min : 2;
    }
}
