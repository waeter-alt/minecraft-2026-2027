package fr.kodistan.interregne.arena;

import net.neoforged.bus.api.IEventBus;

/**
 * The baseball bat (T10, mod/docs/mode-pvp.md, 5.5).
 * <p>
 * Empty until its feature fills it: its DeferredRegisters, its hooks into {@link ArenaSessions} (death, exit),
 * {@link ArenaRuntime} (opening, closing, fixtures, timers), {@link ArenaHud} (state providers), {@link ArenaRewards}
 * and {@link ArenaCommands} (`/arene dev` subcommands), all added from {@link #register}.
 */
public final class ArenaBatParts
{
    private ArenaBatParts()
    {
    }

    /** Called once from the mod constructor, through {@link ArenaRegistries}. */
    public static void register(final IEventBus modBus)
    {
    }
}
