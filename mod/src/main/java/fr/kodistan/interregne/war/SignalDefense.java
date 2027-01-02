package fr.kodistan.interregne.war;

import com.minecolonies.api.colony.IColony;
import com.minecolonies.api.colony.IColonyManager;
import com.minecolonies.api.entity.citizen.AbstractEntityCitizen;
import fr.kodistan.interregne.InterregneMod;
import fr.kodistan.interregne.network.SignalDefensePayload;
import fr.kodistan.interregne.politics.Membership;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.Entity;
import net.neoforged.neoforge.network.PacketDistributor;

import java.util.List;
import java.util.Set;
import java.util.UUID;

/**
 * The two calls of a town's defence ({@link DefenseVille}), told to the players: its guards draw up, its guards fall back.
 * <p>
 * The attacked town's members hear it wherever they are in that world. Everyone else with a side (allies, attackers) only
 * within {@link #PORTEE} blocks: who is not there can do nothing about it. An enemy is told the guards are drawn up once
 * they are, not while they walk. Someone without a side is told nothing. Each player once per call, even if he logs back in.
 */
final class SignalDefense
{
    static final int PORTEE = 160;

    private SignalDefense()
    {
    }

    /**
     * @param avertis who was already told of this very call; those told now are added
     * @param enPlace whether an enemy may be told too
     * @param ou      where the light goes, {@code front} the other place one may stand near to
     */
    static void appeler(final ServerLevel level, final int attaquante, final IColony ville, final SignalDefensePayload.Genre genre, final Set<UUID> avertis, final boolean enPlace,
      final BlockPos ou, final BlockPos front, final List<AbstractEntityCitizen> gardes)
    {
        final IColony assaillante = IColonyManager.getInstance().getColonyByWorld(attaquante, level);
        if (assaillante == null)
        {
            return;
        }
        int envois = 0;
        for (final ServerPlayer player : level.players())
        {
            if (player.connection == null || avertis.contains(player.getUUID()))
            {
                continue;
            }
            final Camps.Camp cote = CampsSync.camp(level.getServer(), assaillante, ville, player);
            if (cote == Camps.Camp.AUCUN || cote == Camps.Camp.ATTAQUE && !enPlace)
            {
                continue;
            }
            final boolean sien = cote == Camps.Camp.DEFENSE && Membership.isMember(ville, player);
            if (!sien && Math.min(player.blockPosition().distSqr(ou), player.blockPosition().distSqr(front)) > PORTEE * PORTEE)
            {
                continue;
            }
            avertis.add(player.getUUID());
            envois++;
            PacketDistributor.sendToPlayer(player, new SignalDefensePayload(genre, sien ? SignalDefensePayload.Camp.SIEN
              : cote == Camps.Camp.DEFENSE ? SignalDefensePayload.Camp.ALLIE : SignalDefensePayload.Camp.ENNEMI, ville.getName(), ou, gardes.stream().map(Entity::getId).toList()));
        }
        if (envois > 0)
        {
            InterregneMod.LOGGER.info("[défense] {} : signal {} à {} joueur(s), {} gardes", ville.getName(), genre, envois, gardes.size());
        }
    }
}
