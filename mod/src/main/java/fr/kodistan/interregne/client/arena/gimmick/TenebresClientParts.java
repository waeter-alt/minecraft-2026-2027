package fr.kodistan.interregne.client.arena.gimmick;

import fr.kodistan.interregne.InterregneMod;
import fr.kodistan.interregne.arena.gimmick.TenebresGimmick;
import fr.kodistan.interregne.client.arena.GimmickFx;
import net.minecraft.resources.ResourceLocation;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.neoforge.client.event.ClientTickEvent;
import net.neoforged.neoforge.client.event.RegisterGuiLayersEvent;
import net.neoforged.neoforge.client.event.RenderLevelStageEvent;
import net.neoforged.neoforge.client.event.ViewportEvent;
import net.neoforged.neoforge.common.NeoForge;

/**
 * Client side of the gimmick of Ténèbres: the waves of the noise, drawn through the walls, the flicker and the black of
 * the blackout (a veil under the HUD, a black fog), and the Flame's light around its carrier ({@link TenebresFx}).
 * Called once from {@code ArenaClientParts}, on a client only.
 */
public final class TenebresClientParts
{
    private TenebresClientParts()
    {
    }

    public static void register(final IEventBus modBus)
    {
        GimmickFx.register(TenebresGimmick.FX_CHANNEL, TenebresFx::onFx);
        NeoForge.EVENT_BUS.addListener(ClientTickEvent.Post.class, TenebresFx::onTick);
        NeoForge.EVENT_BUS.addListener(RenderLevelStageEvent.class, TenebresFx::onRender);
        NeoForge.EVENT_BUS.addListener(ViewportEvent.RenderFog.class, TenebresFx::onFog);
        NeoForge.EVENT_BUS.addListener(ViewportEvent.ComputeFogColor.class, TenebresFx::onFogColor);
        modBus.addListener(RegisterGuiLayersEvent.class, event -> event.registerBelowAll(
          ResourceLocation.fromNamespaceAndPath(InterregneMod.MODID, "arena_tenebres_veil"), TenebresFx::renderVeil));
    }
}
