package fr.kodistan.interregne.arena;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import java.util.UUID;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * The arena score: first blood, multi-kills on distinct victims, series and shutdowns, the Influence they add up to, and
 * the three anti-farm rules. Round amounts (1 kill, 10 first blood, 100 double...) so a sum says which events it holds.
 */
class ArenaScoreTest
{
    private static final int S = 20;
    private static final ArenaScore.Settings SETTINGS = new ArenaScore.Settings(10 * S, 120 * S, 30 * S,
      new ArenaScore.Amounts(1, 10, 100, 200, 300, 400, 1000, 2000, 5, 7));

    private static final UUID A = UUID.randomUUID();
    private static final UUID B = UUID.randomUUID();
    private static final UUID C = UUID.randomUUID();
    private static final UUID D = UUID.randomUUID();
    private static final UUID E = UUID.randomUUID();
    private static final UUID F = UUID.randomUUID();

    private ArenaScore score;

    @BeforeEach
    void fresh()
    {
        score = new ArenaScore();
    }

    private ArenaScore.Result kill(final UUID killer, final UUID victim, final int seconds)
    {
        return score.kill(killer, victim, seconds * S, false, false, SETTINGS);
    }

    @Test
    void firstBloodOnlyOncePerOpening()
    {
        final ArenaScore.Result first = kill(A, B, 0);
        assertTrue(first.firstBlood());
        assertEquals(1 + 10, first.influence());
        assertFalse(kill(C, D, 50).firstBlood());
        assertFalse(kill(A, E, 100).firstBlood());
        score.newOpening();
        assertTrue(kill(A, B, 200).firstBlood());
    }

    @Test
    void multiKillWithinTheWindowOnDistinctVictims()
    {
        assertEquals(0, kill(A, B, 0).multiKill());
        final ArenaScore.Result two = kill(A, C, 9);
        assertEquals(2, two.multiKill());
        assertEquals(1 + 100, two.influence());
        assertEquals(3, kill(A, D, 18).multiKill());
        assertEquals(4, kill(A, E, 27).multiKill());
        assertEquals(5, kill(A, F, 36).multiKill());
    }

    @Test
    void sixIsASextuplePaidLikeAPentaAndMoreStaysSextuple()
    {
        final ArenaScore.Result[] kills = new ArenaScore.Result[8];
        for (int i = 0; i < kills.length; i++)
        {
            kills[i] = kill(A, UUID.randomUUID(), i * 5);
        }
        assertEquals(5, kills[4].multiKill());
        assertEquals(1 + 400 + 1000, kills[4].influence());
        assertEquals("kill, penta kill, série de 5", kills[4].describe());
        assertEquals(6, kills[5].multiKill());
        assertEquals(1 + 400 + 1000, kills[5].influence());
        assertEquals("kill, sextuple kill, série de 6", kills[5].describe());
        assertEquals(6, kills[7].multiKill());
        assertEquals(1 + 400 + 1000, kills[7].influence());
    }

    @Test
    void aGapOfTheWindowOrMoreBreaksTheMultiKill()
    {
        kill(A, B, 0);
        // Exactly the window apart is outside it ("less than 10 s")
        assertEquals(0, kill(A, C, 10).multiKill());
        // The gap is counted from the previous kill: 9 s after C, still a chain
        assertEquals(2, kill(A, D, 19).multiKill());
        assertEquals(0, kill(A, E, 40).multiKill());
    }

    @Test
    void aRepeatedVictimInsideTheWindowNeverMakesAMultiKill()
    {
        // The same-victim rule would catch it first; with it out of the way the multi-kill still needs distinct victims
        final ArenaScore.Settings noMemory = new ArenaScore.Settings(10 * S, 0, 30 * S, SETTINGS.amounts());
        score.kill(A, B, 0, false, false, noMemory);
        assertEquals(0, score.kill(A, B, 5 * S, false, false, noMemory).multiKill());
        assertEquals(2, score.kill(A, C, 8 * S, false, false, noMemory).multiKill());
    }

    @Test
    void theStreakResetsOnDeathAndPaysFromThree()
    {
        assertEquals(1, kill(A, B, 0).streak());
        assertEquals(2, kill(A, C, 60).streak());
        final ArenaScore.Result three = kill(A, D, 120);
        assertEquals(3, three.streak());
        assertTrue(three.inStreak());
        assertEquals(1 + 1000, three.influence());
        score.death(A);
        assertEquals(1, kill(A, E, 180).streak());
        assertEquals(3, score.stats(A).bestStreak());
    }

    @Test
    void aDeathNobodyGetsCreditForStopsTheSeriesAndPaysNobody()
    {
        kill(A, B, 0);
        kill(A, C, 60);
        score.death(A);
        assertEquals(1, kill(A, D, 120).streak());
        assertEquals(1, score.stats(A).deaths());
        assertEquals(0, score.stats(B).kills());
    }

    @Test
    void shutdownOnlyWhenTheVictimWasOnASeriesOfThreeOrMore()
    {
        // B has 2 kills: no shutdown
        kill(B, C, 0);
        kill(B, D, 60);
        assertFalse(kill(A, B, 61).shutdown());
        // F has 3 kills: shutdown
        kill(F, C, 200);
        kill(F, D, 260);
        kill(F, E, 320);
        final ArenaScore.Result shutdown = kill(A, F, 400);
        assertTrue(shutdown.shutdown());
        assertEquals(1 + 2000, shutdown.influence());
        // And their series is gone: killing them again is not a shutdown
        assertFalse(kill(E, F, 500).shutdown());
    }

