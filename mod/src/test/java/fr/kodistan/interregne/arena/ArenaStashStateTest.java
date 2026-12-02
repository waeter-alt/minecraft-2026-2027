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

    /** A row where standing in an arena or not changes nothing (only a validated stash without a game cares). */
    private static Action reconcile(final UUID playerGame, final UUID stashGame, final Stage stage)
    {
        final boolean onDisk = stashGame != null || stage != null;
        final Action out = ArenaStashState.reconcile(playerGame, onDisk, stashGame, stage, false);
        assertEquals(out, ArenaStashState.reconcile(playerGame, onDisk, stashGame, stage, true), "in an arena or not");
        return out;
    }

    @Test
    void noGameNoStashIsTheNormalCase()
    {
        assertEquals(Action.NOTHING, reconcile(null, null, null));
    }

    @Test
    void noGameAndPendingStashIsDiscarded()
    {
        // Crash during the entry, before the player's file was saved: the inventory is still in it, giving it again would duplicate
        assertEquals(Action.DISCARD, reconcile(null, N, Stage.EN_ATTENTE));
    }

    @Test
    void noGameAndValidatedStashInAnArenaIsAFullExit()
    {
        assertEquals(Action.EXIT_LOST_GAME, ArenaStashState.reconcile(null, true, N, Stage.VALIDEE, true));
    }

    @Test
    void noGameAndValidatedStashOutOfTheArenasIsSetAside()
    {
        // Most likely given back already (marking it rendue, then deleting it, both failed): giving it again would wipe
        // whatever the player holds now
        assertEquals(Action.SET_ASIDE, ArenaStashState.reconcile(null, true, N, Stage.VALIDEE, false));
    }

    @Test
    void noGameAndGivenBackStashIsDiscarded()
    {
        // Crash after the exit saved the player, before the stash was deleted
        assertEquals(Action.DISCARD, reconcile(null, N, Stage.RENDUE));
    }

    @Test
    void sameGamePendingOrValidatedIsAnExit()
    {
        assertEquals(Action.EXIT, reconcile(N, N, Stage.EN_ATTENTE));
        assertEquals(Action.EXIT, reconcile(N, N, Stage.VALIDEE));
    }

    @Test
    void sameGameGivenBackIsAnExitAgain()
    {
        // Crash during the exit, before the player's file was saved: what was given back was never saved
        assertEquals(Action.EXIT, reconcile(N, N, Stage.RENDUE));
    }

    @Test
    void aGameWithoutItsStashIsAnOrphan()
    {
        assertEquals(Action.ORPHAN, ArenaStashState.reconcile(N, false, null, null, true));
        assertEquals(Action.ORPHAN, reconcile(N, OTHER, Stage.VALIDEE));
    }

    @Test
    void anUnreadableStashHoldsEverything()
    {
        // On disk but unreadable (held by an antivirus or a sync, damaged): taken for an absent stash, it made an
        // orphan and the survival inventory was lost
        for (final boolean inArena : new boolean[] {false, true})
        {
            assertEquals(Action.HOLD, ArenaStashState.reconcile(N, true, null, null, inArena));
            assertEquals(Action.HOLD, ArenaStashState.reconcile(null, true, null, null, inArena));
            assertEquals(Action.HOLD, ArenaStashState.reconcile(N, true, N, null, inArena), "a stash whose stage is unreadable");
            assertEquals(Action.HOLD, ArenaStashState.reconcile(null, true, null, Stage.VALIDEE, inArena), "a stash whose game is unreadable");
        }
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
