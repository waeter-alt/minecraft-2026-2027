package fr.kodistan.interregne.client.arena.gimmick;

import fr.kodistan.interregne.InterregneMod;
import fr.kodistan.interregne.arena.gimmick.PiegeGimmick;
import fr.kodistan.interregne.client.arena.GimmickFx;
import net.minecraft.resources.ResourceLocation;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.neoforge.client.event.ClientTickEvent;
import net.neoforged.neoforge.client.event.RegisterGuiLayersEvent;
import net.neoforged.neoforge.client.event.RenderLevelStageEvent;
import net.neoforged.neoforge.client.event.ViewportEvent;
import net.neoforged.neoforge.common.NeoForge;

/**
 * Client side of the gimmick of Piège: the Surge's flickering cold light in the fog and its crackling screen (a layer
 * under every other, so under the crosshair and {@code GimmickHudLayer}), the slabs about to be struck by an arc, the
 * shadows of the presses about to fall ({@link PiegeFx}). Called once from {@code ArenaClientParts}, on a client only.
 */
public final class PiegeClientParts
{
    private PiegeClientParts()
    {
    }

    public static void register(final IEventBus modBus)
    {
        GimmickFx.register(PiegeGimmick.FX_CHANNEL, PiegeFx::onFx);
        NeoForge.EVENT_BUS.addListener(ClientTickEvent.Post.class, PiegeFx::onTick);
        NeoForge.EVENT_BUS.addListener(ViewportEvent.ComputeFogColor.class, PiegeFx::onFogColor);
        NeoForge.EVENT_BUS.addListener(RenderLevelStageEvent.class, PiegeFx::onRender);
        modBus.addListener(RegisterGuiLayersEvent.class, event -> event.registerBelowAll(
          ResourceLocation.fromNamespaceAndPath(InterregneMod.MODID, "arena_piege_static"), PiegeFx::renderStatic));
    }
}
