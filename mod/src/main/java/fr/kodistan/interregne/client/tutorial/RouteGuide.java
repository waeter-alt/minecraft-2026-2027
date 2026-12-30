package fr.kodistan.interregne.client.tutorial;

import fr.kodistan.interregne.walls.WallTrace;
import org.jetbrains.annotations.Nullable;

import java.util.List;

/**
 * The step of a road the tutorial's arrow shows a player who follows it. Pure: {@code RouteGuideTest}.
 */
final class RouteGuide
{
    /** How far ahead along the road. */
    static final int DEVANT = 24;
    /** Farther than this from the road, it is no longer his way. */
    private static final int LOIN = 80;
    /** An end this close to the goal leads there. */
    private static final int BOUT = 160;

    /** Half the wall's thickness, and the player's own. */
    private static final double EPAISSEUR = 4;
    /** A gate this close to the road's end is the one it goes through. */
    private static final int PORTE = 32;

    private RouteGuide()
    {
    }

    /**
     * @param xs the road's cells, from one end to the other
     * @return the cell to walk to, or -1 when the road does not lead to (cx, cz), is too far, or is behind him
     */
    static int etape(final int[] xs, final int[] zs, final double x, final double z, final double cx, final double cz)
    {
        final int n = xs.length;
        if (n < 2)
        {
            return -1;
        }
        final double debut = Math.hypot(xs[0] - cx, zs[0] - cz);
        final double fin = Math.hypot(xs[n - 1] - cx, zs[n - 1] - cz);
        if (Math.min(debut, fin) > BOUT)
        {
            return -1;
        }
        int pres = 0;
        double court = Double.MAX_VALUE;
        for (int i = 0; i < n; i++)
        {
            final double d = Math.hypot(xs[i] - x, zs[i] - z);
            if (d < court)
            {
                court = d;
                pres = i;
            }
        }
        final int etape = fin <= debut ? pres + DEVANT : pres - DEVANT;
        return court > LOIN || etape < 0 || etape >= n ? -1 : etape;
    }

    /**
     * The way home along a road, to the gate it goes through: never a step the wall stands in front of.
     *
     * @param mur the closed wall's corners
     * @return the gate then the point to walk to (the gate itself at the end), or null when the road leads to no gate or he
     * is too far from it
     */
    @Nullable
    static WallTrace.Point[] versLaPorte(final List<WallTrace.Point> mur, final List<WallTrace.Point> portes, final int[] xs, final int[] zs, final double x,
      final double z)
    {
        final int n = xs.length;
        WallTrace.Point porte = null;
        int bout = 0;
        double court = PORTE;
        for (final WallTrace.Point p : n < 2 ? List.<WallTrace.Point>of() : portes)
        {
            for (final int fin : new int[] {0, n - 1})
            {
                final double d = Math.hypot(xs[fin] - p.x(), zs[fin] - p.z());
                if (d <= court)
                {
                    court = d;
                    porte = p;
                    bout = fin;
                }
            }
        }
        int pres = 0;
        double loin = Double.MAX_VALUE;
        for (int i = 0; i < n; i++)
        {
            final double d = Math.hypot(xs[i] - x, zs[i] - z);
            if (d < loin)
            {
                loin = d;
                pres = i;
            }
        }
        if (porte == null || loin > LOIN)
        {
            return null;
        }
        final int pas = bout == 0 ? -1 : 1;
        final int reste = Math.abs(bout - pres);
        // The gate stands in the wall's line: seen up to just before it
        final double d = Math.max(1, Math.hypot(porte.x() - x, porte.z() - z));
        final double avant = Math.max(0, d - 2) / d;
        if (reste < DEVANT && !coupe(mur, x, z, x + (porte.x() - x) * avant, z + (porte.z() - z) * avant, 0))
        {
            return new WallTrace.Point[] {porte, porte};
        }
        int k = Math.min(DEVANT, reste);
        while (k > 1 && coupe(mur, x, z, xs[pres + pas * k], zs[pres + pas * k], EPAISSEUR))
        {
            k--;
        }
        return new WallTrace.Point[] {porte, new WallTrace.Point(xs[pres + pas * k], zs[pres + pas * k])};
    }

    /** Whether the segment crosses the wall, or comes closer to it than {@code marge}. */
    private static boolean coupe(final List<WallTrace.Point> mur, final double ax, final double az, final double bx, final double bz, final double marge)
    {
        for (int i = 0, j = mur.size() - 1; i < mur.size(); j = i++)
        {
            final double px = mur.get(j).x() + 0.5;
            final double pz = mur.get(j).z() + 0.5;
            final double qx = mur.get(i).x() + 0.5;
            final double qz = mur.get(i).z() + 0.5;
            if (cote(px, pz, qx, qz, ax, az) * cote(px, pz, qx, qz, bx, bz) < 0 && cote(ax, az, bx, bz, px, pz) * cote(ax, az, bx, bz, qx, qz) <= 0
                  || Math.min(Math.min(loin(px, pz, qx, qz, ax, az), loin(px, pz, qx, qz, bx, bz)), Math.min(loin(ax, az, bx, bz, px, pz), loin(ax, az, bx, bz, qx, qz))) < marge)
            {
                return true;
            }
        }
        return false;
    }

    private static double cote(final double ax, final double az, final double bx, final double bz, final double x, final double z)
    {
        return Math.signum((bx - ax) * (z - az) - (bz - az) * (x - ax));
    }

    /** From the point to the segment. */
    private static double loin(final double ax, final double az, final double bx, final double bz, final double x, final double z)
    {
        final double dx = bx - ax;
        final double dz = bz - az;
        final double t = dx == 0 && dz == 0 ? 0 : Math.clamp(((x - ax) * dx + (z - az) * dz) / (dx * dx + dz * dz), 0, 1);
        return Math.hypot(ax + dx * t - x, az + dz * t - z);
    }
}
