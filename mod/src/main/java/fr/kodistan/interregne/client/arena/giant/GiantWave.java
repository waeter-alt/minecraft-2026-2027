package fr.kodistan.interregne.client.arena.giant;

import fr.kodistan.interregne.arena.giant.GiantNumbers;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;

/**
 * The hammer's block wave, as numbers only (docs/oneshot/arenes-geant-conception.md, 4.5), so JUnit can check it: which
 * ground columns rise, when, and how high. The columns are those of the server's wedge ({@link GiantNumbers#inSlamZone}),
 * and each rises when the server's wave reaches that far ahead ({@link GiantNumbers#forward}), so the wave shows exactly
 * where and when the hammer hits. {@link GiantWaveFx} draws it.
 */
public final class GiantWave
{
    /** How long one column takes to rise and fall back: 0.6 s, long enough for the eye to catch a block in the air. */
    public static final int WAVE_RISE_TICKS = 12;

    /**
     * A ground column of the wave.
     *
     * @param delay ticks after the slam before it starts to rise
     */
    public record Column(int x, int z, double delay)
    {
    }

    private GiantWave()
    {
    }

    /**
     * The columns whose centre is in the hammer's wedge, nearest first.
     *
     * @param originX the giant's feet
     * @param yawDeg  the giant's yaw (Minecraft: 0 looks along +z)
     * @param range   how far the wave goes ({@code ArenaGiant.slamRange()})
     */
    public static List<Column> columns(final double originX, final double originZ, final float yawDeg, final double range)
    {
        final List<Column> columns = new ArrayList<>();
        final int x0 = (int) Math.floor(originX - range);
        final int x1 = (int) Math.floor(originX + range);
        final int z0 = (int) Math.floor(originZ - range);
        final int z1 = (int) Math.floor(originZ + range);
        for (int x = x0; x <= x1; x++)
        {
            for (int z = z0; z <= z1; z++)
            {
                final double dx = x + 0.5 - originX;
                final double dz = z + 0.5 - originZ;
                if (GiantNumbers.inSlamZone(dx, dz, yawDeg, range))
                {
                    columns.add(new Column(x, z, delay(GiantNumbers.forward(dx, dz, yawDeg))));
                }
            }
        }
        columns.sort(Comparator.comparingDouble(Column::delay));
        return columns;
    }

    /** Ticks for the wave to reach this far ahead of the giant's feet. */
    public static double delay(final double distance)
    {
        return distance / GiantNumbers.WAVE_SPEED;
    }

    /** How high a column is lifted {@code elapsed} ticks after the slam: 0 before its delay, a sine arch, 0 after. */
    public static double height(final double elapsed, final double delay, final GiantNumbers.Tier tier)
    {
        final double t = (elapsed - delay) / WAVE_RISE_TICKS;
        if (t <= 0 || t >= 1)
        {
            return 0;
        }
        return Math.sin(Math.PI * t) * GiantNumbers.waveHeight(tier);
    }

    /** Ticks until the last column is back down: after that the wave is over. */
    public static double duration(final List<Column> columns)
    {
        double last = 0;
        for (final Column column : columns)
        {
            last = Math.max(last, column.delay());
        }
        return last + WAVE_RISE_TICKS;
    }
}
