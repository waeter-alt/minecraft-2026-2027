package fr.kodistan.interregne.cite.palais;

import fr.kodistan.interregne.cite.build.Site;
import fr.kodistan.interregne.cite.build.Spots;
import net.minecraft.core.Direction;

/**
 * The animals and the court of the palace and its gardens, put on a cell where they can stand (see {@link Spots}).
 */
final class Vie
{
    private Vie()
    {
    }

    static void animal(final Site site, final int x, final int y, final int z, final String entity, final String name)
    {
        Spots.animal(site, x, y, z, entity, name);
    }

    static void figurant(final Site site, final int x, final int y, final int z, final Direction facing, final String id, final String tag)
    {
        Spots.figurant(site, x, y, z, facing, id, tag);
    }
}
