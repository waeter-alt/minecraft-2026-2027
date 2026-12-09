package fr.kodistan.interregne.client.arena.gimmick;

import fr.kodistan.interregne.arena.gimmick.JungleGimmick;
import fr.kodistan.interregne.client.arena.GimmickFx;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.neoforge.client.event.ClientTickEvent;
import net.neoforged.neoforge.client.event.ViewportEvent;
import net.neoforged.neoforge.common.NeoForge;

/**
 * Client side of the gimmick of Jungle suspendue: the bolts' flash ({@code GimmickFx} channel {@code jungle}) and the
 * black sky of the storm ({@link JungleFx}). Called once from {@code ArenaClientParts}, on a client only.
 */
public final class JungleClientParts
{
    private JungleClientParts()
    {
    }

    public static void register(final IEventBus modBus)
    {
        GimmickFx.register(JungleGimmick.FX_CHANNEL, JungleFx::onFx);
        NeoForge.EVENT_BUS.addListener(ClientTickEvent.Post.class, JungleFx::onTick);
        NeoForge.EVENT_BUS.addListener(ViewportEvent.ComputeFogColor.class, JungleFx::onFogColor);
    }
}
