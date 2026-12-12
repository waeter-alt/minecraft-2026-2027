package fr.kodistan.interregne.arena;

import com.minecolonies.api.colony.IColony;
import com.minecolonies.api.colony.IColonyManager;
import com.minecolonies.api.colony.permissions.Rank;
import fr.kodistan.interregne.network.ArenaCampsPayload;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.neoforged.neoforge.network.PacketDistributor;
import org.jetbrains.annotations.Nullable;

import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import java.util.function.Function;

/**
 * A player's colony in the arena (mod/docs/mode-pvp.md, 3.7). Read once, at the entry, in the Overworld where the
 * colonies live (an arena dimension has none): the colony they own, else one where their rank manages the colony
 * (officer, or a custom rank of the "Gestion" kind). Never {@code isColonyMember}: MineColonies answers true for anyone
 * on the permission list, friend, neutral and hostile included. Kept for the whole session: everything in the arena
 * reads it through {@link #colonyOf}.
 */
public final class ArenaCamps
{
    private static final Function<ServerPlayer, IColony> OVERWORLD = player -> {
        final ServerLevel overworld = player.server.overworld();
        final IColonyManager manager = IColonyManager.getInstance();
        return pick(player, manager.getIColonyByOwner(overworld, player), manager.getColonies(overworld));
    };

    private static volatile Function<ServerPlayer, IColony> resolver = OVERWORLD;

    private static final Map<UUID, Integer> SESSIONS = new ConcurrentHashMap<>();

    private ArenaCamps()
    {
    }

    /** The owned colony, else the first one where the player's rank manages the colony. */
    @Nullable
    public static IColony pick(final ServerPlayer player, @Nullable final IColony owned, final List<IColony> colonies)
    {
        if (owned != null)
        {
            return owned;
        }
        return colonies.stream().filter(colony -> {
            final Rank rank = colony.getPermissions().getRank(player);
            return rank != null && rank.isColonyManager();
        }).findFirst().orElse(null);
    }

    /** GameTests: colonies that MineColonies does not know of (null puts the Overworld lookup back). */
    public static void setResolver(@Nullable final Function<ServerPlayer, IColony> testResolver)
    {
        resolver = testResolver == null ? OVERWORLD : testResolver;
    }

    /** The colony read now, for an entry. */
    @Nullable
    static IColony resolve(final ServerPlayer player)
    {
        return resolver.apply(player);
    }

    static void start(final UUID player, final int colony)
    {
        SESSIONS.put(player, colony);
    }

    static void end(final UUID player)
    {
        SESSIONS.remove(player);
    }

    /** The colony id of an arena player, null without a session or without a colony. */
    @Nullable
    public static Integer colonyOf(final ServerPlayer player)
    {
        final Integer colony = SESSIONS.get(player.getUUID());
        return colony == null || colony < 0 ? null : colony;
    }

    /** Whether the player is in an arena game: their colony is the session's, whatever {@link #colonyOf} says. */
    public static boolean hasSession(final ServerPlayer player)
    {
        return SESSIONS.containsKey(player.getUUID());
    }

    /** Both in an arena game, for the same colony. */
    public static boolean sameColony(final ServerPlayer one, final ServerPlayer other)
    {
        final Integer colony = colonyOf(one);
        return colony != null && colony.equals(colonyOf(other));
    }

    /**
     * Whether {@code self} sees {@code other} outlined, from the colonies the client received ({@code camps}, empty out
     * of the arena): another living player of the same colony, never one without colony nor a dead one.
     */
    public static boolean outlined(final Map<UUID, Integer> camps, final UUID self, final UUID other, @Nullable final String otherTeam)
    {
        if (self.equals(other))
        {
            return false;
        }
        final Integer own = camps.get(self);
        return own != null && own >= 0 && own.equals(camps.get(other)) && !ArenaTeams.DEAD.equals(otherTeam);
    }

    /**
     * Every arena player's colony to every arena player (for the outline seen by one's own colony), and nothing to
     * {@code leaving}, who no longer sees anyone's.
     */
    static void broadcast(final MinecraftServer server, @Nullable final ServerPlayer leaving)
    {
        final ArenaCampsPayload payload = new ArenaCampsPayload(new HashMap<>(SESSIONS));
        for (final ServerPlayer player : server.getPlayerList().getPlayers())
        {
            if (SESSIONS.containsKey(player.getUUID()))
            {
                PacketDistributor.sendToPlayer(player, payload);
            }
        }
        if (leaving != null)
        {
            PacketDistributor.sendToPlayer(leaving, new ArenaCampsPayload(Map.of()));
        }
    }
}
