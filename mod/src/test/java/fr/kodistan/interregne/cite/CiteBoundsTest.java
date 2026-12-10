package fr.kodistan.interregne.cite;

import fr.kodistan.interregne.cite.CitePlan.Area;
import fr.kodistan.interregne.cite.CitePlan.Element;
import fr.kodistan.interregne.cite.CitePlan.Line;
import org.junit.jupiter.api.Test;

import java.util.ArrayList;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * The generation bounds come from plan.json and hold the whole plan: the countryside is never cut at the edge, and the
 * walls stay out of the last FADE blocks, where the relief slopes back to the world's own ground.
 */
class CiteBoundsTest
{
    private final CitePlan plan = CitePlan.load();

    @Test
    void boundsAreThePlans()
    {
        assertNotNull(plan.bounds, "plan.json has no \"bornes\": run mod/tools/cite_imperiale/reduire_plan.py (CiteBounds falls back to its default meanwhile)");
        assertArrayEquals(plan.bounds, new int[] {CiteBounds.MIN_X, CiteBounds.MAX_X, CiteBounds.MIN_Z, CiteBounds.MAX_Z});
        assertArrayEquals(plan.bounds, new int[] {CiteClearance.MIN_X, CiteClearance.MAX_X, CiteClearance.MIN_Z, CiteClearance.MAX_Z});
    }

    @Test
    void countrysideIsInsideTheBounds()
    {
        final List<String> out = new ArrayList<>();
        for (final Area a : plan.terrain)
        {
            check(out, "terrain " + a.name(), new CitePlan.Shape("poly", null, a.poly()).bounds());
        }
        for (final Line r : plan.roads)
        {
            check(out, "route " + r.name(), new CitePlan.Shape("poly", null, r.points()).bounds());
        }
        for (final Element e : plan.elements)
        {
            check(out, e.id(), e.shape().bounds());
        }
        assertTrue(out.isEmpty(), "outside the generation bounds:\n  " + String.join("\n  ", out));
    }

    @Test
    void wallsAreClearOfTheFade()
    {
        for (final double[] p : plan.hexagon)
        {
            final double e = Math.min(Math.min(p[0] - CiteBounds.MIN_X, CiteBounds.MAX_X - p[0]), Math.min(p[1] - CiteBounds.MIN_Z, CiteBounds.MAX_Z - p[1]));
            assertTrue(e >= CiteBounds.FADE, "wall corner (" + p[0] + ", " + p[1] + ") is " + e + " blocks from the edge, inside the fade of " + CiteBounds.FADE);
        }
    }

    private static void check(final List<String> out, final String what, final double[] b)
    {
        if (b[0] < CiteBounds.MIN_X || b[2] > CiteBounds.MAX_X || b[1] < CiteBounds.MIN_Z || b[3] > CiteBounds.MAX_Z)
        {
            out.add(what + " [" + b[0] + ", " + b[1] + ", " + b[2] + ", " + b[3] + "]");
        }
    }
}
