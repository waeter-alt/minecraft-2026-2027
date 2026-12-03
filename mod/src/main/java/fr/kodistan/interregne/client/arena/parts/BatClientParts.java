package fr.kodistan.interregne.client.arena.parts;

import fr.kodistan.interregne.network.ArenaBatHitPayload;
import net.neoforged.bus.api.IEventBus;

/**
 * Client side of the bat (T10): freeze frame, charge vibration. Empty until its feature fills it (renderers on the mod bus, client listeners), from {@link #register}.
 */
public final class BatClientParts
{
    private BatClientParts()
    {
    }

    /** Called once from the mod constructor on a client, through {@link ArenaClientParts}. */
    public static void register(final IEventBus modBus)
    {
    }

    /** A bat hit this player gave or took: freeze frame. */
    public static void onBatHit(final ArenaBatHitPayload payload)
    {
    }
}
