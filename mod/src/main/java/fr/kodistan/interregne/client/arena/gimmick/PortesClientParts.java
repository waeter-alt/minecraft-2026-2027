package fr.kodistan.interregne.client.arena.gimmick;

import fr.kodistan.interregne.arena.gimmick.PortesGimmick;
import fr.kodistan.interregne.client.arena.GimmickFx;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.neoforge.client.event.ClientTickEvent;
import net.neoforged.neoforge.client.event.ComputeFovModifierEvent;
import net.neoforged.neoforge.client.event.ViewportEvent;
import net.neoforged.neoforge.common.NeoForge;

/**
 * Client side of the gimmick of Les Portes: the rush out of a portal, the streaks, the Scrambling's sparks and the golden
 * fountain ({@link PortesFx}, {@code GimmickFx} channel {@code portes}). Called once from {@code ArenaClientParts}, on a
 * client only.
 */
public final class PortesClientParts
{
    private PortesClientParts()
    {
    }

    public static void register(final IEventBus modBus)
    {
        GimmickFx.register(PortesGimmick.CHANNEL, PortesFx::onFx);
        NeoForge.EVENT_BUS.addListener(ClientTickEvent.Post.class, PortesFx::onTick);
        NeoForge.EVENT_BUS.addListener(ViewportEvent.ComputeFogColor.class, PortesFx::onFogColor);
        NeoForge.EVENT_BUS.addListener(ComputeFovModifierEvent.class, PortesFx::onFov);
    }
}
