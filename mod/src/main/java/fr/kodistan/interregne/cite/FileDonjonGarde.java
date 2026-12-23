package fr.kodistan.interregne.cite;

import fr.kodistan.interregne.InterregneMod;
import fr.kodistan.interregne.cite.eglise.PortalService;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.event.entity.living.LivingDeathEvent;
import net.neoforged.neoforge.event.entity.player.PlayerEvent;

/**
 * A dungeon's line holds only players still in the city's world and alive (CIT-06): the line sends everybody once the dungeon
 * opens, and a player who had gone into an arena or a siege since was pulled out of it mid-fight, while a dead one was dropped
 * without a word. Leaving the dimension or dying takes the player out of the line, with a line saying so.
 */
@EventBusSubscriber(modid = InterregneMod.MODID)
public final class FileDonjonGarde
{
    private FileDonjonGarde()
    {
    }

    @SubscribeEvent
    public static void onChangedDimension(final PlayerEvent.PlayerChangedDimensionEvent event)
    {
        if (event.getEntity() instanceof final ServerPlayer player && PortalService.QUEUES.leave(player.getUUID()))
        {
            player.displayClientMessage(Component.literal("Tu as quitté la cité : tu n'es plus en file pour le donjon."), false);
        }
    }

    @SubscribeEvent
    public static void onDeath(final LivingDeathEvent event)
    {
        if (event.getEntity() instanceof final ServerPlayer player && PortalService.QUEUES.leave(player.getUUID()))
        {
            player.displayClientMessage(Component.literal("Tu es mort : tu n'es plus en file pour le donjon."), false);
        }
    }
}
