package fr.kodistan.interregne.cite.eglise;

/**
 * The hands of the city clocks, from the game's day time: 24 000 ticks a day, tick 0 at 6 o'clock. Angles in degrees,
 * clockwise from 12 o'clock, in [0, 360). The renderer passes {@code dayTime + partialTick}: interpolating on time, never
 * between two angles, keeps the minute hand from turning backward when it passes 354° → 0° at each full hour.
 */
public final class Aiguilles
{
    public static final int JOUR = 24_000;

    private Aiguilles()
    {
    }

    /**
     * @return {hour hand, minute hand}
     */
    public static double[] angles(final double dayTime)
    {
        // floorMod: /time set takes values that would make % negative
        final double t = dayTime - JOUR * Math.floor(dayTime / JOUR);
        final double heures = (t / 1000.0 + 6.0) % 12.0;
        final double minutes = (t % 1000.0) * 60.0 / 1000.0;
        return new double[] {norm(heures * 30.0), norm(minutes * 6.0)};
    }

    private static double norm(final double a)
    {
        final double r = a % 360.0;
        return r < 0 ? r + 360.0 : r >= 360.0 ? 0.0 : r;
    }
}
