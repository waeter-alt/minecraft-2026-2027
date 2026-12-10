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
