package fr.kodistan.interregne.admin;

import fr.kodistan.interregne.politics.Alliances;
import fr.kodistan.interregne.politics.Empire;
import fr.kodistan.interregne.politics.Wars;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * The pause's slide: what is left of a deadline stays the same while paused, never goes back whatever the number of
 * pauses, and nothing moves out of a pause.
 */
class PauseSlideTest
{
    @Test
    void elapsedNeverGoesBack()
    {
        assertEquals(40, PauseClock.elapsed(100, 140));
        assertEquals(0, PauseClock.elapsed(140, 100));
        assertEquals(500, PauseClock.slid(500, -20));
        assertEquals(520, PauseClock.slid(500, 20));
    }

    @Test
    void aShieldKeepsWhatIsLeftWhileTheGameRuns()
    {
        final Wars wars = new Wars();
        wars.shield(3, 5000);
        long now = 1500;
        final long shield = wars.shieldLeft(3, now);
        // Ten pauses in a row, each a second slid ten times
        for (int pause = 0; pause < 10; pause++)
        {
            for (int s = 0; s < 10; s++)
            {
                final long next = now + 20;
                wars.slideGameTime(PauseClock.elapsed(now, next));
                now = next;
                assertEquals(shield, wars.shieldLeft(3, now));
            }
        }
        wars.slideGameTime(-500);
        assertEquals(shield, wars.shieldLeft(3, now), "a negative slide changes nothing");
    }

    @Test
    void theTitheSlidesByTheRealTimeAndCatchesUpAfterAStop()
    {
        final Empire empire = new Empire();
        empire.startTithe(10_000);
        empire.slideTithe(PauseClock.elapsed(1_000, 4_000));
        assertEquals(13_000, empire.titheDueAt());
        // Server off for an hour during the pause: at start the slide covers it
        empire.slideTithe(PauseClock.elapsed(4_000, 4_000 + 3_600_000));
        assertEquals(13_000 + 3_600_000, empire.titheDueAt());
        empire.slideTithe(PauseClock.elapsed(5_000, 4_000));
        assertEquals(13_000 + 3_600_000, empire.titheDueAt(), "a clock set back never pulls the tithe earlier");
        final Empire none = new Empire();
        none.slideTithe(1000);
        assertFalse(none.titheActive());
        assertEquals(0, none.titheDueAt(), "no tithe, nothing slides");
    }

    @Test
    void theAllianceDayNeverStartsInTheFutureSoItsGuardNeverResetsIt()
    {
        final Alliances alliances = new Alliances();
        alliances.doPropose(1, 2);
        alliances.doAccept(2, 1);
        assertTrue(alliances.areAllied(1, 2));
        final long day = 24000;
        assertFalse(alliances.claimDay(1, 2, 100, day));
        long now = 100;
        for (int i = 0; i < 50; i++)
        {
            alliances.slideGameTime(PauseClock.elapsed(now, now + 20));
            now += 20;
        }
        // 1000 paused ticks: the day ends 1000 ticks later, not sooner, and the guard (start > now) never fired
        assertFalse(alliances.claimDay(1, 2, 100 + day + 999, day));
        assertTrue(alliances.claimDay(1, 2, 100 + day + 1000, day));
    }
}
