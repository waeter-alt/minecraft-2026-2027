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
    void leClicDroitFermeLeVirageCommencePuisRetireChaquePointJusquAuPremier()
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
        assertTrue(clicks.undo(), "retire le dernier point");
        assertEquals(List.of(at(0, 0), at(10, 0)), clicks.points());
        assertFalse(clicks.open());
        assertTrue(clicks.undo(), "retire le deuxième point");
        assertEquals(List.of(at(0, 0)), clicks.points());
        assertTrue(clicks.open(), "le trait suit de nouveau la souris depuis le premier point");
        assertTrue(clicks.undo(), "retire le premier point : rien ne reste");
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

    /** Three runs, each with its two clicks. */
    private static PathClicks troisSegments()
    {
        final PathClicks clicks = new PathClicks();
        clicks.click(at(0, 0));
        clicks.click(at(10, 0));
        clicks.click(at(10, 0));
        clicks.click(at(10, 10));
        clicks.click(at(10, 10));
        clicks.click(at(20, 10));
        return clicks;
    }

    @Test
    void unRetraitSAnnuleEtSeRetablit()
    {
        final PathClicks clicks = troisSegments();
        final List<BlockPos> entier = List.copyOf(clicks.points());
        assertTrue(clicks.undo());
        assertEquals(2, clicks.runs());
        clicks.annuler();
        assertEquals(entier, clicks.points(), "Ctrl+Z rend le segment retiré");
        clicks.retablir();
        assertEquals(2, clicks.runs(), "Ctrl+Y le retire de nouveau");
    }

    @Test
    void troisSegmentsPartentPointParPointEtLeClicDeTropNeFaitRien()
    {
        final PathClicks clicks = troisSegments();
        for (int reste = 3; reste >= 0; reste--)
        {
            assertTrue(clicks.undo());
            assertEquals(reste, clicks.points().size());
        }
        assertFalse(clicks.undo());
        clicks.annuler();
        assertEquals(List.of(at(0, 0)), clicks.points(), "le clic droit de trop n'a rien noté");
        clicks.annuler();
        assertEquals(1, clicks.runs(), "Ctrl+Z rend les points un par un");
    }

    @Test
    void annulerRemonteClicParClic()
    {
        final PathClicks clicks = new PathClicks();
        clicks.click(at(0, 0));
        clicks.click(at(10, 0));
        clicks.annuler();
        assertTrue(clicks.open(), "le segment attend de nouveau sa fin");
        assertEquals(List.of(at(0, 0)), clicks.points());
        clicks.annuler();
        assertTrue(clicks.points().isEmpty());
        assertFalse(clicks.open());
        clicks.annuler();
        assertTrue(clicks.points().isEmpty());
    }

    @Test
    void toutEffacerSAnnule()
    {
        final PathClicks clicks = troisSegments();
        final List<BlockPos> entier = List.copyOf(clicks.points());
        clicks.effacer();
        assertTrue(clicks.points().isEmpty());
        clicks.annuler();
        assertEquals(entier, clicks.points());
    }

    /** Ctrl+Z then Entrée would pay the same path twice. */
    @Test
    void unCheminEnvoyeNeRevientPasParCtrlZ()
    {
        final PathClicks clicks = troisSegments();
        clicks.clear();
        clicks.annuler();
        clicks.retablir();
        assertTrue(clicks.points().isEmpty());
    }

    @Test
    void unCheminRefuseSeRetireAuClicDroitMaisPasParCtrlZ()
    {
        final PathClicks clicks = troisSegments();
        final List<BlockPos> envoye = List.copyOf(clicks.points());
        clicks.clear();
        clicks.restore(envoye);
        clicks.annuler();
        assertEquals(envoye, clicks.points(), "Ctrl+Z ne remonte pas avant l'envoi");
        assertTrue(clicks.undo());
        assertEquals(2, clicks.runs());
    }
}
