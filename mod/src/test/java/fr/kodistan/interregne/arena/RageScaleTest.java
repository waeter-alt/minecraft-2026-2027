package fr.kodistan.interregne.arena;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** The Rage's size (mod/docs/mode-pvp.md, 5.4): capped by the free height, shrinking at once in a low corridor. */
class RageScaleTest
{
    private static final double PLAYER = 1.8;

    @Test
    void inTheOpenItReachesTheRagesSize()
    {
        assertEquals(1.5, RageScale.target(1.5, 100, PLAYER), 1e-9);
        assertEquals(1.5, RageScale.target(1.5, 1.5 * PLAYER + RageScale.MARGIN, PLAYER), 1e-9);
    }

    @Test
    void underACeilingItStopsAtTheFreeHeight()
    {
        final double target = RageScale.target(1.5, 2.5, PLAYER);
        assertTrue(target < 1.5 && target > 1, "sous un plafond à 2,5 blocs : " + target);
        assertTrue(target * PLAYER <= 2.5, "la tête touche le plafond : " + target * PLAYER);
    }

    @Test
    void inACorridorOfTwoBlocksItStaysAtMostTwoBlocksTall()
    {
        final double target = RageScale.target(1.5, 2.0, PLAYER);
        assertTrue(target * PLAYER <= 2.0, "trop grand pour le couloir : " + target * PLAYER);
        assertTrue(target >= 1);
    }

    @Test
    void neverBelowTheNormalSize()
    {
        assertEquals(1, RageScale.target(1.5, 1.0, PLAYER), 1e-9);
        assertEquals(1, RageScale.target(1.5, 0, PLAYER), 1e-9);
        assertEquals(1, RageScale.target(1.0, 100, PLAYER), 1e-9);
    }

    @Test
    void itGrowsInOneSecondAndShrinksAtOnce()
    {
        double size = 1;
        int ticks = 0;
        while (size < 1.5 && ticks < 100)
        {
            size = RageScale.step(size, 1.5, 1.5);
            ticks++;
        }
        assertEquals(RageScale.GROWTH_TICKS, ticks, "pas en une seconde");
        assertEquals(1.1, RageScale.step(1.5, 1.1, 1.5), 1e-9, "entrée dans un couloir bas : rétrécit d'un coup");
        assertEquals(1.2, RageScale.step(1.2, 1.2, 1.5), 1e-9);
    }
}
