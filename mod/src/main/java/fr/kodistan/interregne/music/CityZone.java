package fr.kodistan.interregne.music;

/**
 * The imperial city as the music sees it: a square around a centre, on every height, in one dimension.
 * A square rather than a disc because the citadel is laid out as a square ({@code Citadel}), walls included.
 *
 * @param dimension the dimension's id ({@code minecraft:overworld})
 * @param x         centre, in blocks
 * @param z         centre, in blocks
 * @param radius    half the side, in blocks
 */
public record CityZone(String dimension, int x, int z, int radius)
{
    /**
     * How far outside the walls the theme already plays, so it starts before the gate rather than behind it.
     */
    public static final int MARGIN = 6;
    /**
     * Once inside, the player has to walk this far past the edge to be counted outside: stepping over the line
     * does not make the theme fade in and out.
     */
    public static final int HYSTERESIS = 8;

    /**
     * Whether a position is inside, given whether the previous check already was.
     */
    public boolean contains(final String dim, final double px, final double pz, final boolean wasInside)
    {
        if (!dimension.equals(dim))
        {
            return false;
        }
        final double reach = radius + (wasInside ? HYSTERESIS : 0);
        return Math.abs(px - x) <= reach && Math.abs(pz - z) <= reach;
    }
}
