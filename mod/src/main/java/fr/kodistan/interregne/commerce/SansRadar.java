package fr.kodistan.interregne.commerce;

import fr.kodistan.interregne.InterregneMod;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.event.entity.player.PlayerEvent;

/**
 * No radar for anyone, not even for a player who edits the files of their game: the server says « fair play » at each login,
 * the message Xaero's maps made a custom and Diorama obeys (its {@code ServerRules}). Not « no minimap »: that one would take
 * the ground of the kingdom map away too.
 */
@EventBusSubscriber(modid = InterregneMod.MODID)
public final class SansRadar
{
    public static final String FAIR_PLAY = "§f§a§i§r§x§a§e§r§o";

    private SansRadar()
    {
    }

    @SubscribeEvent
    public static void onLogin(final PlayerEvent.PlayerLoggedInEvent event)
    {
        if (event.getEntity() instanceof ServerPlayer player)
        {
            player.sendSystemMessage(Component.literal(FAIR_PLAY));
        }
    }
}
