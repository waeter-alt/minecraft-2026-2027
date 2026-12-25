package fr.kodistan.interregne.client.hud;

import fr.kodistan.interregne.InterregneMod;
import net.minecraft.client.Minecraft;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.CustomizeGuiOverlayEvent;

/**
 * The chat ends 40 pixels above the bottom of the screen, as if nothing stood over the hearts: at a large interface scale it is
 * wide enough to be written across the armour row (the summary read on waking up). There, it ends above it.
 */
@EventBusSubscriber(modid = InterregneMod.MODID, value = Dist.CLIENT)
public final class ChatAuDessus
{
    private static final int DEMI_BARRE = 91;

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
