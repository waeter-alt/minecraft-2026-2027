package fr.kodistan.interregne.arena;

import fr.kodistan.interregne.arena.entity.ArenaArcher;
import fr.kodistan.interregne.arena.entity.ArenaMannequin;
import fr.kodistan.interregne.arena.entity.ArenaSoldier;
import fr.kodistan.interregne.Config;
import fr.kodistan.interregne.InterregneMod;
import fr.kodistan.interregne.network.ArenaActivityPayload;
import fr.kodistan.interregne.network.ArenaEventPayload;
import fr.kodistan.interregne.network.ArenaFxPayload;
import fr.kodistan.interregne.politics.Influence;
import net.minecraft.ChatFormatting;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.event.entity.living.LivingDamageEvent;
import net.neoforged.neoforge.event.entity.living.LivingEntityUseItemEvent;
import net.neoforged.neoforge.event.entity.living.LivingEvent;
import net.neoforged.neoforge.event.entity.player.PlayerInteractEvent;
import net.neoforged.neoforge.event.tick.ServerTickEvent;
import net.neoforged.neoforge.network.PacketDistributor;
import net.neoforged.neoforge.network.handling.IPayloadContext;
import org.jetbrains.annotations.Nullable;

import java.net.Inet6Address;
import java.net.InetAddress;
import java.net.InetSocketAddress;
import java.net.SocketAddress;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.function.BiConsumer;

/**
 * The server side of the arena score (mod/docs/mode-pvp.md, 3.8): feeds {@link ArenaScore} with the kills, pays the
 * Influence it says, tells the arena (ArenaEventPayload), keeps who is idle, and sums the session up in the chat at the
 * exit.
 */
@EventBusSubscriber(modid = InterregneMod.MODID)
public final class ArenaScoring
{
    private static final ArenaScore SCORE = new ArenaScore();
    /** The hotbar slot each player held last tick. */
    private static final Map<UUID, Integer> SLOT = new ConcurrentHashMap<>();
    /** When each player last took damage: the knockback that follows makes the server see a jump the player did not do. */
    private static final Map<UUID, Integer> HURT = new ConcurrentHashMap<>();
    /** How long after a blow taken a jump seen by the server is still taken for knockback. */
    static final int KNOCKBACK_TICKS = 20;
    /** When each player was last handed a new life by the game (respawn). */
    private static final Map<UUID, Integer> REBASED = new ConcurrentHashMap<>();
    /**
     * How long after a respawn the client's activity packet is ignored: the client cannot tell the camera snapped back by
     * the game (death camera stopped, teleport to the spawn's angle) from a mouse move, and sends a packet for it. Covers
     * the round trip, with room for a slow connection.
     */
    static final int RESPAWN_GRACE_TICKS = 40;
    private static boolean warnedShared;
    /**
     * The channel of the gains of Influence (ArenaFxPayload, sent to the player paid): the HUD's gauge makes a « +N »
     * fly for each (mod/docs/arenes-retours-1/9-jauge.md). Kind = the source, strength = the amount.
     */
    public static final String INFLUENCE_CHANNEL = "influence";
    public static final String GAIN_KILL = "kill";
    public static final String GAIN_BOUNTY = "prime";
    public static final String GAIN_STREAK = "serie";
    public static final String GAIN_OBJECTIVE = "objectif";
    private static BiConsumer<ServerPlayer, ArenaFxPayload> gainSink = PacketDistributor::sendToPlayer;
    /** Where the arena events go (the announcer, the crowd and the kill feed of the arena's players); a GameTest listens here. */
    private static BiConsumer<ServerLevel, ArenaEventPayload> eventSink = PacketDistributor::sendToPlayersInDimension;

    static
    {
        // The streak shown over the ammunition in the PvP HUD
        ArenaHud.addProvider((player, state) -> state.streak = SCORE.streak(player.getUUID()));
    }

    private ArenaScoring()
    {
    }

    static ArenaScore.Settings settings()
    {
        return new ArenaScore.Settings(Config.ARENA_MULTI_KILL_SECONDS.get() * 20, Config.ARENA_SAME_VICTIM_SECONDS.get() * 20,
          Config.ARENA_AFK_SECONDS.get() * 20, new ArenaScore.Amounts(Config.ARENA_INFLUENCE_KILL.get(), Config.ARENA_INFLUENCE_FIRST_BLOOD.get(),
          Config.ARENA_INFLUENCE_DOUBLE.get(), Config.ARENA_INFLUENCE_TRIPLE.get(), Config.ARENA_INFLUENCE_QUADRA.get(),
          Config.ARENA_INFLUENCE_PENTA.get(), Config.ARENA_INFLUENCE_STREAK.get(), Config.ARENA_INFLUENCE_SHUTDOWN.get(),
          Config.ARENA_INFLUENCE_REINFORCEMENT_KILL.get(), Config.ARENA_INFLUENCE_OBJECTIVE_DEFAULT.get()));
    }

