package fr.kodistan.interregne.client.arena.parts;

import net.neoforged.bus.api.IEventBus;

/**
 * Client side of the traps and consoles: renderers, HUD parts ({@code GimmickHudLayer.add}), effects. Called once from
 * {@link ArenaClientParts}. Empty until its task fills it.
 */
public final class TrapClientParts
{
    private TrapClientParts()
    {
    }

    public static void register(final IEventBus modBus)
    {
    }
}
