package fr.kodistan.interregne.politics;

import com.minecolonies.api.colony.IColony;
import com.minecolonies.api.colony.IColonyManager;
import com.minecolonies.api.colony.permissions.Action;
import fr.kodistan.interregne.Config;
import fr.kodistan.interregne.economy.RegionalTreasury;
import fr.kodistan.interregne.garrison.Garrison;
import fr.kodistan.interregne.network.DiplomacyActionPayload;
import fr.kodistan.interregne.routes.AllianceRoad;
import fr.kodistan.interregne.routes.RouteRegistry;
import fr.kodistan.interregne.routes.WarRoad;
import fr.kodistan.interregne.war.WarAssaults;
import fr.kodistan.interregne.war.WarMarches;
import fr.kodistan.interregne.network.DiplomacySyncPayload;
import net.minecraft.core.HolderLookup;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.saveddata.SavedData;
import net.neoforged.neoforge.network.PacketDistributor;
import net.neoforged.neoforge.network.handling.IPayloadContext;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;

/**
 * The alliances between colonies, kept by colony id: Kodistan's own system, which stands in for MineColonies' rank-based
 * one. An alliance exists only once both sides agreed: one colony proposes, the other accepts. Either side may break it
 * or withdraw a proposal. Trade routes will hang on these pairs.
 */
public final class Alliances extends SavedData
{
    private static final String NAME = "interregne_alliances";
    static final String REFUSED_OUTSIDE_OVERWORLD = "Une ville hors de l'Overworld n'a ni Influence ni diplomatie : aucune action en son nom.";

    public static final int NONE = 0;
    public static final int ALLIED = 1;
    /** This colony proposed and waits for the answer. */
    public static final int SENT = 2;
    /** The other colony proposed to this one. */
    public static final int RECEIVED = 3;
    /** This colony declared war, the notice still runs. */
    public static final int WAR_OUT_NOTICE = 4;
    /** This colony is at war as the attacker. */
    public static final int WAR_OUT = 5;
    /** The other colony declared war on this one, the notice still runs. */
    public static final int WAR_IN_NOTICE = 6;
    /** The other colony is at war with this one as the attacker. */
    public static final int WAR_IN = 7;

    private final Set<Long> allied = new HashSet<>();
    /** Proposals as {@code from << 32 | to}. */
    private final Set<Long> proposals = new HashSet<>();
    /** Pairs that already earned the Influence of signing: once per pair, even after a break and a new alliance. */
    private final Set<Long> signed = new HashSet<>();
    /** Per allied pair, the game time from which the next day of alliance is counted. */
    private final java.util.Map<Long, Long> dayStart = new java.util.HashMap<>();

    public static Alliances get(final MinecraftServer server)
    {
        return server.overworld().getDataStorage().computeIfAbsent(new Factory<>(Alliances::new, Alliances::load, null), NAME);
    }

    private static long pair(final int a, final int b)
    {
        return (long) Math.min(a, b) << 32 | Math.max(a, b);
    }

    private static long directed(final int from, final int to)
    {
        return (long) from << 32 | to;
    }

    public int status(final int me, final int other)
    {
        if (allied.contains(pair(me, other)))
        {
            return ALLIED;
        }
        if (proposals.contains(directed(me, other)))
        {
            return SENT;
        }
        return proposals.contains(directed(other, me)) ? RECEIVED : NONE;
    }

    public boolean areAllied(final int a, final int b)
    {
        return allied.contains(pair(a, b));
    }

    /**
     * A proposal, or the answer to the other side's own: two crossing proposals make the alliance.
     */
    private void propose(final int me, final int other)
    {
        if (allied.contains(pair(me, other)))
        {
            return;
        }
        if (proposals.contains(directed(other, me)))
        {
            accept(me, other);
            return;
        }
        proposals.add(directed(me, other));
        setDirty();
    }

    private void accept(final int me, final int other)
    {
        if (proposals.remove(directed(other, me)))
        {
            proposals.remove(directed(me, other));
            allied.add(pair(me, other));
            setDirty();
        }
    }

    /**
     * Refuses the other side's proposal, or withdraws one's own.
     */
    private void withdraw(final int me, final int other)
    {
        if (proposals.remove(directed(other, me)) | proposals.remove(directed(me, other)))
        {
            setDirty();
        }
    }

