package fr.kodistan.interregne.politics;

import com.minecolonies.api.colony.IColony;
import com.minecolonies.api.colony.IColonyManager;
import fr.kodistan.interregne.InterregneMod;
import fr.kodistan.interregne.network.InfluenceSyncPayload;
import net.minecraft.core.HolderLookup;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.level.saveddata.SavedData;
import net.neoforged.neoforge.network.PacketDistributor;

import java.util.AbstractMap;
import java.util.Collection;
import java.util.Comparator;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.function.IntToLongFunction;

/**
 * Political weight of each colony, saved with the world and keyed by Overworld colony id. Never negative.
 * Every member earns for their colony and may spend from it ({@link Membership}); a player without a colony has none.
 * The store does not check that an id exists: commands and the throne validate the ids they are given.
 */
public final class Influence extends SavedData
{
    private static final String NAME = "interregne_influence";
    private static final String TAG = "colonies";

    /**
     * One line of the colony ranking.
     */
    public record Standing(int id, String name, long influence)
    {
    }

    private final Map<Integer, Long> points = new HashMap<>();

    private static Influence data(final MinecraftServer server)
    {
        return server.overworld().getDataStorage().computeIfAbsent(new Factory<>(Influence::new, Influence::load, null), NAME);
    }

    // ---- store, pure and tested by JUnit ----

    long balance(final int colony)
    {
        return points.getOrDefault(colony, 0L);
    }

    /**
     * Add, or remove when negative, down to zero.
     *
     * @return the new balance.
     */
    long credit(final int colony, final long amount)
    {
        final long before = balance(colony);
        final long after = Math.max(0, before + amount);
        if (after != before)
        {
            points.put(colony, after);
            setDirty();
        }
        return after;
    }

    /**
     * All or nothing: false, changing nothing, when the balance is too low or the amount negative.
     */
    boolean take(final int colony, final long amount)
    {
        if (amount < 0 || balance(colony) < amount)
        {
            return false;
        }
        credit(colony, -amount);
        return true;
    }

    boolean drop(final int colony)
    {
        if (points.remove(colony) != null)
        {
            setDirty();
            return true;
        }
        return false;
    }

    Map<Integer, Long> of()
    {
        return Map.copyOf(points);
    }

    // ---- by colony ----

    public static long get(final MinecraftServer server, final int colony)
    {
        return data(server).balance(colony);
    }

    /**
     * Grant Influence to a colony (a negative amount removes it, down to zero) and tell its online members.
     *
     * @return the new Influence.
     */
    public static long add(final MinecraftServer server, final int colony, final long amount, final String reason)
    {
        final Influence data = data(server);
        final long before = data.balance(colony);
        final long after = data.credit(colony, amount);
        if (after != before)
        {
            InterregneMod.LOGGER.info("Influence of colony {}: {} -> {} ({})", colony, before, after, reason);
            syncMembers(server, colony, after, after - before);
        }
        return after;
    }

    /**
     * Take Influence away, never going below zero.
     *
     * @return how much was actually removed.
     */
    public static long remove(final MinecraftServer server, final int colony, final long amount, final String reason)
    {
        final long before = get(server, colony);
        return before - add(server, colony, -Math.max(0, amount), reason);
    }

    /**
     * Spend all or nothing.
     *
     * @return false, changing nothing, when the colony has too little.
     */
    public static boolean trySpend(final MinecraftServer server, final int colony, final long amount, final String reason)
    {
        final Influence data = data(server);
        final long before = data.balance(colony);
        if (!data.take(colony, amount))
        {
            return false;
        }
        if (amount != 0)
        {
            InterregneMod.LOGGER.info("Influence of colony {}: {} -> {} ({})", colony, before, before - amount, reason);
            syncMembers(server, colony, before - amount, -amount);
        }
        return true;
    }

    /**
     * Drop the reserve of a colony that no longer exists: it is lost with the colony.
     */
    public static void forget(final MinecraftServer server, final int colony)
    {
        if (data(server).drop(colony))
        {
            InterregneMod.LOGGER.info("Influence of colony {} forgotten: the colony is gone", colony);
        }
    }

    public static Set<Integer> colonyIds(final MinecraftServer server)
    {
        return Set.copyOf(data(server).points.keySet());
    }

    // ---- by player: their colony's reserve ----

    public static long ofPlayer(final MinecraftServer server, final UUID player)
    {
        return ofPlayer(server, Membership.overworldColonies(server), player);
    }

    /**
     * The Influence of the player's colony, 0 without a colony.
     */
    public static long ofPlayer(final MinecraftServer server, final Collection<? extends IColony> colonies, final UUID player)
    {
        final IColony colony = Membership.colonyOf(colonies, player);
        return colony == null ? 0 : get(server, colony.getID());
    }

    public static long giveToColonyOf(final MinecraftServer server, final UUID player, final long amount, final String reason)
    {
        return giveToColonyOf(server, Membership.overworldColonies(server), player, amount, reason);
    }

