package fr.kodistan.interregne.client.arena.parts;

import net.neoforged.bus.api.IEventBus;

/**
 * Client side of the objectives: renderers, HUD parts ({@code GimmickHudLayer.add}), effects. Called once from
 * {@link ArenaClientParts}. Empty until its task fills it.
 */
public final class ObjectiveClientParts
{
    private ObjectiveClientParts()
    {
    }

    public static void register(final IEventBus modBus)
    {
    }
}
