package fr.kodistan.interregne.politics.membres;

import com.minecolonies.api.colony.IColony;
import fr.kodistan.interregne.InterregneMod;
import fr.kodistan.interregne.arena.ArenaDimensions;
import fr.kodistan.interregne.politics.Membership;
import fr.kodistan.interregne.war.AssaultRespawn;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.level.portal.DimensionTransition;
import net.minecraft.world.phys.Vec3;
import net.neoforged.bus.api.EventPriority;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.event.entity.player.PlayerRespawnPositionEvent;

/**
 * Whoever has a town comes back to life at its town hall, from its foundation on (Duncan, 24/12); the others at the
 * imperial city. Arenas and dungeons bring their own dead back themselves. An assault's own
 * rule ({@link AssaultRespawn}, later in the order) has the last word, and a bed slept in keeps its use.
 */
@EventBusSubscriber(modid = InterregneMod.MODID)
public final class RetourEnVille
{
    private RetourEnVille()
    {
    }

    @SubscribeEvent(priority = EventPriority.HIGH)
    public static void onRespawnPosition(final PlayerRespawnPositionEvent event)
    {
        if (!(event.getEntity() instanceof ServerPlayer player) || event.isFromEndFight() || ArenaDimensions.isArena(player.level())
              || Membres.donjon(player.level()) || litValide(player, event))
        {
            return;
        }
        final IColony ville = Membership.colonyOf(player.server, player.getUUID());
        if (ville == null || Membres.abandonnee(ville))
        {
            return;
        }
        final DimensionTransition avant = event.getDimensionTransition();
        event.setDimensionTransition(new DimensionTransition(player.server.overworld(), AssaultRespawn.standNear(player.server.overworld(), ville.getCenter()),
          Vec3.ZERO, avant.yRot(), avant.xRot(), DimensionTransition.DO_NOTHING));
    }

    /** A bed of his own, still standing. A night at the city's inn (a forced point) gives way to the town. */
    private static boolean litValide(final ServerPlayer player, final PlayerRespawnPositionEvent event)
    {
        return player.getRespawnPosition() != null && !player.isRespawnForced() && !event.getDimensionTransition().missingRespawnBlock();
    }
}
