package fr.kodistan.interregne.routes;

import java.util.Arrays;

/**
 * The way out of a walled town, from its gate to the border: the shortest one between its buildings, leaning toward the
 * other end of the road. The rest of the land stays closed to it. Pure, on a rectangle of columns indexed z * w + x.
 */
final class Couloir
{
    /** Columns opened each side of the way: room for the road, its shoulders and a turn. */
    static final int DEMI = 10;
    /** Half the road: the way only goes where the whole width fits. */
    private static final int PASSAGE = 3;

    private Couloir()
    {
    }

    /**
     * @param libre  the town's columns a road may use (neither its wall nor a building)
     * @param dehors nobody's land
     * @param sx     where the gate's straight approach ends; same for sz
     * @param tx     the other end of the road, in the same coordinates; same for tz
     * @return the columns of the town left open, null when the gate is shut in
     */
    static boolean[] tracer(final int w, final int h, final boolean[] libre, final boolean[] dehors, final int sx, final int sz, final int tx, final int tz)
    {
        final int start = sz * w + sx;
        final int[] from = new int[w * h];
        final int[] steps = new int[w * h];
        final int[] queue = new int[w * h];
        Arrays.fill(from, -1);
        from[start] = start;
        queue[0] = start;
        int tail = 1;
        int best = -1;
        double bestScore = Double.MAX_VALUE;
        for (int head = 0; head < tail; head++)
        {
            final int at = queue[head];
            final int x = at % w;
            final int z = at / w;
            if (dehors[at])
            {
                // Out: a way that wanders off across the open country is no longer the town's business
                final double score = 2.0 * steps[at] + Math.hypot(x - tx, z - tz);
                if (score < bestScore)
                {
                    bestScore = score;
                    best = at;
                }
                continue;
            }
            for (final int[] d : new int[][] {{1, 0}, {-1, 0}, {0, 1}, {0, -1}})
            {
                final int nx = x + d[0];
                final int nz = z + d[1];
                final int next = nz * w + nx;
                if (nx < 0 || nz < 0 || nx >= w || nz >= h || from[next] >= 0 || !passe(w, h, libre, dehors, nx, nz))
                {
                    continue;
                }
                from[next] = at;
                steps[next] = steps[at] + 1;
                queue[tail++] = next;
            }
        }
        if (best < 0)
        {
            return null;
        }
        final boolean[] open = new boolean[w * h];
        for (int at = best; ; at = from[at])
        {
            for (int z = Math.max(0, at / w - DEMI); z <= Math.min(h - 1, at / w + DEMI); z++)
            {
                for (int x = Math.max(0, at % w - DEMI); x <= Math.min(w - 1, at % w + DEMI); x++)
                {
                    open[z * w + x] |= libre[z * w + x];
                }
            }
            if (at == start)
            {
                return open;
            }
        }
    }

    private static boolean passe(final int w, final int h, final boolean[] libre, final boolean[] dehors, final int cx, final int cz)
    {
        for (int z = Math.max(0, cz - PASSAGE); z <= Math.min(h - 1, cz + PASSAGE); z++)
        {
            for (int x = Math.max(0, cx - PASSAGE); x <= Math.min(w - 1, cx + PASSAGE); x++)
            {
                if (!libre[z * w + x] && !dehors[z * w + x])
                {
                    return false;
                }
            }
        }
        return true;
    }
}
