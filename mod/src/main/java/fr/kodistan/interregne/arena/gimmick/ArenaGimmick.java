package fr.kodistan.interregne.arena.gimmick;

import fr.kodistan.interregne.arena.ArenaDefinition;
import fr.kodistan.interregne.arena.ArenaLayout;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;

import java.util.List;

/**
 * The gimmick of one arena (mod/docs/arenes-gameplay.md, 2.2 and 4): a standing rule, periodic events, what its
 * objective does. One class per arena, listed in {@link Gimmicks}, run by {@link ArenaEvents} for the open arena.
 * <ul>
 *   <li>What it changes in the world is noted and put back in {@link #onClose}, which also runs at the server stop,
 *   before the levels are saved. {@link #onOpen} puts the state at rest again (idempotent): the arena is clean even
 *   when it is not placed again.</li>
 *   <li>It aims only at {@code ArenaTargets.fighters} (the list given to {@link #tick}): never the dead nor the
 *   players in a safe zone.</li>
 *   <li>Its entities are never saved; its attribute modifiers have an id {@code interregne:arene_…}; its effects are
 *   put again every second while they hold (a death clears them).</li>
 * </ul>
 */
public interface ArenaGimmick
{
    /** Checks the gimmick's fields of the arena file at each reading; throws with the faulty field named. */
    default void validate(final ArenaLayout.Gimmick data)
    {
    }

    /** The arena opens (or the server starts with it open): its state at rest. */
    default void onOpen(final ServerLevel level, final ArenaDefinition arena, final ArenaLayout layout)
    {
    }

    /** The arena closes or the server stops: puts back every block it changed, takes its entities away. */
    default void onClose(final ServerLevel level, final ArenaDefinition arena, final ArenaLayout layout)
    {
    }

    /** Each tick while someone plays in the open arena. */
    default void tick(final ServerLevel level, final ArenaDefinition arena, final ArenaLayout layout, final List<ServerPlayer> fighters)
    {
    }

    /**
     * Whether the gimmick has drowned this place (the Feu's rising lava): the objectives never put a hill there, and move
     * away at once a hill that stands on it.
     */
    default boolean submerged(final ServerLevel level, final BlockPos pos)
    {
        return false;
    }

    /**
     * Whether this event kills whoever stands at this place, from its notice on: the screen then stops sending players to
     * an objective there, while the event tells them to leave.
     */
    default boolean menaces(final ArenaLayout layout, final ArenaEventClock.Status status, final BlockPos pos)
    {
        return false;
    }

    /** Its periodic events, read again at each opening (their periods come from the config). */
    default List<ArenaEventClock.Spec> events()
    {
        return List.of();
    }

    /**
     * One of its events changed phase (announcement, start, end). At the announcement it plays its own sound, one only, or
     * {@link ArenaEvents#noticeSound} without one.
     */
    default void onEventPhase(final ServerLevel level, final ArenaDefinition arena, final ArenaLayout layout, final String event,
      final ArenaEventClock.Phase phase)
    {
    }

    /**
     * {@code /arene dev gimmick <what>}: triggers something of the gimmick at once, for the captures.
     *
     * @return false when {@code what} means nothing to it
     */
    default boolean devTrigger(final ServerLevel level, final ArenaDefinition arena, final ArenaLayout layout, final String what)
    {
        return false;
    }
}
