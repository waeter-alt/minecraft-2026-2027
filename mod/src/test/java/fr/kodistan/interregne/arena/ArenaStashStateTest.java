package fr.kodistan.interregne.arena;

import fr.kodistan.interregne.arena.ArenaStashState.Action;
import fr.kodistan.interregne.arena.ArenaStashState.Stage;
import org.junit.jupiter.api.Test;

import java.util.UUID;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;

/**
 * The reconciliation table of mod/docs/mode-pvp.md, 3.5, one test per row: what the player's file and the stash say
 * after a crash, and what must happen so nothing is lost nor duplicated.
 */
class ArenaStashStateTest
{
    private static final UUID N = UUID.fromString("00000000-0000-0000-0000-00000000000a");
    private static final UUID OTHER = UUID.fromString("00000000-0000-0000-0000-00000000000b");

    @Test
    void noGameNoStashIsTheNormalCase()
    {
        assertEquals(Action.NOTHING, ArenaStashState.reconcile(null, null, null));
    }

    @Test
    void noGameAndPendingStashIsDiscarded()
    {
        // Crash during the entry, before the player's file was saved: the inventory is still in it, giving it again would duplicate
        assertEquals(Action.DISCARD, ArenaStashState.reconcile(null, N, Stage.EN_ATTENTE));
    }

    @Test
    void noGameAndValidatedStashIsAFullExit()
    {
        assertEquals(Action.EXIT_LOST_GAME, ArenaStashState.reconcile(null, N, Stage.VALIDEE));
    }

    @Test
    void noGameAndGivenBackStashIsDiscarded()
    {
        // Crash after the exit saved the player, before the stash was deleted
        assertEquals(Action.DISCARD, ArenaStashState.reconcile(null, N, Stage.RENDUE));
    }

    @Test
    void sameGamePendingOrValidatedIsAnExit()
    {
        assertEquals(Action.EXIT, ArenaStashState.reconcile(N, N, Stage.EN_ATTENTE));
        assertEquals(Action.EXIT, ArenaStashState.reconcile(N, N, Stage.VALIDEE));
    }

    @Test
    void sameGameGivenBackIsAnExitAgain()
    {
        // Crash during the exit, before the player's file was saved: what was given back was never saved
        assertEquals(Action.EXIT, ArenaStashState.reconcile(N, N, Stage.RENDUE));
    }

    @Test
    void aGameWithoutItsStashIsAnOrphan()
    {
        assertEquals(Action.ORPHAN, ArenaStashState.reconcile(N, null, null));
        assertEquals(Action.ORPHAN, ArenaStashState.reconcile(N, OTHER, Stage.VALIDEE));
        assertEquals(Action.ORPHAN, ArenaStashState.reconcile(N, N, null), "a stash whose stage is unreadable is no stash");
    }

    @Test
    void onlyDiscardsAreSettledWithThePlayerOffline()
    {
        for (final Action action : Action.values())
        {
            assertEquals(action == Action.DISCARD, ArenaStashState.settledOffline(action), action.name());
        }
    }

    @Test
    void stagesReadBackFromTheirKey()
    {
        for (final Stage stage : Stage.values())
        {
            assertEquals(stage, Stage.of(stage.key()));
        }
        assertEquals("validee", Stage.VALIDEE.key());
        assertNull(Stage.of("perdue"));
    }
}
