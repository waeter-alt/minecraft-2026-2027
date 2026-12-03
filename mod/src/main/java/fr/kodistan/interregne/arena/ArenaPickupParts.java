package fr.kodistan.interregne.arena;

import net.neoforged.bus.api.IEventBus;

/**
 * Pedestals, crystals and bonuses, the golden pedestal (T8, T9, mod/docs/mode-pvp.md, 5.1 to 5.4 and 5.7).
 * <p>
 * Empty until its feature fills it: its DeferredRegisters, its hooks into {@link ArenaSessions} (death, exit),
 * {@link ArenaRuntime} (opening, closing, fixtures, timers), {@link ArenaHud} (state providers), {@link ArenaRewards}
 * and {@link ArenaCommands} (`/arene dev` subcommands), all added from {@link #register}.
 */
public final class ArenaPickupParts
{
    private ArenaPickupParts()
    {
    }

    /** Called once from the mod constructor, through {@link ArenaRegistries}. */
    public static void register(final IEventBus modBus)
    {
    }
}
