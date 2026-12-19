package fr.kodistan.interregne.client.hut.membres;

import fr.kodistan.interregne.InterregneMod;
import fr.kodistan.interregne.arena.ArenaDimensions;
import fr.kodistan.interregne.client.arena.ClientArena;
import fr.kodistan.interregne.client.build.BuildMode;
import fr.kodistan.interregne.client.camera.AerialCamera;
import net.minecraft.client.Minecraft;
import net.minecraft.resources.ResourceLocation;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.neoforge.client.event.ClientPlayerNetworkEvent;
import net.neoforged.neoforge.client.event.ClientTickEvent;
import net.neoforged.neoforge.client.event.RegisterGuiLayersEvent;
import net.neoforged.neoforge.client.event.ScreenEvent;
import net.neoforged.neoforge.common.NeoForge;

/** Client registration of the invitation letter and the notices: HUD layer, overlay on screens, the safe moment, leaving a world. */
public final class InvitationInit
{
    public static void init(final IEventBus modBus)
    {
        modBus.addListener(RegisterGuiLayersEvent.class,
          event -> event.registerAboveAll(ResourceLocation.fromNamespaceAndPath(InterregneMod.MODID, "membres_avis"), Avis::hud));
        NeoForge.EVENT_BUS.addListener(ScreenEvent.Render.Post.class, Avis::ecran);
        NeoForge.EVENT_BUS.addListener(ClientTickEvent.Post.class, event -> moment());
        NeoForge.EVENT_BUS.addListener(ClientPlayerNetworkEvent.LoggingOut.class, event -> Avis.vider());
    }

    /**
     * The server pushed the letter at a safe moment for it; here the client's own part: no screen open, not building,
     * not in the aerial camera, not in an arena, alive. Otherwise it waits.
     */
    private static void moment()
    {
        final Minecraft mc = Minecraft.getInstance();
        if (!ClientMembres.lettreAOuvrir() || mc.player == null || mc.level == null || mc.screen != null || mc.player.isDeadOrDying())
        {
            return;
        }
        if (BuildMode.active() || AerialCamera.active() || ClientArena.inArena() || ArenaDimensions.isArena(mc.level))
        {
            return;
        }
        LettreInvitation.ouvrir();
    }

    private InvitationInit()
    {
    }
}
