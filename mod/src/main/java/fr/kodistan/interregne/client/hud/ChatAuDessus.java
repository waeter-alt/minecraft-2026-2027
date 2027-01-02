package fr.kodistan.interregne.client.hud;

import fr.kodistan.interregne.InterregneMod;
import fr.kodistan.interregne.client.arena.ClientArena;
import fr.kodistan.interregne.client.rpg.barre.BoiteSorts;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.screens.ChatScreen;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.CustomizeGuiOverlayEvent;

/**
 * The chat ends 40 pixels above the bottom of the screen, as if nothing stood over the hearts: at a large interface scale it is
 * wide enough to be written across the armour row (the summary read on waking up). There, it ends above it. In an arena the
 * spell bar stands right on that row (BarreSorts): where the chat reaches it, it ends above the bar.
 */
@EventBusSubscriber(modid = InterregneMod.MODID, value = Dist.CLIENT)
public final class ChatAuDessus
{
    private static final int DEMI_BARRE = 91;
    private static final int ECART = 4;

    private ChatAuDessus()
    {
    }

    @SubscribeEvent
    public static void onChat(final CustomizeGuiOverlayEvent.Chat event)
    {
        final Minecraft minecraft = Minecraft.getInstance();
        if (minecraft.gameMode == null || !minecraft.gameMode.canHurtPlayer())
        {
            return;
        }
        // 12: the chat's margins on both sides of its lines
        event.setPosY(bas(event.getPosY(), minecraft.gui.getChat().getWidth() + 12, minecraft.getWindow().getGuiScaledWidth(),
          minecraft.getWindow().getGuiScaledHeight(), Math.max(minecraft.gui.leftHeight, minecraft.gui.rightHeight)));
        final int[] sorts = ClientArena.inArena() && !(minecraft.screen instanceof ChatScreen) ? BoiteSorts.lire() : null;
        if (sorts != null && sorts[0] < minecraft.gui.getChat().getWidth() + 12)
        {
            event.setPosY(Math.min(event.getPosY(), BoiteSorts.haut() - ECART));
        }
    }

    /**
     * Where the chat ends.
     *
     * @param rangees the game's count of the rows drawn over the hotbar: where the next one would go
     */
    static int bas(final int voulu, final int largeurChat, final int width, final int height, final int rangees)
    {
        return largeurChat <= width / 2 - DEMI_BARRE ? voulu : Math.min(voulu, height - rangees + 9);
    }
}