    public static ArenaScore.Stats stats(final ServerPlayer player)
    {
        return SCORE.stats(player.getUUID());
    }

    /** First blood is up again, and old grudges are forgotten: the arena of a new day opens. */
    public static void newOpening()
    {
        SCORE.newOpening();
    }

    /** The whole score forgotten (server start, GameTests). */
    public static void reset()
    {
        SCORE.clear();
        SLOT.clear();
        HURT.clear();
        REBASED.clear();
        warnedShared = false;
    }

    /** A blow given counts as activity. */
    static void active(final ServerPlayer player)
    {
        SCORE.active(player.getUUID(), player.server.getTickCount());
    }

    /** Activity of a living player in an arena session; a dead one (waiting to respawn) is never active. */
    private static void act(final Player player)
    {
        if (player instanceof ServerPlayer server && ArenaCamps.hasSession(server) && !ArenaDeath.isDead(server))
        {
            active(server);
        }
    }

    /**
     * The client says the player used a key, a button or the mouse: activity even when the server sees no move, since a
     * detached camera (Shoulder Surfing) turns without turning the player.
     */
    public static void onClientActivity(final ArenaActivityPayload payload, final IPayloadContext context)
    {
        if (context.player() instanceof ServerPlayer player)
        {
            clientActivity(player);
        }
    }

    /** What the activity packet does once it reached the server; public for the GameTests, whose fake players send none. */
    public static void clientActivity(final ServerPlayer player)
    {
        if (clientPacketCounts(REBASED.get(player.getUUID()), player.server.getTickCount()))
        {
            act(player);
        }
    }

    /**
     * The player was handed a new life by the game (respawn): the slot they hold now and the turn of their camera are not
     * their doing.
     */
    static void rebase(final ServerPlayer player)
    {
        SLOT.put(player.getUUID(), player.getInventory().selected);
        REBASED.put(player.getUUID(), player.server.getTickCount());
    }

    /** Whether an activity packet is the player's: not within {@link #RESPAWN_GRACE_TICKS} of a respawn. */
    static boolean clientPacketCounts(@Nullable final Integer rebasedAt, final int now)
    {
        return rebasedAt == null || now - rebasedAt > RESPAWN_GRACE_TICKS;
    }

    /**
     * An arena objective completed: pays the Influence and returns it. The gimmicks of the lots 5 to 8 call this.
     *
     * @param points the Influence it is worth, zero or less for the default amount
     */
    public static int objective(final ServerPlayer player, final String id, final int points)
    {
        final ArenaScore.ObjectiveUnpaid unpaid = objectiveUnpaid(player);
        if (unpaid != null)
        {
            InterregneMod.LOGGER.info("Arène : objectif {} de {} sans gain ({})", id, player.getGameProfile().getName(), unpaid);
            return 0;
        }
        final int earned = SCORE.objective(player.getUUID(), id, points, settings());
        final int paid = (int) pay(player, earned, "arène : objectif " + id);
        if (paid > 0)
        {
            // The new total first, then the gain: the gauge counts it once arrived
            ArenaHud.push(player);
            sendGain(player, GAIN_OBJECTIVE, paid);
        }
        return paid;
    }

    /**
     * Why an objective completed now by this player would pay nothing (the player is idle, or no active player of
     * another colony is in their arena with {@code objectiveNeedsOpponent}), null when it pays. The HUD says it.
     */
    @Nullable
    public static ArenaScore.ObjectiveUnpaid objectiveUnpaid(final ServerPlayer player)
    {
        final String arena = ArenaSessions.arenaOf(player);
        final List<UUID> opponents = new ArrayList<>();
        if (arena != null)
        {
            for (final ServerPlayer other : ArenaSessions.playingIn(player.server, arena))
            {
                if (other != player && !ArenaCamps.sameColony(player, other))
                {
                    opponents.add(other.getUUID());
                }
            }
            // The training dummies stand for players of another colony (creative only: no farm in a real game)
            final ArenaDefinition definition = Arenas.get(arena);
            final ServerLevel level = definition == null ? null : ArenaImporter.level(player.server, definition);
            if (level != null)
            {
                ArenaMannequin.in(level, definition).forEach(dummy -> opponents.add(dummy.getUUID()));
            }
        }
        return SCORE.objectiveUnpaid(player.getUUID(), player.server.getTickCount(), opponents, Config.ARENA_OBJECTIVE_NEEDS_OPPONENT.get(),
          settings());
    }

