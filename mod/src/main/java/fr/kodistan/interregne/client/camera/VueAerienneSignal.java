package fr.kodistan.interregne.client.camera;

import fr.kodistan.interregne.InterregneMod;
import fr.kodistan.interregne.network.VueAeriennePayload;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.ClientTickEvent;
import net.neoforged.neoforge.client.event.ScreenEvent;
import net.neoforged.neoforge.network.PacketDistributor;

/**
 * Tells the server the view from above is open, every second while it is, and once when it closes. A blow that still gets
 * through (a war, a fight just left) reddens the edges of the screen: the player's own body is out of the picture.
 */
@EventBusSubscriber(modid = InterregneMod.MODID, value = Dist.CLIENT)
public final class VueAerienneSignal
{
    private static final int RYTHME = 20;
    private static final int BORD = 6;

    private static boolean dite;
    private static int ticks;

    private VueAerienneSignal()
    {
    }

    @SubscribeEvent
    public static void onClientTick(final ClientTickEvent.Post event)
    {
        final Minecraft minecraft = Minecraft.getInstance();
        if (minecraft.player == null || minecraft.getConnection() == null)
        {
            dite = false;
            return;
        }
        final boolean ouverte = AerialCamera.active();
        if (ouverte ? !dite || ++ticks >= RYTHME : dite)
        {
            ticks = 0;
            PacketDistributor.sendToServer(new VueAeriennePayload(ouverte));
        }
        dite = ouverte;
    }

    @SubscribeEvent
    public static void onScreen(final ScreenEvent.Render.Post event)
    {
        final Minecraft minecraft = Minecraft.getInstance();
        if (minecraft.player == null || minecraft.player.hurtTime <= 0 || !AerialCamera.active())
        {
            return;
        }
        final GuiGraphics g = event.getGuiGraphics();
        final int w = event.getScreen().width;
        final int h = event.getScreen().height;
        final int rouge = 0xA0C0281E;
        g.fill(0, 0, w, BORD, rouge);
        g.fill(0, h - BORD, w, h, rouge);
        g.fill(0, BORD, BORD, h - BORD, rouge);
        g.fill(w - BORD, BORD, w, h - BORD, rouge);
    }
}
