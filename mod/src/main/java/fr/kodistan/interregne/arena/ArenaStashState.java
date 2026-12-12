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
        /**
         * Same exit, but the player had lost the game number while still in an arena: should no longer happen, logged
         * as an error.
         */
        EXIT_LOST_GAME,
        /**
         * A validated stash, no game, and the player out of the arenas: most likely a stash already given back whose
         * deletion failed. Giving it again would wipe what they hold now: it is set aside for the admins, nothing moves.
         */
        SET_ASIDE,
        /**
         * The stash is on disk but cannot be read (held by another program, damaged): nothing moves, the game and the
         * file stay, admins warned, tried again later. Taken for an absent stash, it would make an orphan and lose the
         * survival inventory.
         */
        HOLD,
        /** A game number without its stash: the arena inventory is destroyed, the game removed, admins warned. */
        ORPHAN
    }

    private ArenaStashState()
    {
    }

    /**
     * @param playerGame the game number in the player's PlayerPersisted, null when none
     * @param onDisk     whether a stash file is there (or might be: its existence could not be checked)
     * @param stashGame  the game number read from the stash file, null when there is no file or it cannot be read
     * @param stage      the stage read from the stash file, null when there is no file or it cannot be read
     * @param inArena    whether the player stands in an arena dimension
     */
    public static Action reconcile(@Nullable final UUID playerGame, final boolean onDisk, @Nullable final UUID stashGame, @Nullable final Stage stage,
      final boolean inArena)
    {
        if (onDisk && (stashGame == null || stage == null))
        {
            return Action.HOLD;
        }
        if (playerGame == null)
        {
            if (!onDisk)
            {
                return Action.NOTHING;
            }
            if (stage == Stage.VALIDEE)
            {
                return inArena ? Action.EXIT_LOST_GAME : Action.SET_ASIDE;
            }
            return Action.DISCARD;
        }
        return onDisk && playerGame.equals(stashGame) ? Action.EXIT : Action.ORPHAN;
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
