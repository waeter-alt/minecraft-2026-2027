package fr.kodistan.interregne.arena;

import org.jetbrains.annotations.Nullable;

import java.util.Locale;
import java.util.UUID;

/**
 * How far an arena entry or exit got, and what to do with a stash found when a player comes back or the server starts
 * (mod/docs/mode-pvp.md, 3.5: the reconciliation table). The player's file is the truth; the stash says how far the
 * step that crashed had gone.
 */
public final class ArenaStashState
{
    /** Written in the stash file, in this order during one entry then one exit. */
    public enum Stage
    {
        /** Entry under way: the player's file was not yet saved with the arena game in it. */
        EN_ATTENTE,
        /** Entry done: the player's file holds the arena game. */
        VALIDEE,
        /** Exit under way: everything was given back, the player's file not yet saved without the game. */
        RENDUE;

        public String key()
        {
            return name().toLowerCase(Locale.ROOT);
        }

        @Nullable
        public static Stage of(final String key)
        {
            for (final Stage stage : values())
            {
                if (stage.key().equals(key))
                {
                    return stage;
                }
            }
            return null;
        }
    }

    public enum Action
    {
        /** Nothing to give back. */
        NOTHING,
        /** The stash is a leftover: the player's file already holds the survival inventory. Delete it, give nothing. */
        DISCARD,
        /** The player was in the arena: the normal exit (arena inventory destroyed, survival inventory given back). */
        EXIT,
        /** Same exit, but the player had lost the game number: should no longer happen, logged as an error. */
        EXIT_LOST_GAME,
        /** A game number without its stash: the arena inventory is destroyed, the game removed, admins warned. */
        ORPHAN
    }

    private ArenaStashState()
    {
    }

    /**
     * @param playerGame the game number in the player's PlayerPersisted, null when none
     * @param stashGame  the game number of the stash file, null when there is no file
     * @param stage      the stage of the stash file, null when there is no file
     */
    public static Action reconcile(@Nullable final UUID playerGame, @Nullable final UUID stashGame, @Nullable final Stage stage)
    {
        final boolean stash = stashGame != null && stage != null;
        if (playerGame == null)
        {
            if (!stash)
            {
                return Action.NOTHING;
            }
            return stage == Stage.VALIDEE ? Action.EXIT_LOST_GAME : Action.DISCARD;
        }
        return stash && playerGame.equals(stashGame) ? Action.EXIT : Action.ORPHAN;
    }

    /**
     * What the server may settle at startup, with the player offline: only the stashes to delete. Giving back needs
     * the player in the game, so the rest waits for the login.
     */
    public static boolean settledOffline(final Action action)
    {
        return action == Action.DISCARD;
    }
}
