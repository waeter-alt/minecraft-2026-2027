package fr.kodistan.interregne.client.ui;

import fr.kodistan.interregne.InterregneMod;
import fr.kodistan.interregne.client.tutorial.BubblePlacement;
import fr.kodistan.interregne.client.tutorial.Bulle;
import fr.kodistan.interregne.client.tutorial.Conseils;
import net.minecraft.client.Minecraft;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.RenderTooltipEvent;
import org.jetbrains.annotations.Nullable;

/**
 * No tooltip over what the tutorial lights: the element it asks to click, and its bubble. In naif-1 (image 76) the mine's
 * tooltip on « Ramasser » covered the very button and the bubble that pointed at it. Any screen, since tooltips all go
 * through GuiGraphics.renderTooltip; the box is the one the tutorial drew on the previous frame.
 */
@EventBusSubscriber(modid = InterregneMod.MODID, value = Dist.CLIENT)
public final class InfobullesSousLeTuto
{
    private InfobullesSousLeTuto()
    {
    }

    @SubscribeEvent
    public static void onTooltip(final RenderTooltipEvent.Pre event)
    {
        final Minecraft minecraft = Minecraft.getInstance();
        if (minecraft.screen == null)
        {
            return;
        }
        final Bulle.Rendu rendu = Conseils.dernierRendu(minecraft.screen);
        final double x = minecraft.mouseHandler.xpos() * minecraft.getWindow().getGuiScaledWidth() / minecraft.getWindow().getScreenWidth();
        final double y = minecraft.mouseHandler.ypos() * minecraft.getWindow().getGuiScaledHeight() / minecraft.getWindow().getScreenHeight();
        if (masquee(rendu.cible(), rendu.bulle(), x, y))
        {
            event.setCanceled(true);
        }
    }

    /** Whether a tooltip asked with the mouse there is dropped: the mouse is on the lit element or on the bubble. */
    static boolean masquee(@Nullable final BubblePlacement.Box cible, @Nullable final BubblePlacement.Box bulle, final double x, final double y)
    {
        return cible != null && cible.contains(x, y) || bulle != null && bulle.contains(x, y);
    }
}
