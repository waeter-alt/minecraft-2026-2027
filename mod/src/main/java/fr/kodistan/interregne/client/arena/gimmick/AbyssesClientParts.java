package fr.kodistan.interregne.client.arena.gimmick;

import fr.kodistan.interregne.arena.gimmick.AbyssesGimmick;
import fr.kodistan.interregne.client.arena.GimmickFx;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.neoforge.client.event.ClientTickEvent;
import net.neoforged.neoforge.client.event.ViewportEvent;
import net.neoforged.neoforge.common.NeoForge;

/**
 * Client side of the gimmick of Abysses: the Heart's flash, the Maelstrom's darker, closer water and its funnel, the
 * currents' tubes of bubbles ({@code GimmickFx} channel {@code abysses}, {@link AbyssesFx}). Called once from
 * {@code ArenaClientParts}, on a client only.
 */
public final class AbyssesClientParts
{
    private AbyssesClientParts()
    {
    }

    public static void register(final IEventBus modBus)
    {
        GimmickFx.register(AbyssesGimmick.FX, AbyssesFx::onFx);
        NeoForge.EVENT_BUS.addListener(ClientTickEvent.Post.class, AbyssesFx::onTick);
        NeoForge.EVENT_BUS.addListener(ViewportEvent.ComputeFogColor.class, AbyssesFx::onFogColor);
        NeoForge.EVENT_BUS.addListener(ViewportEvent.RenderFog.class, AbyssesFx::onRenderFog);
    }
}
