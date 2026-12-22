package fr.kodistan.interregne.cite.jeux;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** The kept values of the range (fee, prime, targets) and the announcement subtitle that must fit a small screen. */
class ArcheryValeursTest
{
    @Test
    void keptValuesStayAsDecided()
    {
        assertEquals(25, ArcheryGame.FEE);
        assertEquals(20, ArcheryScores.PRIME_PER_POINT);
        assertEquals(100, ArcheryScores.PRIME_MAX);
        assertEquals(5, ArcheryRange.TargetKind.BASCULE.value());
        assertEquals(7, ArcheryRange.TargetKind.GLISSE.value());
        assertEquals(10, ArcheryRange.TargetKind.GLISSE_BASCULE.value());
    }

    @Test
    void subtitleSaysTheValuesAndFitsAt1024x768()
    {
        assertEquals("Rouge 5 · Bleue 7 · Or 10", ArcheryGame.SUBTITLE);
        // vanilla draws subtitles at scale 2; 6 px per character is a safe over-estimate of the default font
        assertTrue(ArcheryGame.SUBTITLE.length() * 6 * 2 <= 320);
    }
}
