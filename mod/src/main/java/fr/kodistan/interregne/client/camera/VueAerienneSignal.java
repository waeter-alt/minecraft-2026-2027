package fr.kodistan.interregne.client.camera;

import fr.kodistan.interregne.InterregneMod;
import fr.kodistan.interregne.client.ui.ParchmentScreen;
import fr.kodistan.interregne.network.VueAeriennePayload;
import net.minecraft.Util;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.world.level.ChunkPos;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.ClientTickEvent;
import net.neoforged.neoforge.client.event.ScreenEvent;
import net.neoforged.neoforge.network.PacketDistributor;

/**
 * Tells the server the view from above is open and over which chunk, every second while it is, as it moves, and once when it closes. A blow that still gets
 * through (a war, or the catalogue, which stops no monster) reddens the edges of the screen: the player's own body is out of the picture.
 */
@EventBusSubscriber(modid = InterregneMod.MODID, value = Dist.CLIENT)
public final class VueAerienneSignal
{
    private static final int RYTHME = 20;
    /** Between two signals while the view moves. */
    private static final int EN_MARCHE = 4;
    private static final int BORD = 6;

    /** How long the edges stay red after a blow: one flash of half a second goes unnoticed. */
    private static final long ROUGE_MS = 2000;

    private static long frappeA = -ROUGE_MS;
    private static boolean dite;
    private static ChunkPos ditSur = ChunkPos.ZERO;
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
        if (minecraft.player.hurtTime > 0)
        {
            frappeA = Util.getMillis();
            // Seen from far across the town, the ground under him is not on his client and his body no longer ticks
            // (LocalPlayer.tick): the blow would never fade, nor its red edges
            if (!minecraft.level.hasChunkAt(minecraft.player.blockPosition()))
            {
                minecraft.player.hurtTime--;
            }
        }
        final boolean ouverte = AerialCamera.active();
        final ChunkPos sur = AerialCamera.foyer();
        if (ouverte ? !dite || ++ticks >= (sur.equals(ditSur) ? RYTHME : EN_MARCHE) : dite)
        {
            ticks = 0;
            ditSur = sur;
            PacketDistributor.sendToServer(new VueAeriennePayload(ouverte, sur.x, sur.z));
        }
        dite = ouverte;
    }

    @SubscribeEvent
    public static void onScreen(final ScreenEvent.Render.Post event)
    {
        final Minecraft minecraft = Minecraft.getInstance();
        final long depuis = Util.getMillis() - frappeA;
        if (minecraft.player == null || depuis >= ROUGE_MS || !AerialCamera.active() && !(event.getScreen() instanceof ParchmentScreen))
        {
            return;
        }
        final GuiGraphics g = event.getGuiGraphics();
        final int w = event.getScreen().width;
        final int h = event.getScreen().height;
        final int rouge = (int) (0xC0 * (ROUGE_MS - depuis) / ROUGE_MS) << 24 | 0xC0281E;
        g.fill(0, 0, w, BORD, rouge);
        g.fill(0, h - BORD, w, h, rouge);
        g.fill(0, BORD, BORD, h - BORD, rouge);
        g.fill(w - BORD, BORD, w, h - BORD, rouge);
    }
}
