package fr.kodistan.interregne.arena;

import net.neoforged.bus.api.IEventBus;

/**
 * The reinforcement banner and the arena soldiers (T11, mod/docs/mode-pvp.md, 5.6).
 * <p>
 * Empty until its feature fills it: its DeferredRegisters, its hooks into {@link ArenaSessions} (death, exit),
 * {@link ArenaRuntime} (opening, closing, fixtures, timers), {@link ArenaHud} (state providers), {@link ArenaRewards}
 * and {@link ArenaCommands} (`/arene dev` subcommands), all added from {@link #register}.
 */
public final class ArenaReinforcementParts
{
    private ArenaReinforcementParts()
    {
    }

    /** Called once from the mod constructor, through {@link ArenaRegistries}. */
    public static void register(final IEventBus modBus)
    {
    }
}
