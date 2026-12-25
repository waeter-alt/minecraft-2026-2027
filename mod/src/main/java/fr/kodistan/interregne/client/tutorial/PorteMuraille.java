package fr.kodistan.interregne.client.tutorial;

import fr.kodistan.interregne.walls.WallTrace;
import org.jetbrains.annotations.Nullable;

import java.util.List;

/**
 * The gate the tutorial's arrow leads through when the town's wall stands between the player and his target. Pure:
 * {@code PorteMurailleTest}.
 */
final class PorteMuraille
{
    private PorteMuraille()
    {
    }

    /**
     * @param mur the closed wall's corners
     * @return the gate of the shortest way, or null when both stand on the same side of the wall, or it has no gate
     */
    @Nullable
    static WallTrace.Point porte(final List<WallTrace.Point> mur, final List<WallTrace.Point> portes, final double x, final double z, final double cx,
      final double cz)
    {
        if (mur.size() < 3 || dedans(mur, x, z) == dedans(mur, cx, cz))
        {
            return null;
        }
        WallTrace.Point mieux = null;
        double court = Double.MAX_VALUE;
        for (final WallTrace.Point p : portes)
        {
            final double d = Math.hypot(p.x() + 0.5 - x, p.z() + 0.5 - z) + Math.hypot(p.x() + 0.5 - cx, p.z() + 0.5 - cz);
            if (d < court)
            {
                court = d;
                mieux = p;
            }
        }
        return mieux;
    }

    static boolean dedans(final List<WallTrace.Point> mur, final double x, final double z)
    {
        boolean dedans = false;
        for (int i = 0, j = mur.size() - 1; i < mur.size(); j = i++)
        {
            final double xi = mur.get(i).x() + 0.5;
            final double zi = mur.get(i).z() + 0.5;
            final double xj = mur.get(j).x() + 0.5;
            final double zj = mur.get(j).z() + 0.5;
            if (zi > z != zj > z && x < (xj - xi) * (z - zi) / (zj - zi) + xi)
            {
                dedans = !dedans;
            }
        }
        return dedans;
    }
}
