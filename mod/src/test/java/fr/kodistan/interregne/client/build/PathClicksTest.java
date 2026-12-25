package fr.kodistan.interregne.client.build;

import fr.kodistan.interregne.routes.HandPath;
import net.minecraft.core.BlockPos;
import org.junit.jupiter.api.Test;

import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * The path traced two clicks per run (Duncan, 2026-12-22): the line follows the mouse only between the two clicks of a run.
 */
class PathClicksTest
{
    private static BlockPos at(final int x, final int z)
    {
        return new BlockPos(x, 64, z);
    }

    @Test
    void oneRunTakesTwoClicksAndThenNothingFollowsTheMouse()
    {
        final PathClicks clicks = new PathClicks();
        clicks.click(at(0, 0));
        assertTrue(clicks.open(), "après le premier clic, le trait suit la souris");
        assertEquals(0, clicks.runs());
        clicks.click(at(10, 0));
        assertFalse(clicks.open(), "après le second clic, plus rien ne suit la souris");
        assertEquals(1, clicks.runs());
        assertEquals(List.of(at(0, 0), at(10, 0)), clicks.points());
    }

    @Test
    void aBendIsTwoMoreClicksFromTheLastEnd()
    {
        final PathClicks clicks = new PathClicks();
        clicks.click(at(0, 0));
        clicks.click(at(10, 0));
        // The first click of the next run starts it from the last end, wherever it lands
        clicks.click(at(30, 30));
        assertTrue(clicks.open());
        assertEquals(2, clicks.points().size(), "le premier clic d'un virage ne pose pas de point");
        clicks.click(at(10, 12));
        assertFalse(clicks.open());
        assertEquals(List.of(at(0, 0), at(10, 0), at(10, 12)), clicks.points());
        assertEquals(2, clicks.runs());
    }

    @Test
    void aClickOnTheStartItselfDoesNotEndTheRun()
    {
        final PathClicks clicks = new PathClicks();
        clicks.click(at(5, 5));
        clicks.click(new BlockPos(5, 70, 5));
        assertTrue(clicks.open());
        assertEquals(1, clicks.points().size());
    }

    @Test
    void undoTakesBackTheOpenRunThenTheLastRun()
    {
        final PathClicks clicks = new PathClicks();
        clicks.click(at(0, 0));
        clicks.click(at(10, 0));
        clicks.click(at(0, 0));
        clicks.click(at(10, 10));
        clicks.click(at(0, 0));
        assertTrue(clicks.undo(), "annule le segment en cours");
        assertFalse(clicks.open());
        assertEquals(3, clicks.points().size());
        assertTrue(clicks.undo(), "retire le dernier segment posé");
        assertEquals(List.of(at(0, 0), at(10, 0)), clicks.points());
        assertTrue(clicks.undo(), "retire le premier segment : rien ne reste");
        assertTrue(clicks.points().isEmpty());
        assertFalse(clicks.undo());
    }

    @Test
    void undoOfAFirstRunStillOpenLeavesNothing()
    {
        final PathClicks clicks = new PathClicks();
        clicks.click(at(0, 0));
        assertTrue(clicks.undo());
        assertTrue(clicks.points().isEmpty());
        assertFalse(clicks.open());
    }

    @Test
    void noMorePointsThanTheServerTakes()
    {
        final PathClicks clicks = new PathClicks();
        for (int i = 0; i < HandPath.MAX_POINTS + 5; i++)
        {
            clicks.click(at(i * 3, 0));
            clicks.click(at(i * 3 + 3, 0));
        }
        assertEquals(HandPath.MAX_POINTS, clicks.points().size());
    }

    @Test
    void aRefusedPathComesBackAsItWas()
    {
        final PathClicks clicks = new PathClicks();
        clicks.click(at(0, 0));
        clicks.click(at(10, 0));
        final List<BlockPos> envoye = List.copyOf(clicks.points());
        clicks.clear();
        clicks.restore(envoye);
        assertEquals(List.of(at(0, 0), at(10, 0)), clicks.points());
        assertFalse(clicks.open(), "rien ne suit la souris");
        assertTrue(clicks.undo());
    }
}
