package fr.kodistan.interregne.client;

import fr.kodistan.interregne.InterregneMod;
import net.minecraft.network.chat.contents.TranslatableContents;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.event.entity.player.ItemTooltipEvent;

/**
 * MineColonies' vegetables grow in any biome and are planted by hand (see the crop mixins): the lines of their tooltip
 * saying a biome is needed, or to ask a farmer, are no longer true and are dropped.
 */
@EventBusSubscriber(modid = InterregneMod.MODID, value = Dist.CLIENT)
public final class CropTooltip
{
    private static final String LINE = "com.minecolonies.core.item.crop.tooltip";

    private CropTooltip()
    {
    }

    @SubscribeEvent
    public static void onTooltip(final ItemTooltipEvent event)
    {
        event.getToolTip().removeIf(line -> line.getContents() instanceof TranslatableContents text
          && (text.getKey().equals(LINE) || text.getKey().startsWith(LINE + ".biome.")));
    }
}
