package fr.kodistan.interregne.client.voix;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;

class OuvertureGuideTest
{
    private final OuvertureGuide guide = new OuvertureGuide();

    private int ouvertures(final int ticks, final boolean joignable, final boolean aFaire, final boolean libre)
    {
        int n = 0;
        for (int i = 0; i < ticks; i++)
        {
            n += guide.tick(joignable, aFaire, libre) ? 1 : 0;
        }
        return n;
    }

    @Test
    void opensOncePerConnection()
    {
        assertEquals(1, ouvertures(1000, true, true, true));
        guide.deconnexion();
        assertEquals(1, ouvertures(1000, true, true, true));
    }

    @Test
    void neverOnceDoneNorWithoutVoiceServer()
    {
        assertEquals(0, ouvertures(1000, true, false, true));
        assertEquals(0, ouvertures(1000, false, true, true));
    }

    @Test
    void waitsForAFullQuietMoment()
    {
        assertEquals(0, ouvertures(1000, true, true, false));
        assertEquals(0, ouvertures(OuvertureGuide.CALME - 1, true, true, true));
        assertFalse(guide.tick(true, true, false));
        assertEquals(0, ouvertures(OuvertureGuide.CALME - 1, true, true, true));
        assertEquals(1, ouvertures(1, true, true, true));
    }
}