    private void breakOff(final int me, final int other)
    {
        if (allied.remove(pair(me, other)))
        {
            dayStart.remove(pair(me, other));
            setDirty();
        }
    }

    public static void onAction(final DiplomacyActionPayload payload, final IPayloadContext context)
    {
        if (!(context.player() instanceof ServerPlayer player))
        {
            return;
        }
        final IColony colony = IColonyManager.getInstance().getColonyByWorld(payload.colony(), player.serverLevel());
        if (colony == null)
        {
            return;
        }
        // Influence, wars and alliances are keyed by Overworld colony ids: a colony of another dimension sharing an id
        // would pay its war from an Overworld colony's reserve.
        if (colony.getDimension() != Level.OVERWORLD)
        {
            if (payload.action() != DiplomacyActionPayload.REFRESH)
            {
                player.sendSystemMessage(Component.literal(REFUSED_OUTSIDE_OVERWORLD).withStyle(net.minecraft.ChatFormatting.RED));
            }
            return;
        }
        if (payload.action() == DiplomacyActionPayload.DECLARE_WAR && !mayAct(colony, player, payload.action()))
        {
            player.sendSystemMessage(Component.literal(Membership.REFUSED_WAR).withStyle(net.minecraft.ChatFormatting.RED));
        }
        if (!colony.getPermissions().isColonyMember(player))
        {
            return;
        }
        final IColony other = IColonyManager.getInstance().getColonyByWorld(payload.target(), player.serverLevel());
        if (payload.action() != DiplomacyActionPayload.REFRESH && mayAct(colony, player, payload.action()) && other != null && other.getID() != colony.getID())
        {
            final String refusal = switch (payload.action())
            {
                case DiplomacyActionPayload.LAUNCH_ASSAULT -> WarMarches.start(player.server, colony, other, payload.amount() / 1000, payload.amount() % 1000);
                case DiplomacyActionPayload.RECALL_TROOPS -> WarMarches.marching(colony.getID(), other.getID())
                  ? WarMarches.recall(player.server, colony, other.getID())
                  : WarAssaults.recall(colony, other.getID());
                case DiplomacyActionPayload.REFILL_AID -> AllyAid.refill(player.server, colony, other);
                case DiplomacyActionPayload.TRACE_ROAD -> AllianceRoad.request(player.server, colony, other);
                default -> Diplomacy.apply(player, colony, other, payload.action());
            };
            if (refusal == null && (payload.action() == DiplomacyActionPayload.LAUNCH_ASSAULT || payload.action() == DiplomacyActionPayload.RECALL_TROOPS
                                      || payload.action() == DiplomacyActionPayload.REFILL_AID || payload.action() == DiplomacyActionPayload.TRACE_ROAD))
            {
                broadcast(player.server, colony, other);
            }
            if (refusal != null)
            {
                player.sendSystemMessage(Component.literal(refusal).withStyle(net.minecraft.ChatFormatting.RED));
            }
        }
        PacketDistributor.sendToPlayer(player, syncOf(player.server, colony, player.serverLevel()));
    }

    /**
     * Whether {@code player} may take this diplomatic action for {@code colony}: every member leads the town
     * ({@link Membership}), whatever the action.
     */
    public static boolean mayAct(final IColony colony, final Player player, final int action)
    {
        return Membership.isMember(colony, player);
    }

    /**
     * Sends both colonies' views to every player, after something changed between them.
     */
    public static void broadcast(final MinecraftServer server, final IColony a, final IColony b)
    {
        PacketDistributor.sendToAllPlayers(syncOf(server, a, server.overworld()));
        PacketDistributor.sendToAllPlayers(syncOf(server, b, server.overworld()));
    }

    /**
     * Sends the player the diplomacy of every colony they belong to, so the war indicator is right after a relog.
     */
    public static void syncTo(final ServerPlayer player)
    {
        final net.minecraft.server.level.ServerLevel level = player.server.overworld();
        for (final IColony colony : IColonyManager.getInstance().getColonies(level))
        {
            if (colony.getPermissions().isColonyMember(player))
            {
                PacketDistributor.sendToPlayer(player, syncOf(player.server, colony, level));
            }
        }
    }

