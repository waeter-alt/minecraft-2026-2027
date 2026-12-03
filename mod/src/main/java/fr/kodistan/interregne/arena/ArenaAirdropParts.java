package fr.kodistan.interregne.arena;

import fr.kodistan.interregne.network.ArenaCrateHoldPayload;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.neoforge.network.handling.IPayloadContext;

/**
 * Airdrops in the open arenas (T12, mod/docs/mode-pvp.md, 5.7).
 * <p>
 * Empty until its feature fills it: its DeferredRegisters, its hooks into {@link ArenaSessions} (death, exit),
 * {@link ArenaRuntime} (opening, closing, fixtures, timers), {@link ArenaHud} (state providers), {@link ArenaRewards}
 * and {@link ArenaCommands} (`/arene dev` subcommands), all added from {@link #register}.
 */
public final class ArenaAirdropParts
{
    private ArenaAirdropParts()
    {
    }

    /** Called once from the mod constructor, through {@link ArenaRegistries}. */
    public static void register(final IEventBus modBus)
    {
    }

    /** The use key still held on a crate: the opening goes on. */
    public static void onCrateHold(final ArenaCrateHoldPayload payload, final IPayloadContext context)
    {
    }
}
