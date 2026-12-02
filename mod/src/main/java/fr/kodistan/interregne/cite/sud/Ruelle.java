package fr.kodistan.interregne.cite.sud;

import fr.kodistan.interregne.cite.build.CiteStructure;
import fr.kodistan.interregne.cite.build.Site;

import java.util.List;

/**
 * The narrow gap between two buildings turned into a lane: paved with a gutter, pots and barrels along the walls, a
 * covered gallery bridging the walls on two posts, a lantern under it, a cat. Runs along the plot's depth.
 */
public final class Ruelle implements CiteStructure
{
    public static final String ID = "sud_ruelle";

    @Override
    public boolean needsDoor()
    {
        return false;
    }

    @Override
    public int clearHeight()
    {
        return 12;
    }

    @Override
    public List<Sample> samples()
    {
        return List.of(new Sample("ruelle", 5, 16, 3));
    }

    @Override
    public void build(final Site site)
    {
        Rangee.lane(site, 0, site.width() - 1, 0);
    }
}
