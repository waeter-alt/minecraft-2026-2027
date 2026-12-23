package fr.kodistan.interregne.arena;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import java.util.List;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;

/**
 * The guards of an objective's Influence, the same as a kill's: the player is not idle, and an active player of another
 * colony is in the arena (no farm alone at night).
 */
class ArenaScoreObjectiveGuardTest
{
    private static final int S = 20;
    private static final ArenaScore.Settings SETTINGS = new ArenaScore.Settings(10 * S, 120 * S, 30 * S,
      new ArenaScore.Amounts(1, 10, 100, 200, 300, 400, 1000, 2000, 5, 7));

    private static final UUID A = UUID.randomUUID();
    private static final UUID B = UUID.randomUUID();
    private static final UUID C = UUID.randomUUID();

    private ArenaScore score;

    @BeforeEach
    void fresh()
    {
        score = new ArenaScore();
    }

    @Test
    void anObjectivePaysWithAnActiveOpponent()
    {
        score.active(A, 0);
        score.active(B, 0);
        assertNull(score.objectiveUnpaid(A, 10 * S, List.of(B), true, SETTINGS));
        assertEquals(7, score.objective(A, "forge", 0, 10 * S, List.of(B), true, SETTINGS));
        assertEquals(30, score.objective(A, "forge", 30, 10 * S, List.of(B), true, SETTINGS));
        assertEquals(37, score.stats(A).influence());
    }

    @Test
    void aloneAnObjectivePaysNothing()
    {
        score.active(A, 0);
        assertEquals(ArenaScore.ObjectiveUnpaid.NO_OPPONENT, score.objectiveUnpaid(A, S, List.of(), true, SETTINGS));
        assertEquals(0, score.objective(A, "forge", 0, S, List.of(), true, SETTINGS));
        assertEquals(0, score.stats(A).influence());
    }

    @Test
    void idleOpponentsDoNotCount()
    {
        score.active(A, 100 * S);
        score.active(B, 0);
        score.active(C, 0);
        assertEquals(ArenaScore.ObjectiveUnpaid.NO_OPPONENT, score.objectiveUnpaid(A, 100 * S, List.of(B, C), true, SETTINGS));
        score.active(C, 90 * S);
        assertNull(score.objectiveUnpaid(A, 100 * S, List.of(B, C), true, SETTINGS), "one active opponent is enough");
    }

    @Test
    void anOpponentNeverSeenActiveCountsAsActive()
    {
        score.active(A, 0);
        assertNull(score.objectiveUnpaid(A, S, List.of(B), true, SETTINGS), "just entered, not idle yet");
    }

    @Test
    void anIdlePlayerEarnsNothing()
    {
        score.active(A, 0);
        score.active(B, 40 * S);
        assertEquals(ArenaScore.ObjectiveUnpaid.IDLE, score.objectiveUnpaid(A, 40 * S, List.of(B), true, SETTINGS));
        assertEquals(0, score.objective(A, "relique", 0, 40 * S, List.of(B), true, SETTINGS));
    }

    @Test
    void withoutTheOpponentRuleAloneStillPays()
    {
        score.active(A, 0);
        assertNull(score.objectiveUnpaid(A, S, List.of(), false, SETTINGS));
        assertEquals(7, score.objective(A, "forge", 0, S, List.of(), false, SETTINGS));
    }
}