    static DiplomacySyncPayload syncOf(final MinecraftServer server, final IColony colony, final net.minecraft.server.level.ServerLevel level)
    {
        final Alliances alliances = get(server);
        final RouteRegistry routes = RouteRegistry.get(server);
        final AllyAid aid = AllyAid.get(server);
        final List<DiplomacySyncPayload.Entry> entries = new ArrayList<>();
        for (final IColony other : IColonyManager.getInstance().getColonies(level))
        {
            if (other.getID() == colony.getID())
            {
                continue;
            }
            // A tutorial rival exists for its own town only (tutorial.Rivale)
            if (fr.kodistan.interregne.tutorial.Rivale.estRivale(server, other.getID())
                  && fr.kodistan.interregne.tutorial.Rivale.villeDe(server, other.getID()) != colony.getID())
            {
                continue;
            }
            final int me = colony.getID();
            final int you = other.getID();
            final int[] relation = Diplomacy.relation(server, alliances, me, you);
            final int roadWhy = WarRoad.impossible(me, you) ? AllianceRoad.WHY_NO_PATH : AllianceRoad.impossible(me, you);
            final int road = DiplomacySyncPayload.roadState(AllianceRoad.studying(me, you), WarRoad.building(me, you) || AllianceRoad.building(me, you),
              routes.pathBetween(me, you) != null, roadWhy);
            final int roadIndex = routes.roadBetween(me, you);
            final int campaign = WarMarches.marching(me, you) ? DiplomacySyncPayload.CAMPAIGN_MARCHING
              : WarAssaults.assaulting(me, you) ? DiplomacySyncPayload.CAMPAIGN_ASSAULTING : DiplomacySyncPayload.CAMPAIGN_NONE;
            entries.add(new DiplomacySyncPayload.Entry(you, other.getName(), other.getPermissions().getOwnerName(),
              other.getCitizenManager().getCurrentCitizenCount(), other.getCenter().getX(), other.getCenter().getZ(), relation[0], relation[1], road, campaign,
              aid.reserve(me, you), aid.reserve(you, me), aid.isEngaged(me, you) ? aid.alive(me, you) : -1, aid.isEngaged(you, me) ? aid.alive(you, me) : -1,
              relation[0] == WAR_IN ? WarRules.surrenderSeconds(server, you, me) : DiplomacySyncPayload.SURRENDER_NO,
              relation[0] == WAR_OUT ? WarRules.lockHolderName(server, me, you) : "", relation[0] == WAR_OUT ? WarRules.lockSeconds(server, me, you) : 0,
              roadIndex >= 0 ? routes.level(roadIndex) : 1, roadWhy));
        }
        return new DiplomacySyncPayload(colony.getID(), Garrison.available(server, colony, Garrison.LEGIONNAIRE), Garrison.available(server, colony, Garrison.ARCHERE),
          Config.WAR_DECLARATION_COST.get().intValue(), WarRules.tribute(Config.WAR_TRIBUTE_PERCENT.get(), RegionalTreasury.get(server).balance(colony), 0L), RegionalTreasury.get(server).balance(colony), AllyAid.price(), AllyAid.max(), entries,
          Config.ALLIANCE_ROAD_COST.get(), Influence.get(server, colony.getID()));
    }

    // Package-private moves for Diplomacy, which holds the rules.
    public void doPropose(final int me, final int other)
    {
        propose(me, other);
    }

    public void doAccept(final int me, final int other)
    {
        accept(me, other);
    }

    void doWithdraw(final int me, final int other)
    {
        withdraw(me, other);
    }

    public boolean doBreak(final int me, final int other)
    {
        final boolean was = allied.contains(pair(me, other));
        breakOff(me, other);
        return was;
    }

    /**
     * Clears an alliance and any proposal between the two, e.g. when one declares war on the other.
     */
    void clearBetween(final int a, final int b)
    {
        final boolean changed = allied.remove(pair(a, b)) | proposals.remove(directed(a, b)) | proposals.remove(directed(b, a));
        dayStart.remove(pair(a, b));
        if (changed)
        {
            setDirty();
        }
    }

    /**
     * The first signing of this pair's alliance: true once per pair for the whole game, so the Influence it earns
     * cannot be farmed by breaking and signing again.
     */
    public boolean firstSigning(final int a, final int b)
    {
        if (signed.add(pair(a, b)))
        {
            setDirty();
            return true;
        }
        return false;
    }

