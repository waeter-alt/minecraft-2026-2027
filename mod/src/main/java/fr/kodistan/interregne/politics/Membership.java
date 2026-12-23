package fr.kodistan.interregne.politics;

import com.minecolonies.api.colony.IColony;
import com.minecolonies.api.colony.IColonyManager;
import com.minecolonies.api.colony.permissions.ColonyPlayer;
import com.minecolonies.api.colony.permissions.IPermissions;
import com.minecolonies.api.colony.permissions.Rank;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.player.Player;
import org.jetbrains.annotations.Nullable;

import java.util.Collection;
import java.util.Comparator;
import java.util.List;
import java.util.Map;
import java.util.UUID;

/**
 * The one definition of "this player's town" (mod/docs, lot « membres de ville »): at most {@link #MAX} members, the
 * Owner and Officer ranks of MineColonies, all of them leaders (diplomacy, treasury, appearance, invitations).
 * {@code ImperialBank.colonyOf} delegates here.
 */
public final class Membership
{
    public static final String REFUSED_INTENDANCE = "Seuls les membres de la ville peuvent régler l'intendance : l'Influence est celle de la ville.";
    public static final String REFUSED_WAR = "Seuls les membres de la ville peuvent déclarer une guerre en son nom.";

    private Membership()
    {
    }

    /** A town has this many player places, all of them leaders, unless the admins gave it more or fewer ({@code MembresData.places}). */
    public static final int MAX = 2;

    /** Name MineColonies gives the stand-in owner of an abandoned colony ({@code Permissions.setOwnerAbandoned}). */
    public static final String ABANDONED_OWNER = "[abandoned]";

    /**
     * A member holds MineColonies' Owner or Officer rank, and is not the stand-in owner of an abandoned colony.
     * Friends, neutrals, hostiles and custom ranks are not members (no town creates them any more).
     */
    public static boolean isMember(final IColony colony, final UUID player)
    {
        if (player == null)
        {
            return false;
        }
        final IPermissions perms = colony.getPermissions();
        final ColonyPlayer entry = perms.getPlayers().get(player);
        if (entry == null || ABANDONED_OWNER.equals(entry.getName()))
        {
            return false;
        }
        final Rank rank = entry.getRank();
        return rank != null && (rank.getId() == IPermissions.OWNER_RANK_ID || rank.getId() == IPermissions.OFFICER_RANK_ID);
    }

    /** The members, the technical owner first (never shown as such), then by name. */
    public static List<ColonyPlayer> members(final IColony colony)
    {
        final IPermissions perms = colony.getPermissions();
        return perms.getPlayers().entrySet().stream()
                 .filter(e -> isMember(colony, e.getKey()))
                 .map(Map.Entry::getValue)
                 .sorted(Comparator.comparingInt((ColonyPlayer p) -> p.getRank().getId()).thenComparing(ColonyPlayer::getName))
                 .toList();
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
