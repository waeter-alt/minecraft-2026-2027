package fr.kodistan.interregne.client.arena.parts;

import net.neoforged.bus.api.IEventBus;

/**
 * Client side of the airdrops (T12): crate renderer, the hold packets while opening. Empty until its feature fills it (renderers on the mod bus, client listeners), from {@link #register}.
 */
public final class AirdropClientParts
{
    private AirdropClientParts()
    {
    }

    /** Called once from the mod constructor on a client, through {@link ArenaClientParts}. */
    public static void register(final IEventBus modBus)
    {
    }
}
