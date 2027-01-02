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
import org.jetbrains.annotations.Nullable;

/**
 * Two members of one town never hurt each other, wherever they are, war or not; an arena has its own sides. And no fight
 * between players in someone else's town outside an assault. MineColonies refuses the gesture (sword, bow drawn on
 * its lands) and not the harm: a spell, or an arrow shot from beyond the border, still wounded. Out of the towns PvP is open.
 */
@EventBusSubscriber(modid = InterregneMod.MODID)
public final class PaixDesVilles
{
    private PaixDesVilles()
    {
    }

    /** Whether their common town, or the town either of them stands in, forbids {@code from} to harm {@code to}. */
    public static boolean protege(final ServerPlayer from, final ServerPlayer to)
    {
        return refus(from, to) != null;
    }

    /** Why {@code from} may not harm {@code to}, or null when he may. */
    @Nullable
    private static String refus(final ServerPlayer from, final ServerPlayer to)
    {
        if (from == to || ArenaDimensions.isArena(to.level()))
        {
            return null;
        }
        if (memeVille(from, to))
        {
            return "Pas de combat entre membres d'une même ville";
        }
        return refuse(from, to, from) || refuse(from, to, to) ? "Pas de combat dans cette ville hors d'une bataille" : null;
    }

    private static boolean memeVille(final ServerPlayer from, final ServerPlayer to)
    {
        return Membership.overworldColonies(from.server).stream().anyMatch(ville -> Membership.isMember(ville, from) && Membership.isMember(ville, to));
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
        final String refus = event.getEntity() instanceof ServerPlayer to && event.getSource().getEntity() instanceof ServerPlayer from ? refus(from, to) : null;
        if (refus != null)
        {
            event.setCanceled(true);
            ((ServerPlayer) event.getSource().getEntity()).displayClientMessage(Component.literal(refus).withStyle(ChatFormatting.GRAY), true);
        }
    }
}
