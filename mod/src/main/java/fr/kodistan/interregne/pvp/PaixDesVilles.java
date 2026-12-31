package fr.kodistan.interregne.pvp;

import com.minecolonies.api.colony.IColony;
import com.minecolonies.api.colony.IColonyManager;
import com.minecolonies.api.colony.permissions.Action;
import fr.kodistan.interregne.InterregneMod;
import fr.kodistan.interregne.arena.ArenaDimensions;
import fr.kodistan.interregne.politics.Membership;
import fr.kodistan.interregne.war.WarAssaults;
import net.minecraft.ChatFormatting;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.player.Player;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.event.entity.living.LivingIncomingDamageEvent;

/**
 * No fight between players in someone else's town outside an assault. MineColonies refuses the gesture (sword, bow drawn on
 * its lands) and not the harm: a spell, or an arrow shot from beyond the border, still wounded. Out of the towns PvP is open.
 */
@EventBusSubscriber(modid = InterregneMod.MODID)
public final class PaixDesVilles
{
    private PaixDesVilles()
    {
    }

    /** Whether the town either of them stands in forbids {@code from} to harm {@code to}. */
    public static boolean protege(final ServerPlayer from, final ServerPlayer to)
    {
        return from != to && !ArenaDimensions.isArena(to.level()) && (refuse(from, to, from) || refuse(from, to, to));
    }

    private static boolean refuse(final ServerPlayer from, final ServerPlayer to, final Player la)
    {
        final IColony ville = IColonyManager.getInstance().getColonyByPosFromWorld(la.level(), la.blockPosition());
        return ville != null && !Membership.isMember(ville, from) && !ville.getPermissions().hasPermission(from, Action.ATTACK_ENTITY)
                 && !WarAssaults.adversaires(from, to, ville);
    }

    @SubscribeEvent
    public static void onIncomingDamage(final LivingIncomingDamageEvent event)
    {
        if (event.getEntity() instanceof ServerPlayer to && event.getSource().getEntity() instanceof ServerPlayer from && protege(from, to))
        {
            event.setCanceled(true);
            from.displayClientMessage(Component.literal("Pas de combat dans cette ville hors d'un assaut").withStyle(ChatFormatting.GRAY), true);
        }
    }
}