    /** The allied pairs as {smaller id, larger id}. */
    public List<int[]> alliedPairs()
    {
        final List<int[]> pairs = new ArrayList<>();
        for (final long value : allied)
        {
            pairs.add(new int[] {(int) (value >> 32), (int) value});
        }
        return pairs;
    }

    /** The game is paused (admin/Pause): each pair's day starts {@code dt} ticks later. Only ever forward. */
    public void slideGameTime(final long dt)
    {
        if (dt > 0 && !dayStart.isEmpty())
        {
            dayStart.replaceAll((k, v) -> v + dt);
            setDirty();
        }
    }

    /**
     * Whether a full day of alliance ({@code dayTicks}) has run for this pair since the last one was counted. A day is
     * paid once and the count restarts at {@code now}: server game time only runs while the server does, and a long gap
     * is never made up.
     */
    public boolean claimDay(final int a, final int b, final long now, final long dayTicks)
    {
        if (!allied.contains(pair(a, b)))
        {
            return false;
        }
        final Long start = dayStart.get(pair(a, b));
        if (start == null || start > now)
        {
            dayStart.put(pair(a, b), now);
            setDirty();
            return false;
        }
        if (now - start >= dayTicks)
        {
            dayStart.put(pair(a, b), now);
            setDirty();
            return true;
        }
        return false;
    }

    /**
     * The colony is gone: its alliances and proposals are erased.
     *
     * @return the colonies that were allied with it or had proposals with it
     */
    Set<Integer> removeColony(final int colony)
    {
        final Set<Integer> others = new HashSet<>();
        allied.removeIf(pair -> {
            final int low = (int) (pair >> 32);
            final int high = pair.intValue();
            if (low == colony || high == colony)
            {
                others.add(low == colony ? high : low);
                return true;
            }
            return false;
        });
        proposals.removeIf(pair -> {
            final int from = (int) (pair >> 32);
            final int to = pair.intValue();
            if (from == colony || to == colony)
            {
                others.add(from == colony ? to : from);
                return true;
            }
            return false;
        });
        final boolean days = dayStart.keySet().removeIf(pair -> (int) (pair >> 32) == colony || pair.intValue() == colony);
        // The once-per-pair signing Influence: a town founded under the same id signs for the first time
        final boolean signings = signed.removeIf(pair -> (int) (pair >> 32) == colony || pair.intValue() == colony);
        if (!others.isEmpty() || days || signings)
        {
            setDirty();
        }
        return others;
    }

    /** Every colony id this state mentions, for the purge of colonies that no longer exist. */
    Set<Integer> colonyIds()
    {
        final Set<Integer> ids = new HashSet<>();
        for (final long pair : allied)
        {
            ids.add((int) (pair >> 32));
            ids.add((int) pair);
        }
        for (final long pair : proposals)
        {
            ids.add((int) (pair >> 32));
            ids.add((int) pair);
        }
        return ids;
    }

    @Override
    public CompoundTag save(final CompoundTag tag, final HolderLookup.Provider registries)
    {
        tag.putLongArray("allied", allied.stream().mapToLong(Long::longValue).toArray());
        tag.putLongArray("proposals", proposals.stream().mapToLong(Long::longValue).toArray());
        tag.putLongArray("signed", signed.stream().mapToLong(Long::longValue).toArray());
        final net.minecraft.nbt.ListTag days = new net.minecraft.nbt.ListTag();
        dayStart.forEach((key, time) -> {
            final CompoundTag entry = new CompoundTag();
            entry.putLong("pair", key);
            entry.putLong("start", time);
            days.add(entry);
        });
        tag.put("dayStart", days);
        return tag;
    }

    private static Alliances load(final CompoundTag tag, final HolderLookup.Provider registries)
    {
        final Alliances alliances = new Alliances();
        for (final long value : tag.getLongArray("allied"))
        {
            alliances.allied.add(value);
        }
        for (final long value : tag.getLongArray("proposals"))
        {
            alliances.proposals.add(value);
        }
        for (final long value : tag.getLongArray("signed"))
        {
            alliances.signed.add(value);
        }
        for (final net.minecraft.nbt.Tag t : tag.getList("dayStart", net.minecraft.nbt.Tag.TAG_COMPOUND))
        {
            final CompoundTag entry = (CompoundTag) t;
            alliances.dayStart.put(entry.getLong("pair"), entry.getLong("start"));
        }
        return alliances;
    }
}
