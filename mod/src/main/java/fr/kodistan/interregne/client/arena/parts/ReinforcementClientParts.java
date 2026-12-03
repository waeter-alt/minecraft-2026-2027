package fr.kodistan.interregne.client.arena.parts;

import net.neoforged.bus.api.IEventBus;

/**
 * Client side of the reinforcements (T11): banner and soldier renderers. Empty until its feature fills it (renderers on the mod bus, client listeners), from {@link #register}.
 */
public final class ReinforcementClientParts
{
    private ReinforcementClientParts()
    {
    }

    /** Called once from the mod constructor on a client, through {@link ArenaClientParts}. */
    public static void register(final IEventBus modBus)
    {
    }
}
