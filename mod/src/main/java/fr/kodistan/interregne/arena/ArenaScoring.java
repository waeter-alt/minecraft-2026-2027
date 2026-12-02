package fr.kodistan.interregne.arena;

import fr.kodistan.interregne.Config;
import fr.kodistan.interregne.InterregneMod;
import fr.kodistan.interregne.network.ArenaActivityPayload;
import fr.kodistan.interregne.network.ArenaEventPayload;
import fr.kodistan.interregne.politics.Influence;
import net.minecraft.ChatFormatting;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.OwnableEntity;
import net.minecraft.world.phys.Vec3;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.event.tick.ServerTickEvent;
import net.neoforged.neoforge.network.PacketDistributor;
import net.neoforged.neoforge.network.handling.IPayloadContext;
import org.jetbrains.annotations.Nullable;

import java.net.InetAddress;
import java.net.InetSocketAddress;
import java.net.SocketAddress;
import java.util.Map;
import java.util.Objects;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;

/**
 * The server side of the arena score (mod/docs/mode-pvp.md, 3.8): feeds {@link ArenaScore} with the kills, pays the
 * Influence it says, tells the arena (ArenaEventPayload), keeps who is idle, and sums the session up in the chat at the
 * exit.
 */
@EventBusSubscriber(modid = InterregneMod.MODID)
public final class ArenaScoring
{
    /** What moved last: a position or a look that changes is activity, a teleport is not (see {@link #rebase}). */
    record Seen(Vec3 pos, float yaw, float pitch)
    {
    }

