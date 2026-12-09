package fr.kodistan.interregne.cite.build;

import java.util.List;

/**
 * Something the generator builds: a building on its plot, a decoration, a plan-wide pass (paving every street…).
 * It draws in {@link Site#canvas()}, in its own frame: facing south, x from 0 to {@link Site#width()} - 1 along its
 * front, z from 0 to {@link Site#depth()} - 1 from its back to its front, Y absolute. It must be deterministic (same
 * site, same seed → same blocks): layers are regenerated and the checks rebuild it.
 */
public interface CiteStructure
{
    void build(Site site);

    /**
     * Whether the checks demand a door opening on the entrance side (false for a fountain, a garden, a pass).
     */
    default boolean needsDoor()
    {
        return true;
    }

    /**
     * Whether the building's way in is an open threshold with no door block (an arcade, a smithy's bay): the checks then
     * want a covered threshold, at least two blocks high, with a free way out toward the street, instead of a door. The
     * plan says the same with "entree_ouverte".
     */
    default boolean entreeOuverte()
    {
        return false;
    }

    /**
     * The real opening around the building's door when it is bigger than the door blocks (a great door whose fixed
     * leaves fill the rest of the bay), centred on the door, its sill on the door's: the sign checks measure from its top
     * and sides. Null: the opening is the door itself.
     */
    default Baie baie()
    {
        return null;
    }

    /** An opening of {@code largeur} blocks along the façade by {@code hauteur} blocks from the sill. */
    record Baie(int largeur, int hauteur)
    {
    }

    /**
     * How many blocks above the ground the "batiments" layer clears on the plot before building (a rebuilt house leaves
     * nothing of the old one behind). 0 leaves the plot alone.
     */
    default int clearHeight()
    {
        return 40;
    }

    /**
     * Stand-alone examples the checks build on flat ground and draw (variants of a parametric house…). Element-bound
     * structures are checked on their real plots anyway.
     */
    default List<Sample> samples()
    {
        return List.of();
    }

    /**
     * A flat plot of this size, built with this seed and drawn as build/cite-shots/&lt;structure&gt;/&lt;name&gt;-*.png.
     */
    record Sample(String name, int width, int depth, long seed)
    {
    }
}
