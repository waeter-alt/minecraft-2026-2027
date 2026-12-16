package fr.kodistan.interregne.colony;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;

/**
 * Tour 1, E6: pushed off the town hall's site, the player looked 37° up at it and the shoulder camera showed the sky.
 */
class RegardDouxTest
{
    @Test
    void aSteepLookUpBecomesAboutLevel()
    {
        assertEquals(-8.0F, ConstructionSite.regardDoux(-37.0F));
    }

    @Test
    void aGentleLookStaysAsItIs()
    {
        assertEquals(5.0F, ConstructionSite.regardDoux(5.0F));
        assertEquals(-3.0F, ConstructionSite.regardDoux(-3.0F));
    }

    @Test
    void aSteepLookDownIsEasedToo()
    {
        assertEquals(20.0F, ConstructionSite.regardDoux(60.0F));
    }
}
