package fr.kodistan.interregne.arena;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** The arena's pace by number of players: alive with 3, readable with 15, sized for 10. */
class ArenaPaceTest
{
    @Test
    void captureTimeGrowsWithThePlayersWithinItsBounds()
    {
        assertEquals(6, ArenaPace.captureSeconds(1, 6, 14));
        assertEquals(7, ArenaPace.captureSeconds(3, 6, 14));
        assertEquals(14, ArenaPace.captureSeconds(10, 6, 14));
        assertEquals(14, ArenaPace.captureSeconds(15, 6, 14));
        assertEquals(6, ArenaPace.captureSeconds(0, 6, 14));
        assertEquals(8, ArenaPace.captureSeconds(4, 14, 6), "bounds given the wrong way round still hold");
    }

    @Test
    void morePlayersMoreItems()
    {
        assertEquals(1.0, ArenaPace.pedestalFactor(10), 1e-9);
        assertEquals(1.5, ArenaPace.pedestalFactor(3), 1e-9);
        assertEquals(1.5, ArenaPace.pedestalFactor(0), 1e-9);
        assertEquals(0.7, ArenaPace.pedestalFactor(15), 1e-9);
        assertEquals(10.0 / 12, ArenaPace.pedestalFactor(12), 1e-9);
        assertEquals(600, ArenaPace.pedestalTicks(400, 3));
        assertEquals(280, ArenaPace.pedestalTicks(400, 20));
        assertEquals(1, ArenaPace.pedestalTicks(0, 5));
    }

    @Test
    void theArenaClosesInWithFewAndOpensUpWithMany()
    {
        assertTrue(ArenaPace.centralOnly(3));
        assertTrue(ArenaPace.centralOnly(4));
        assertFalse(ArenaPace.centralOnly(5));
        assertEquals(1, ArenaPace.activeHills(11));
        assertEquals(2, ArenaPace.activeHills(12));
        assertEquals(2, ArenaPace.activeHills(15));
    }
}