    /** The kills in a row of a player right now. */
    public static int streak(final ServerPlayer player)
    {
        return SCORE.streak(player.getUUID());
    }

    /** What a feature does at each arena death (bounty, series rewards, life shards). */
    @FunctionalInterface
    public interface KillListener
    {
        /**
         * @param killer who got the credit, null for nobody (a fall without a hit, the void)
         * @param result what the kill was worth, null when nobody got the credit
         */
        void onDeath(LivingEntity victim, @Nullable ServerPlayer killer, @Nullable ArenaScore.Result result);
    }

    private static final List<KillListener> KILL_LISTENERS = new CopyOnWriteArrayList<>();

    /** Called at each arena death, once the score is counted and told. */
    public static void addKillListener(final KillListener listener)
    {
        KILL_LISTENERS.add(listener);
    }

    /** For the GameTests, which add listeners of their own for the time of a test. */
    public static void removeKillListener(final KillListener listener)
    {
        KILL_LISTENERS.remove(listener);
    }

    private static void tellListeners(final LivingEntity victim, @Nullable final ServerPlayer killer, @Nullable final ArenaScore.Result result)
    {
        for (final KillListener listener : KILL_LISTENERS)
        {
            try
            {
                listener.onDeath(victim, killer, result);
            }
            catch (final RuntimeException e)
            {
                InterregneMod.LOGGER.error("Arène : écouteur de kill en échec pour {}", nameOf(victim), e);
            }
        }
    }

    /**
     * A player died in the arena, or a training dummy ({@link ArenaMannequin}), which counts as a player of another colony.
     *
     * @param killer        who gets the credit, null for nobody
     * @param reinforcement the killing blow came from a soldier of the killer's
     */
    static void onDeath(final LivingEntity victim, @Nullable final ServerPlayer killer, final boolean reinforcement)
    {
        final int now = ((ServerLevel) victim.level()).getServer().getTickCount();
        final int victimColony = colony(victim);
        if (killer == null)
        {
            SCORE.death(victim.getUUID());
            send(victim, new ArenaEventPayload(ArenaEventPayload.Kind.KILL, ArenaEventPayload.NOBODY, "", -1, victim.getUUID(),
              nameOf(victim), victimColony, 0, 0, false, false));
            pushHud(victim);
            tellListeners(victim, null, null);
            return;
        }
        final boolean sameAddress = victim instanceof ServerPlayer player && sameAddress(killer, player);
        final ArenaScore.Result result = SCORE.kill(killer.getUUID(), victim.getUUID(), now, reinforcement, sameAddress, settings());
        // Only the killer, a player, earns, for their colony; the victim (a player or the dummy) loses nothing
        final int paid = (int) pay(killer, result.influence(), "arène : " + result.describe());
        InterregneMod.LOGGER.info("Arène : {} -> {} : {}", killer.getGameProfile().getName(), nameOf(victim),
          result.paid() ? result.describe() + " (+" + result.influence() + ")" : "sans gain (" + result.unpaid() + ")");
        final UUID killerId = killer.getUUID();
        final String killerName = killer.getGameProfile().getName();
        final int killerColony = colony(killer);
        final String victimName = nameOf(victim);
        // The killer's series as it is now, also for a kill that paid nothing (the series is not broken by it)
        send(victim, new ArenaEventPayload(ArenaEventPayload.Kind.KILL, killerId, killerName, killerColony, victim.getUUID(), victimName,
          victimColony, SCORE.streak(killerId), result.multiKill(), result.reinforcement(), result.paid()));
        if (result.firstBlood())
        {
            send(victim, new ArenaEventPayload(ArenaEventPayload.Kind.FIRST_BLOOD, killerId, killerName, killerColony, victim.getUUID(),
              victimName, victimColony, result.streak(), 0, false, true));
        }
        if (result.shutdown())
        {
            send(victim, new ArenaEventPayload(ArenaEventPayload.Kind.SHUTDOWN, killerId, killerName, killerColony, victim.getUUID(),
              victimName, victimColony, 0, 0, false, true));
        }
        // The killer's streak and Influence went up, the victim's streak back to 0
        ArenaHud.push(killer);
        pushHud(victim);
        sendGain(killer, gainKind(result), paid);
        tellListeners(victim, killer, result);
    }

