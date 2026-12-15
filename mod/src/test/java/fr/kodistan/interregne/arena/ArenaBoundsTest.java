package fr.kodistan.interregne.arena;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** Out of an arena = dead (ArenaBounds): the sides and the top of its box, with a margin; never its bottom. */
class ArenaBoundsTest
{
    // The box of Le Piège: -56 64 -56 to 55 109 55, block bounds inclusive
    private static boolean out(final double x, final double y, final double z)
    {
        return ArenaBounds.out(-56, -56, 55, 109, 55, x, y, z);
    }

    @Test
    void insideAndOnItsEdgesIsNotOut()
    {
        assertFalse(out(0, 99, 0));
        assertFalse(out(-56, 99, 55.9), "le bord même de la boîte");
        assertFalse(out(-57.5, 99, 0), "dans la marge");
        assertFalse(out(57.9, 111.9, 57.9), "les coins de la marge");
    }

    @Test
    void pastTheMarginBySidesOrTopIsOut()
    {
        assertTrue(out(-58.1, 99, 0));
        assertTrue(out(58.1, 99, 0));
        assertTrue(out(0, 99, -58.1));
        assertTrue(out(0, 99, 58.1));
        assertTrue(out(0, 112.1, 0), "par le haut");
    }

    @Test
    void theBottomIsLeftToMortSous()
    {
        assertFalse(out(0, 20, 0));
        assertFalse(out(0, -500, 0));
    }
}
