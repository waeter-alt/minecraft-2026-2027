package fr.kodistan.interregne.client.arena.gimmick;

import net.neoforged.bus.api.IEventBus;

/**
 * Client side of the gimmick of Les Portes: its renderers, its effects ({@code GimmickFx} handler, fog, tint) and its
 * HUD parts. Called once from {@code ArenaClientParts}, on a client only.
 */
public final class PortesClientParts
{
    private PortesClientParts()
    {
    }

    public static void register(final IEventBus modBus)
    {
    }
}
