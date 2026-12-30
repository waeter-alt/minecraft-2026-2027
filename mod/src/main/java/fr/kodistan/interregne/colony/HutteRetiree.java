package fr.kodistan.interregne.colony;

import fr.kodistan.interregne.InterregneMod;
import net.minecraft.ChatFormatting;
import net.minecraft.network.chat.Component;
import net.minecraft.world.entity.player.Player;
import net.neoforged.bus.api.EventPriority;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.event.level.BlockEvent;

/**
 * The hut block of a building gone from the game ({@link BuildingUnlocks#RETIRES}) set down by hand, crafted or taken in
 * creative: refused, as the wand's placement is by SurvivalHandlerMixin.
 */
@EventBusSubscriber(modid = InterregneMod.MODID)
public final class HutteRetiree
{
    private HutteRetiree()
    {
    }

    @SubscribeEvent(priority = EventPriority.HIGH)
    public static void onPose(final BlockEvent.EntityPlaceEvent event)
    {
        if (BuildingUnlocks.retire(event.getPlacedBlock().getBlock()))
        {
            event.setCanceled(true);
            if (event.getEntity() instanceof final Player player)
            {
                player.displayClientMessage(Component.literal(BuildingUnlocks.RETIRE_REFUSAL).withStyle(ChatFormatting.RED), true);
            }
        }
    }
}
