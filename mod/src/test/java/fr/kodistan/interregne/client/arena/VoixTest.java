package fr.kodistan.interregne.client.arena;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;

/** The announcer's voices: nothing on the screen delays them, only another voice. */
class VoixTest
{
    @Test
    void aVoiceIsHeardTheMomentItComes()
    {
        final Announcer.Voix voix = new Announcer.Voix();
        voix.offrir("penta", 0);
        assertEquals("penta", voix.suivante(0, false));
        assertNull(voix.suivante(0, false));
    }

    @Test
    void twoVoicesFollowEachOtherInsteadOfTalkingOver()
    {
        final Announcer.Voix voix = new Announcer.Voix();
        voix.offrir("doublee", 0);
        voix.offrir("interruption", 0);
        assertEquals("doublee", voix.suivante(0, false));
        assertNull(voix.suivante(50, true));
        assertEquals("interruption", voix.suivante(1200, false));
        voix.offrir("penta", 1300);
        assertNull(voix.suivante(1300 + Announcer.Voix.TROP_TARD_MS + 1, false), "not about a fight long over");
    }
}
