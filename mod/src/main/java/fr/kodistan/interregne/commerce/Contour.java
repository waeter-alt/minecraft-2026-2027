package fr.kodistan.interregne.commerce;

import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Deque;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;

/**
 * Lines of the kingdom map, as pure geometry: the outline of a set of chunks, and a line with fewer points that still
 * looks the same.
 */
public final class Contour
{
    private Contour()
    {
    }

    public static long cle(final int x, final int z)
    {
        return (long) x << 32 | z & 0xFFFFFFFFL;
    }

    public static int x(final long cle)
    {
        return (int) (cle >> 32);
    }

    public static int z(final long cle)
    {
        return (int) cle;
    }

    /**
     * The closed outlines of these chunks, holes included, as block corners {x, z} every {@code pas} blocks; the last point
     * is the first one again.
     */
    public static List<int[][]> bords(final Set<Long> chunks, final int pas)
    {
        // Each side with no neighbour is walked with the inside on its right, so the sides chain into loops
        final Map<Long, Deque<Long>> cotes = new HashMap<>();
        for (final long chunk : chunks)
        {
            final int x = x(chunk);
            final int z = z(chunk);
            cote(cotes, chunks, x, z - 1, x, z, x + 1, z);
            cote(cotes, chunks, x + 1, z, x + 1, z, x + 1, z + 1);
            cote(cotes, chunks, x, z + 1, x + 1, z + 1, x, z + 1);
            cote(cotes, chunks, x - 1, z, x, z + 1, x, z);
        }
        final List<int[][]> bords = new ArrayList<>();
        while (!cotes.isEmpty())
        {
            final long depart = cotes.keySet().iterator().next();
            final List<int[]> points = new ArrayList<>();
            points.add(new int[] {x(depart) * 16, z(depart) * 16});
            long ici = depart;
            do
            {
                final Deque<Long> suites = cotes.get(ici);
                final long suite = suites.poll();
                if (suites.isEmpty())
                {
                    cotes.remove(ici);
                }
                final int dx = x(suite) - x(ici);
                final int dz = z(suite) - z(ici);
                for (int d = pas; d < 16; d += pas)
                {
                    points.add(new int[] {x(ici) * 16 + dx * d, z(ici) * 16 + dz * d});
                }
                points.add(new int[] {x(suite) * 16, z(suite) * 16});
                ici = suite;
            }
            while (ici != depart);
            bords.add(points.toArray(new int[0][]));
        }
        return bords;
    }

    private static void cote(final Map<Long, Deque<Long>> cotes, final Set<Long> chunks, final int voisinX, final int voisinZ, final int ax, final int az, final int bx,
      final int bz)
    {
        if (!chunks.contains(cle(voisinX, voisinZ)))
        {
            cotes.computeIfAbsent(cle(ax, az), k -> new ArrayDeque<>()).add(cle(bx, bz));
        }
    }

    /**
     * The points to keep of a line {x, y, z}, so that no dropped one lies further than {@code ecart} blocks from the line
     * drawn (Douglas-Peucker).
     */
    public static int[][] simplifier(final int[][] points, final double ecart)
    {
        if (points.length < 3)
        {
            return points;
        }
        final boolean[] garde = new boolean[points.length];
        garde[0] = true;
        garde[points.length - 1] = true;
        final Deque<int[]> aVoir = new ArrayDeque<>();
        aVoir.push(new int[] {0, points.length - 1});
        while (!aVoir.isEmpty())
        {
            final int[] part = aVoir.pop();
            double pire = 0;
            int ou = -1;
            for (int i = part[0] + 1; i < part[1]; i++)
            {
                final double d = distance(points[i], points[part[0]], points[part[1]]);
                if (d > pire)
                {
                    pire = d;
                    ou = i;
                }
            }
            if (ou >= 0 && pire > ecart)
            {
                garde[ou] = true;
                aVoir.push(new int[] {part[0], ou});
                aVoir.push(new int[] {ou, part[1]});
            }
        }
        final int[][] reste = new int[points.length][];
        int n = 0;
        for (int i = 0; i < points.length; i++)
        {
            if (garde[i])
            {
                reste[n++] = points[i];
            }
        }
        return Arrays.copyOf(reste, n);
    }

    private static double distance(final int[] p, final int[] a, final int[] b)
    {
        final double dx = b[0] - a[0];
        final double dy = b[1] - a[1];
        final double dz = b[2] - a[2];
        final double longueur = dx * dx + dy * dy + dz * dz;
        final double t = longueur == 0 ? 0 : Math.clamp(((p[0] - a[0]) * dx + (p[1] - a[1]) * dy + (p[2] - a[2]) * dz) / longueur, 0, 1);
        final double ex = p[0] - a[0] - t * dx;
        final double ey = p[1] - a[1] - t * dy;
        final double ez = p[2] - a[2] - t * dz;
        return Math.sqrt(ex * ex + ey * ey + ez * ez);
    }
}
