package fr.kodistan.interregne.client.arena.gimmick;

import fr.kodistan.interregne.arena.gimmick.CroissantGimmick;
import fr.kodistan.interregne.client.arena.GimmickFx;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.neoforge.client.event.ClientTickEvent;
import net.neoforged.neoforge.client.event.ViewportEvent;
import net.neoforged.neoforge.common.NeoForge;

/**
 * Client side of the gimmick of Croissant de glace: the Blizzard's fog, sky and snow, and the warm flash of the Feu de la
 * tour ({@code GimmickFx} channel {@code croissant}), all in {@link GlaceFx}. Called once from {@code ArenaClientParts},
 * on a client only.
 */
public final class CroissantClientParts
{
    private CroissantClientParts()
    {
    }

    public static void register(final IEventBus modBus)
    {
        GimmickFx.register(CroissantGimmick.FX_CHANNEL, GlaceFx::onFx);
        NeoForge.EVENT_BUS.addListener(ClientTickEvent.Post.class, GlaceFx::onTick);
        NeoForge.EVENT_BUS.addListener(ViewportEvent.RenderFog.class, GlaceFx::onFog);
        NeoForge.EVENT_BUS.addListener(ViewportEvent.ComputeFogColor.class, GlaceFx::onFogColor);
    }
}
