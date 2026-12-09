package fr.kodistan.interregne.client.arena.parts;

import net.neoforged.bus.api.IEventBus;

/**
 * Client side of the safe zones and launchpads: renderers, HUD parts ({@code GimmickHudLayer.add}), effects. Called once from
 * {@link ArenaClientParts}. Empty until its task fills it.
 */
public final class SafeZoneClientParts
{
    private SafeZoneClientParts()
    {
    }

    public static void register(final IEventBus modBus)
    {
    }
}
