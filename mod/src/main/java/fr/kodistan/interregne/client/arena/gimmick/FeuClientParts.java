package fr.kodistan.interregne.client.arena.gimmick;

import fr.kodistan.interregne.arena.gimmick.FeuGimmick;
import fr.kodistan.interregne.arena.gimmick.FeuParts;
import fr.kodistan.interregne.client.arena.GimmickFx;
import net.minecraft.client.renderer.entity.ThrownItemRenderer;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.neoforge.client.event.ClientTickEvent;
import net.neoforged.neoforge.client.event.EntityRenderersEvent;
import net.neoforged.neoforge.client.event.ViewportEvent;
import net.neoforged.neoforge.common.NeoForge;

/**
 * Client side of the gimmick of Le Feu: the lava bomb drawn with its item model (big, full bright), the shadows and
 * the shake of the Eruption ({@code GimmickFx} channel {@code feu}, {@link FeuFx}). Called once from
 * {@code ArenaClientParts}, on a client only.
 */
public final class FeuClientParts
{
    /** The bomb's size against an item on the ground. */
    private static final float BOMB_SCALE = 2.2F;

    private FeuClientParts()
    {
    }

    public static void register(final IEventBus modBus)
    {
        modBus.addListener(EntityRenderersEvent.RegisterRenderers.class,
          event -> event.registerEntityRenderer(FeuParts.LAVA_BOMB.get(), context -> new ThrownItemRenderer<>(context, BOMB_SCALE, true)));
        GimmickFx.register(FeuGimmick.FX_CHANNEL, FeuFx::onFx);
        NeoForge.EVENT_BUS.addListener(ClientTickEvent.Post.class, FeuFx::onTick);
        NeoForge.EVENT_BUS.addListener(ViewportEvent.ComputeFogColor.class, FeuFx::onFogColor);
        NeoForge.EVENT_BUS.addListener(ViewportEvent.ComputeCameraAngles.class, FeuFx::onCamera);
    }
}
