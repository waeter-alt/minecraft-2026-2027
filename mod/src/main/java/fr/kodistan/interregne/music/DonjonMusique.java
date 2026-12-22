package fr.kodistan.interregne.music;

import java.util.List;

/**
 * Which dungeon a dimension is, for the music. Pure logic.
 * <p>
 * A dungeon is a dimension of its own: the one its portal leads to ({@code cite_portails.json}, only a dedicated dimension,
 * not a vanilla one). A dimension called {@code interregne:donjon_1} to {@code donjon_3} is that dungeon even before its portal
 * is configured, so the music works while a dungeon is being built.
 */
public final class DonjonMusique
{
    private DonjonMusique()
    {
    }

    /**
     * @param dimension    the dimension the player is in ({@code interregne:donjon_2})
     * @param destinations where each portal leads, dimension ids: first the dungeon 1's, then the 2's, then the 3's; an empty
     *                     string for a portal with no destination yet
     * @return the dungeon, 1 to 3, 0 when it is none
     */
    public static int numero(final String dimension, final List<String> destinations)
    {
        for (int i = 0; i < destinations.size() && i < 3; i++)
        {
            final String d = destinations.get(i);
            if (!d.isEmpty() && !d.startsWith("minecraft:") && d.equals(dimension))
            {
                return i + 1;
            }
        }
        for (int n = 1; n <= 3; n++)
        {
            if (dimension.equals("interregne:donjon_" + n))
            {
                return n;
            }
        }
        return 0;
    }
}