    @Test
    void gainsAddUpAShutdownInATripleKill()
    {
        // A has a series of 3; E is about to kill two players then A inside 10 s
        kill(A, B, 0);
        kill(A, C, 60);
        kill(A, D, 120);
        // E: first kill 1, second (double) 1+100, third (triple) 1 + 200 + shutdown 2000 (A is on a series of 3)
        assertEquals(1, kill(E, B, 200).influence());
        assertEquals(1 + 100, kill(E, C, 203).influence());
        final ArenaScore.Result triple = kill(E, A, 206);
        assertEquals(3, triple.multiKill());
        assertTrue(triple.shutdown());
        assertEquals(1 + 200 + 2000 + 1000, triple.influence());
        assertEquals(1 + 1 + 100 + 1 + 200 + 2000 + 1000, (int) score.stats(E).influence());
    }

    @Test
    void firstBloodMultiKillAndStreakStack()
    {
        // The first kill of the day: kill + first blood; then the multi-kill bonus, and from the third kill the series
        assertEquals(1 + 10, kill(A, B, 0).influence());
        assertEquals(1 + 100, kill(A, C, 3).influence());
        assertEquals(1 + 200 + 1000, kill(A, D, 6).influence());
        assertEquals(1 + 300 + 1000, kill(A, E, 9).influence());
    }

    @Test
    void theSameVictimSixTimesInFortyFiveSecondsPaysOnce()
    {
        final ArenaScore.Result first = kill(A, B, 0);
        assertTrue(first.paid());
        for (int i = 1; i <= 5; i++)
        {
            final ArenaScore.Result again = kill(A, B, i * 9);
            assertFalse(again.paid());
            assertEquals(ArenaScore.Unpaid.SAME_VICTIM, again.unpaid());
            assertEquals(0, again.influence());
            assertEquals(0, again.multiKill());
            assertEquals(0, again.streak());
            assertFalse(again.firstBlood());
        }
        final ArenaScore.Stats stats = score.stats(A);
        // All six are kills on the board, one series step, one payment
        assertEquals(6, stats.kills());
        assertEquals(1, stats.bestStreak());
        assertEquals(first.influence(), (int) stats.influence());
        // Once the window has passed the pair pays again
        assertTrue(kill(A, B, 125).paid());
    }

    @Test
    void anotherKillerOnTheSameVictimIsNotAFarm()
    {
        assertTrue(kill(A, B, 0).paid());
        assertTrue(kill(C, B, 5).paid());
    }

    @Test
    void anIdleVictimPaysNothing()
    {
        score.active(B, 0);
        final ArenaScore.Result idle = kill(A, B, 31);
        assertEquals(ArenaScore.Unpaid.IDLE_VICTIM, idle.unpaid());
        assertEquals(0, idle.influence());
        assertEquals(0, idle.streak());
        // 29 s without moving is still fine, and an unknown player is not idle
        score.active(C, 100 * S);
        assertTrue(kill(A, C, 129).paid());
        assertTrue(kill(A, D, 130).paid());
    }

    @Test
    void anIdleVictimDoesNotTakeFirstBlood()
    {
        score.active(B, 0);
        assertFalse(kill(A, B, 60).paid());
        assertTrue(kill(A, C, 61).firstBlood());
    }

    @Test
    void theSameAddressPaysNothing()
    {
        final ArenaScore.Result result = score.kill(A, B, 0, false, true, SETTINGS);
        assertEquals(ArenaScore.Unpaid.SAME_ADDRESS, result.unpaid());
        assertEquals(0, result.influence());
        assertEquals(0, result.streak());
        assertEquals(0, result.multiKill());
        assertFalse(result.firstBlood());
        assertEquals(1, score.stats(A).kills());
    }

    @Test
    void aReinforcementKillPaysTheReducedRateWithoutMultiKillNorSeries()
    {
        assertEquals(1, kill(A, B, 0).streak());
        final ArenaScore.Result soldier = score.kill(A, C, 3 * S, true, false, SETTINGS);
        assertTrue(soldier.reinforcement());
        assertEquals(5, soldier.influence());
        assertEquals(0, soldier.multiKill());
        assertEquals(0, soldier.streak());
        // Nor did it stretch the window of the chain: 12 s after the player kill, 9 s after the soldier's
        assertEquals(0, kill(A, D, 12).multiKill());
        assertEquals(2, score.stats(A).bestStreak());
    }

    @Test
    void anObjectivePaysItsPointsOrTheDefault()
    {
        assertEquals(30, score.objective(A, "pont", 30, SETTINGS));
        assertEquals(7, score.objective(A, "pont", 0, SETTINGS));
        assertEquals(37, (int) score.stats(A).influence());
    }

    @Test
    void forgettingAPlayerEndsTheirSessionButNotTheGrudge()
    {
        kill(A, B, 0);
        score.forget(A);
        assertEquals(new ArenaScore.Stats(0, 0, 0, 0), score.stats(A));
        // Leaving and coming back does not dodge the same-victim rule
        assertFalse(kill(A, B, 10).paid());
    }

    @Test
    void describeNamesEachEvent()
    {
        kill(A, B, 0);
        kill(A, C, 3);
        final ArenaScore.Result triple = kill(A, D, 6);
        assertEquals("kill, triple kill, série de 3", triple.describe());
        assertNull(triple.unpaid());
    }
}