    /**
     * The Influence of an arena player's colony: the one of their session ({@link ArenaCamps#colonyOf}, read at the
     * entry), 0 without a colony. Influence belongs to colonies (politics/Influence), never to a player.
     */
    public static long colonyInfluence(final ServerPlayer player)
    {
        final Integer colony = ArenaCamps.colonyOf(player);
        return colony == null ? 0 : Influence.get(player.server, colony);
    }

    /** Credits the player's session colony; a player without one earns nothing. Returns what the colony received. */
    private static long pay(final ServerPlayer player, final long amount, final String reason)
    {
        final Integer colony = ArenaCamps.colonyOf(player);
        // The arena runs on during the admin pause, but earns nothing then: the pause favours nobody
        if (colony == null || amount <= 0 || fr.kodistan.interregne.admin.Pause.active())
        {
            return 0;
        }
        final long before = Influence.get(player.server, colony);
        return Influence.add(player.server, colony, amount, reason) - before;
    }

    /** The source a kill's gain is shown as: a shutdown is the bounty on a streak, then a kill in a streak, else a kill. */
    public static String gainKind(final ArenaScore.Result result)
    {
        if (result.shutdown())
        {
            return GAIN_BOUNTY;
        }
        return result.inStreak() ? GAIN_STREAK : GAIN_KILL;
    }

    /** Tells the player paid what they just earned, for the gauge; nothing for 0. */
    private static void sendGain(final ServerPlayer player, final String kind, final int amount)
    {
        if (amount > 0)
        {
            gainSink.accept(player, new ArenaFxPayload(INFLUENCE_CHANNEL, kind, List.of(), 0, 0, amount));
        }
    }

    /** For the GameTests: where the gains go instead of the network, null for the network again. */
    public static void gainSinkForTest(@Nullable final BiConsumer<ServerPlayer, ArenaFxPayload> sink)
    {
        gainSink = sink == null ? PacketDistributor::sendToPlayer : sink;
    }

    /** For the GameTests: where the arena events go instead of the network, null for the network again. */
    public static void eventSinkForTest(@Nullable final BiConsumer<ServerLevel, ArenaEventPayload> sink)
    {
        eventSink = sink == null ? PacketDistributor::sendToPlayersInDimension : sink;
    }

    private static void send(final LivingEntity victim, final ArenaEventPayload payload)
    {
        eventSink.accept((ServerLevel) victim.level(), payload);
    }

    private static void pushHud(final LivingEntity victim)
    {
        if (victim instanceof ServerPlayer player)
        {
            ArenaHud.push(player);
        }
    }

    /** The name the feed and the log give a victim: a player's, else the entity's (« Mannequin »). */
    public static String nameOf(final LivingEntity victim)
    {
        return victim instanceof Player player ? player.getGameProfile().getName() : victim.getName().getString();
    }

    /** A player's colony; none (-1) for a training dummy, which is nobody's side. */
    private static int colony(final LivingEntity victim)
    {
        final Integer colony = victim instanceof ServerPlayer player ? ArenaCamps.colonyOf(player) : null;
        return colony == null ? -1 : colony;
    }

    /**
     * Whether the killing blow came from a reinforcement soldier of a player (a blow, or an arrow of an archer), not from
     * the player nor their projectile. Only our arena soldiers ({@link ArenaSoldier}, which {@link ArenaArcher} extends):
     * a wolf or a Spell Engine summon is a normal kill of its owner, at the full rate (annex A, point 5).
     */
    static boolean byReinforcement(final DamageSource source)
    {
        return source.getEntity() instanceof ArenaSoldier soldier && soldier.getOwner() instanceof ServerPlayer;
    }

    /** Both connect from the same IP address; an address that is not a network one (a test connection) never matches. */
    static boolean sameAddress(final ServerPlayer one, final ServerPlayer other)
    {
        final String a = address(one);
        final boolean same = a != null && Objects.equals(a, address(other));
        if (!same && !warnedShared && sharesLocalAddress(one, other))
        {
            warnedShared = true;
            InterregneMod.LOGGER.warn("Arène : deux joueurs arrivent par une adresse locale (tunnel ?) : le contrôle « même adresse » est ignoré pour eux");
        }
        return same;
    }

    private static boolean sharesLocalAddress(final ServerPlayer one, final ServerPlayer other)
    {
        final InetAddress a = inet(one);
        final InetAddress b = inet(other);
        return a != null && b != null && networkAddress(a) == null && a.equals(b);
    }

    @Nullable
    private static InetAddress inet(final ServerPlayer player)
    {
        final SocketAddress address = player.connection == null ? null : player.connection.getRemoteAddress();
        return address instanceof InetSocketAddress inet ? inet.getAddress() : null;
    }