    /**
     * Credit the player's colony. A player without a colony earns nothing: the gain is lost.
     *
     * @return how much the colony actually received (0 without a colony).
     */
    public static long giveToColonyOf(final MinecraftServer server, final Collection<? extends IColony> colonies, final UUID player, final long amount, final String reason)
    {
        final IColony colony = Membership.colonyOf(colonies, player);
        if (colony == null || amount <= 0)
        {
            return 0;
        }
        final long before = get(server, colony.getID());
        return add(server, colony.getID(), amount, reason) - before;
    }

    public static boolean trySpendFromColonyOf(final MinecraftServer server, final UUID player, final long amount, final String reason)
    {
        return trySpendFromColonyOf(server, Membership.overworldColonies(server), player, amount, reason);
    }

    /**
     * A member spends from their colony, all or nothing; refused without a colony.
     */
    public static boolean trySpendFromColonyOf(final MinecraftServer server, final Collection<? extends IColony> colonies, final UUID player, final long amount, final String reason)
    {
        final IColony colony = Membership.colonyOf(colonies, player);
        return colony != null && trySpend(server, colony.getID(), amount, reason);
    }

    // ---- ranking and sync ----

    public static List<Standing> ranking(final MinecraftServer server, final Collection<? extends IColony> colonies)
    {
        final Influence data = data(server);
        return ranking(colonies, data::balance);
    }

    /**
     * Every colony given, those at zero included, highest Influence first, then by name.
     */
    public static List<Standing> ranking(final Collection<? extends IColony> colonies, final IntToLongFunction influence)
    {
        return colonies.stream()
                 .map(colony -> new Standing(colony.getID(), colony.getName(), influence.applyAsLong(colony.getID())))
                 .sorted(Comparator.comparingLong(Standing::influence).reversed().thenComparing(Standing::name))
                 .toList();
    }

    /**
     * Send a player their colony's Influence (0 and colony -1 without one), e.g. on login.
     */
    public static void sync(final ServerPlayer player)
    {
        final IColony colony = Membership.colonyOf(player.server, player.getUUID());
        final long value = colony == null ? 0 : get(player.server, colony.getID());
        PacketDistributor.sendToPlayer(player, new InfluenceSyncPayload(value, 0, colony == null ? -1 : colony.getID()));
    }

    private static void syncMembers(final MinecraftServer server, final int colonyId, final long value, final long delta)
    {
        final IColony colony = IColonyManager.getInstance().getColonyByWorld(colonyId, server.overworld());
        if (colony == null)
        {
            return;
        }
        for (final ServerPlayer member : Membership.onlineMembers(server, colony))
        {
            PacketDistributor.sendToPlayer(member, new InfluenceSyncPayload(value, delta, colonyId));
        }
    }

    // ---- old player-keyed calls, kept only until every caller moves to the colony API ----

    @Deprecated(forRemoval = true)
    public static long get(final MinecraftServer server, final UUID player)
    {
        return ofPlayer(server, player);
    }

    @Deprecated(forRemoval = true)
    public static long add(final MinecraftServer server, final UUID player, final long amount, final String reason)
    {
        final IColony colony = Membership.colonyOf(server, player);
        return colony == null ? 0 : add(server, colony.getID(), amount, reason);
    }

    @Deprecated(forRemoval = true)
    public static long remove(final MinecraftServer server, final UUID player, final long amount, final String reason)
    {
        final IColony colony = Membership.colonyOf(server, player);
        return colony == null ? 0 : remove(server, colony.getID(), amount, reason);
    }

    /**
     * Colony owners with their colony's Influence, for callers not yet moved to {@link #ranking(MinecraftServer, Collection)}.
     */
    @Deprecated(forRemoval = true)
    public static List<Map.Entry<UUID, Long>> ranking(final MinecraftServer server)
    {
        return ranking(server, Membership.overworldColonies(server)).stream()
                 .map(standing -> {
                     final IColony colony = IColonyManager.getInstance().getColonyByWorld(standing.id(), server.overworld());
                     final UUID owner = colony == null ? null : colony.getPermissions().getOwner();
                     return owner == null ? null : (Map.Entry<UUID, Long>) new AbstractMap.SimpleImmutableEntry<>(owner, standing.influence());
                 })
                 .filter(entry -> entry != null)
                 .toList();
    }

    // ---- save ----

    @Override
    public CompoundTag save(final CompoundTag tag, final HolderLookup.Provider provider)
    {
        final CompoundTag list = new CompoundTag();
        points.forEach((colony, amount) -> list.putLong(Integer.toString(colony), amount));
        tag.put(TAG, list);
        return tag;
    }

    /**
     * Older worlds kept a "points" tag per player: it is ignored, worlds are recreated.
     */
    static Influence load(final CompoundTag tag, final HolderLookup.Provider provider)
    {
        final Influence data = new Influence();
        final CompoundTag list = tag.getCompound(TAG);
        for (final String key : list.getAllKeys())
        {
            try
            {
                data.points.put(Integer.parseInt(key), Math.max(0, list.getLong(key)));
            }
            catch (final NumberFormatException ignored)
            {
                // Not a colony id: skip it rather than refuse the whole world
            }
        }
        return data;
    }
}
