package fr.kodistan.interregne.arena;

import fr.kodistan.interregne.network.ArenaKitChoicePayload;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.neoforge.network.handling.IPayloadContext;

/**
 * Kits, the counter clerk and the kit menu (T7, mod/docs/mode-pvp.md, 4).
 * <p>
 * Empty until its feature fills it: its DeferredRegisters, its hooks into {@link ArenaSessions} (death, exit),
 * {@link ArenaRuntime} (opening, closing, fixtures, timers), {@link ArenaHud} (state providers), {@link ArenaRewards}
 * and {@link ArenaCommands} (`/arene dev` subcommands), all added from {@link #register}.
 */
public final class ArenaKitParts
{
    private ArenaKitParts()
    {
    }

    /** Called once from the mod constructor, through {@link ArenaRegistries}. */
    public static void register(final IEventBus modBus)
    {
    }

    /** A kit picked in the kit menu: checked here, the client is never trusted. */
    public static void onChoice(final ArenaKitChoicePayload payload, final IPayloadContext context)
    {
    }
}
