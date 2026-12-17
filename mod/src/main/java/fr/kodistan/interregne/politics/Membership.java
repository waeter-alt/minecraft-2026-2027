package fr.kodistan.interregne.politics;

import com.minecolonies.api.colony.IColony;
import com.minecolonies.api.colony.IColonyManager;
import com.minecolonies.api.colony.permissions.Action;
import com.minecolonies.api.colony.permissions.IPermissions;
import com.minecolonies.api.colony.permissions.Rank;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.player.Player;
import org.jetbrains.annotations.Nullable;

import java.util.Collection;
import java.util.Comparator;
import java.util.List;
import java.util.UUID;

/**
 * The one definition of "this player's colony" for Influence: every member earns for it and may spend from it.
 * Kept apart from {@code ImperialBank.colonyOf}, which still serves gold, sieges and respawn.
 */
public final class Membership
{
    public static final String REFUSED_INTENDANCE = "Seuls les membres de la colonie peuvent régler l'intendance : l'Influence est celle de la colonie.";
    public static final String REFUSED_WAR = "Seuls les membres de la colonie peuvent déclarer une guerre en son nom.";

    private Membership()
    {
    }

    /**
     * A member is registered in the colony, not hostile, and has hut access (owner, officer and friend by default).
     * Registration is checked first: MineColonies gives an unknown UUID the Neutral rank, which may have hut access.
     */
    public static boolean isMember(final IColony colony, final UUID player)
    {
        final IPermissions perms = colony.getPermissions();
        if (!perms.getPlayers().containsKey(player))
        {
            return false;
        }
        final Rank rank = perms.getRank(player);
        if (rank == null || rank == perms.getRankHostile() || rank.isHostile())
        {
            return false;
        }
        return perms.hasPermission(rank, Action.ACCESS_HUTS);
    }

    public static boolean isMember(final IColony colony, final Player player)
    {
        return isMember(colony, player.getUUID());
    }

    /**
     * The colony this player owns, else one where they are a member; the lowest id wins a tie so the answer never wanders.
     */
    @Nullable
    public static IColony colonyOf(final Collection<? extends IColony> colonies, final UUID player)
    {
        final Comparator<IColony> byId = Comparator.comparingInt(IColony::getID);
        final IColony owned = colonies.stream()
                                .filter(colony -> player.equals(colony.getPermissions().getOwner()))
                                .min(byId)
                                .orElse(null);
        if (owned != null)
        {
            return owned;
        }
        return colonies.stream().filter(colony -> isMember(colony, player)).min(byId).orElse(null);
    }

    /**
     * Searches the Overworld's colonies wherever the player stands, so arenas and dungeons keep the same key
     * as wars, alliances and {@code ColonyGone}. A colony founded in another dimension has no Influence.
     */
    @Nullable
    public static IColony colonyOf(final MinecraftServer server, final UUID player)
    {
        // An admin in test player mode plays the town he founded as a test, not his own older one (admin/AdminData)
        final int reference = fr.kodistan.interregne.admin.AdminData.get(server).referenceOf(player);
        if (reference >= 0)
        {
            final IColony test = IColonyManager.getInstance().getColonyByWorld(reference, server.overworld());
            if (test != null && isMember(test, player))
            {
                return test;
            }
        }
        return colonyOf(overworldColonies(server), player);
    }

    public static List<IColony> overworldColonies(final MinecraftServer server)
    {
        return IColonyManager.getInstance().getColonies(server.overworld());
    }

    public static List<ServerPlayer> onlineMembers(final Collection<? extends ServerPlayer> players, final IColony colony)
    {
        return players.stream().filter(player -> isMember(colony, player.getUUID())).map(player -> (ServerPlayer) player).toList();
    }

    public static List<ServerPlayer> onlineMembers(final MinecraftServer server, final IColony colony)
    {
        return onlineMembers(server.getPlayerList().getPlayers(), colony);
    }
}