    private static final ArenaScore SCORE = new ArenaScore();
    private static final Map<UUID, Seen> SEEN = new ConcurrentHashMap<>();
    private static final double MOVED_SQR = 0.01 * 0.01;
    private static final float TURNED = 1.0f;
    /** Knockback goes on well after the hurt animation: a move this soon after a hit is the hit's, not the player's. */
    private static final int KNOCKBACK_TICKS = 20;
    private static final Map<UUID, Integer> HURT_UNTIL = new ConcurrentHashMap<>();
    private static boolean warnedShared;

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
        SEEN.clear();
        HURT_UNTIL.clear();
        warnedShared = false;
    }

    /** A blow given counts as activity. */
    static void active(final ServerPlayer player)
    {
        SCORE.active(player.getUUID(), player.server.getTickCount());
    }

    /**
     * The client says the player used a key, a button or the mouse: activity even when the server sees no move, since a
     * detached camera (Shoulder Surfing) turns without turning the player.
     */
    public static void onClientActivity(final ArenaActivityPayload payload, final IPayloadContext context)
    {
        if (context.player() instanceof ServerPlayer player && ArenaCamps.hasSession(player) && !ArenaDeath.isDead(player))
        {
            active(player);
        }
    }

    /** The player was moved by the game (respawn): where they stand now is not activity. */
    static void rebase(final ServerPlayer player)
    {
        SEEN.put(player.getUUID(), seen(player));
    }

    private static Seen seen(final ServerPlayer player)
    {
        return new Seen(player.position(), player.getYRot(), player.getXRot());
    }

    /**
     * An arena objective completed: pays the Influence and returns it. The gimmicks of the lots 5 to 8 call this.
     *
     * @param points the Influence it is worth, zero or less for the default amount
     */
    public static int objective(final ServerPlayer player, final String id, final int points)
    {
        final int earned = SCORE.objective(player.getUUID(), id, points, settings());
        if (earned > 0)
        {
            Influence.add(player.server, player.getUUID(), earned, "arène : objectif " + id);
        }
        return earned;
    }

    /**
     * A player died in the arena.
     *
     * @param killer        who gets the credit, null for nobody
     * @param reinforcement the killing blow came from a soldier of the killer's
     */
    static void onDeath(final ServerPlayer victim, @Nullable final ServerPlayer killer, final boolean reinforcement)
    {
        final int now = victim.server.getTickCount();
        final int victimColony = colony(victim);
        if (killer == null)
        {
            SCORE.death(victim.getUUID());
            send(victim, new ArenaEventPayload(ArenaEventPayload.Kind.KILL, ArenaEventPayload.NOBODY, "", -1, victim.getUUID(),
              victim.getGameProfile().getName(), victimColony, 0, 0, false));
            return;
        }
        final ArenaScore.Result result = SCORE.kill(killer.getUUID(), victim.getUUID(), now, reinforcement, sameAddress(killer, victim), settings());
        if (result.influence() > 0)
        {
            Influence.add(victim.server, killer.getUUID(), result.influence(), "arène : " + result.describe());
        }
        InterregneMod.LOGGER.info("Arène : {} -> {} : {}", killer.getGameProfile().getName(), victim.getGameProfile().getName(),
          result.paid() ? result.describe() + " (+" + result.influence() + ")" : "sans gain (" + result.unpaid() + ")");
        final UUID killerId = killer.getUUID();
        final String killerName = killer.getGameProfile().getName();
        final int killerColony = colony(killer);
        final String victimName = victim.getGameProfile().getName();
        send(victim, new ArenaEventPayload(ArenaEventPayload.Kind.KILL, killerId, killerName, killerColony, victim.getUUID(), victimName,
          victimColony, result.streak(), result.multiKill(), result.reinforcement()));
        if (result.firstBlood())
        {
            send(victim, new ArenaEventPayload(ArenaEventPayload.Kind.FIRST_BLOOD, killerId, killerName, killerColony, victim.getUUID(),
              victimName, victimColony, result.streak(), 0, false));
        }
        if (result.shutdown())
        {
            send(victim, new ArenaEventPayload(ArenaEventPayload.Kind.SHUTDOWN, killerId, killerName, killerColony, victim.getUUID(),
              victimName, victimColony, 0, 0, false));
        }
    }

    private static void send(final ServerPlayer victim, final ArenaEventPayload payload)
    {
        PacketDistributor.sendToPlayersInDimension(victim.serverLevel(), payload);
    }

    private static int colony(final ServerPlayer player)
    {
        final Integer colony = ArenaCamps.colonyOf(player);
        return colony == null ? -1 : colony;
    }

    /** Whether the killing blow came from a soldier of a player (not from the player nor their projectile). */
    static boolean byReinforcement(final DamageSource source)
    {
        return source.getEntity() instanceof OwnableEntity ownable && ownable.getOwner() instanceof ServerPlayer;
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

    /**
     * The address that tells two accounts apart, or null when it cannot: a tunnel (playit.gg) or a proxy relays every
     * player from the local machine, so a loopback or private address would flag everybody as the same person.
     */
    @Nullable
    static String networkAddress(final InetAddress address)
    {
        if (address.isLoopbackAddress() || address.isAnyLocalAddress() || address.isSiteLocalAddress() || address.isLinkLocalAddress())
        {
            return null;
        }
        return address.getHostAddress();
    }

    /**
     * Whether the player did something: looked around, or walked on their own. A move right after a hit, or off the
     * ground, is the knockback's (the client applies it and reports it, even when nobody is at the keyboard).
     */
    static boolean activity(@Nullable final Seen before, final Seen current, final boolean pushed)
    {
        if (before == null)
        {
            return true;
        }
        if (Math.abs(before.yaw() - current.yaw()) > TURNED || Math.abs(before.pitch() - current.pitch()) > TURNED)
        {
            return true;
        }
        return !pushed && before.pos().distanceToSqr(current.pos()) > MOVED_SQR;
    }

    /** Out of the arena: the session in one line, then the score is forgotten. */
    static void onExit(final ServerPlayer player)
    {
        final ArenaScore.Stats stats = SCORE.stats(player.getUUID());
        SCORE.forget(player.getUUID());
        SEEN.remove(player.getUUID());
        player.sendSystemMessage(Component.literal("Arène : " + stats.kills() + " kill(s), " + stats.deaths() + " mort(s), meilleure série "
          + stats.bestStreak() + ", " + stats.influence() + " Influence gagnée.").withStyle(ChatFormatting.LIGHT_PURPLE));
    }

    /** Idle means neither moving nor looking around nor striking: the player in the arena who does any is active. */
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
            final Seen before = SEEN.get(player.getUUID());
            final Seen current = seen(player);
            SEEN.put(player.getUUID(), current);
            if (player.hurtTime > 0)
            {
                HURT_UNTIL.put(player.getUUID(), now + KNOCKBACK_TICKS);
            }
            final boolean pushed = !player.onGround() || now < HURT_UNTIL.getOrDefault(player.getUUID(), 0);
            if (activity(before, current, pushed))
            {
                SCORE.active(player.getUUID(), now);
            }
        }
    }
}
