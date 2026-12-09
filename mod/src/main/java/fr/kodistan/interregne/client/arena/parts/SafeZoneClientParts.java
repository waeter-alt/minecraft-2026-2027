package fr.kodistan.interregne.client.arena.parts;

import fr.kodistan.interregne.client.arena.GimmickHudLayer;
import fr.kodistan.interregne.client.arena.SafeZoneHud;
import net.neoforged.bus.api.IEventBus;

/**
 * Client side of the safe zones and launchpads: the safe zone's bar above the hotbar ({@link SafeZoneHud}). The pad's
 * sparks come from its block, the force field's and the flight's particles from the server. Called once from
 * {@link ArenaClientParts}.
 */
public final class SafeZoneClientParts
{
    private SafeZoneClientParts()
    {
    }

    public static void register(final IEventBus modBus)
    {
        GimmickHudLayer.add(new SafeZoneHud());
    }
}