    @Nullable
    private static String address(final ServerPlayer player)
    {
        final InetAddress inet = inet(player);
        return inet == null ? null : networkAddress(inet);
    }

    /** An IPv6 unique local address (fc00::/7), the private range of IPv6 that {@link InetAddress} does not call local. */
    static boolean isUniqueLocal(final InetAddress address)
    {
        if (!(address instanceof Inet6Address) || address.getAddress().length != 16)
        {
            return false;
        }
        return (address.getAddress()[0] & 0xFE) == 0xFC;
    }

    /**
     * The address that tells two accounts apart, or null when it cannot: a tunnel (playit.gg) or a proxy relays every
     * player from the local machine, so a loopback or private address would flag everybody as the same person.
     */
    @Nullable
    static String networkAddress(final InetAddress address)
    {
        if (address.isLoopbackAddress() || address.isAnyLocalAddress() || address.isSiteLocalAddress() || address.isLinkLocalAddress()
          || isUniqueLocal(address))
        {
            return null;
        }
        return address.getHostAddress();
    }

    /**
     * Whether the player picked another hotbar slot since last tick; the first slot seen in a session counts, so the idle
     * clock starts at the entry.
     */
    static boolean slotChanged(@Nullable final Integer before, final int after)
    {
        return before == null || before != after;
    }

    /** Whether a jump the server saw is the player's: not within {@link #KNOCKBACK_TICKS} of a blow taken. */
    static boolean jumpCounts(@Nullable final Integer lastHurt, final int now)
    {
        return lastHurt == null || now - lastHurt > KNOCKBACK_TICKS;
    }

    /** Out of the arena: the session in one line, then the score is forgotten. */
    static void onExit(final ServerPlayer player)
    {
        final ArenaScore.Stats stats = SCORE.stats(player.getUUID());
        SCORE.forget(player.getUUID());
        SLOT.remove(player.getUUID());
        HURT.remove(player.getUUID());
        REBASED.remove(player.getUUID());
        if (ArenaIncognito.is(player))
        {
            return;
        }
        player.sendSystemMessage(Component.literal("Arène : " + stats.kills() + " kill(s), " + stats.deaths() + " mort(s), meilleure série "
          + stats.bestStreak() + ", " + stats.influence() + " Influence gagnée.").withStyle(ChatFormatting.LIGHT_PURPLE));
    }

    /**
     * Activity seen by the server itself, besides the client packet and the blows given: a hotbar slot changed. The look
     * the server sees is not used: a detached camera (Shoulder Surfing) turns without turning the player, and a position
     * change is moved by knockback or another player's body.
     */
    @SubscribeEvent
    public static void onServerTick(final ServerTickEvent.Post event)
    {
        final int now = event.getServer().getTickCount();
        for (final ServerPlayer player : event.getServer().getPlayerList().getPlayers())
        {
            if (!ArenaCamps.hasSession(player) || ArenaDeath.isDead(player))
            {
                continue;
            }
            final int slot = player.getInventory().selected;
            if (slotChanged(SLOT.put(player.getUUID(), slot), slot))
            {
                SCORE.active(player.getUUID(), now);
            }
        }
    }

    @SubscribeEvent
    public static void onHurt(final LivingDamageEvent.Post event)
    {
        if (event.getEntity() instanceof ServerPlayer player && ArenaCamps.hasSession(player))
        {
            HURT.put(player.getUUID(), player.server.getTickCount());
        }
    }

    /** The server makes a player jump when a move packet leaves the ground going up, knockback included: filtered. */
    @SubscribeEvent
    public static void onJump(final LivingEvent.LivingJumpEvent event)
    {
        if (event.getEntity() instanceof ServerPlayer player && jumpCounts(HURT.get(player.getUUID()), player.server.getTickCount()))
        {
            act(player);
        }
    }

    @SubscribeEvent
    public static void onUseItem(final LivingEntityUseItemEvent.Start event)
    {
        if (event.getEntity() instanceof Player player)
        {
            act(player);
        }
    }

    @SubscribeEvent
    public static void onRightClickItem(final PlayerInteractEvent.RightClickItem event)
    {
        act(event.getEntity());
    }

    @SubscribeEvent
    public static void onRightClickBlock(final PlayerInteractEvent.RightClickBlock event)
    {
        act(event.getEntity());
    }

    @SubscribeEvent
    public static void onLeftClickBlock(final PlayerInteractEvent.LeftClickBlock event)
    {
        act(event.getEntity());
    }
}
