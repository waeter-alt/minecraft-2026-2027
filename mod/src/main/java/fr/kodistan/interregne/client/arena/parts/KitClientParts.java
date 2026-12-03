package fr.kodistan.interregne.client.arena.parts;

import fr.kodistan.interregne.network.ArenaKitsPayload;
import net.neoforged.bus.api.IEventBus;

/**
 * Client side of the kits (T7): the counter clerk's renderer, the kit menu. Empty until its feature fills it (renderers on the mod bus, client listeners), from {@link #register}.
 */
public final class KitClientParts
{
    private KitClientParts()
    {
    }

    /** Called once from the mod constructor on a client, through {@link ArenaClientParts}. */
    public static void register(final IEventBus modBus)
    {
    }

    /** The server opens the kit menu. */
    public static void onKits(final ArenaKitsPayload payload)
    {
    }
}
