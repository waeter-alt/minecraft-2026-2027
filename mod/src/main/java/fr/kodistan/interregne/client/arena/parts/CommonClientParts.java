package fr.kodistan.interregne.client.arena.parts;

import net.neoforged.bus.api.IEventBus;

/**
 * Client side of the common items (hit marker, crown, life shard): renderers, HUD parts ({@code GimmickHudLayer.add}), effects. Called once from
 * {@link ArenaClientParts}. Empty until its task fills it.
 */
public final class CommonClientParts
{
    private CommonClientParts()
    {
    }

    public static void register(final IEventBus modBus)
    {
    }
}
