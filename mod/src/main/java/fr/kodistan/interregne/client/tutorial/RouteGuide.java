package fr.kodistan.interregne.client.tutorial;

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
}
