package fr.kodistan.interregne.cite.eglise;

import fr.kodistan.interregne.InterregneMod;
import fr.kodistan.interregne.cite.shop.ShopService;
import fr.kodistan.interregne.cite.shop.ShopkeeperEntity;
import fr.kodistan.interregne.network.Net;
import net.minecraft.core.registries.Registries;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceKey;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.Entity;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.event.entity.player.PlayerEvent;
import net.neoforged.neoforge.event.tick.ServerTickEvent;
import net.neoforged.neoforge.network.PacketDistributor;
import net.neoforged.neoforge.network.handling.IPayloadContext;
import net.neoforged.neoforge.network.registration.PayloadRegistrar;
import org.jetbrains.annotations.Nullable;

import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import java.util.function.Function;

/**
 * The portals of the hall on the server. A portal with a destination takes you there; a dungeon without one (nothing
 * configured yet) puts you in its line, and the line empties, in order, the moment its destination exists. Everything
 * is decided here: the client only asks, and a request from a screen is checked against the portal keeper's reach.
 *
 * <p>The arena portal leads to the arena of the day ({@link ArenaDuJour}): its destination is read when the player
 * goes through. Without one it only says the arena opens soon and signs nobody up, whatever the way in (block, window):
 * the arenas are not on the server yet. A line left from a day gone by is still emptied without sending anybody.
 */
@EventBusSubscriber(modid = InterregneMod.MODID)
public final class PortalService
{
    public static final String KEEPER = "portier_portails";

    /** The lines. */
    public static final PortalQueues QUEUES = new PortalQueues();

    /** A player walking into an inactive portal is answered at most once in this many ticks, so standing in it does not spam. */
    private static final int WALK_IN_COOLDOWN = 60;
    private static final int TICK_PERIOD = 20;

    /**
     * Puts a player at a destination: false when it could not be done. Replaceable so tests need no real player connection.
     */
    @FunctionalInterface
    public interface Mover
    {
        boolean move(ServerPlayer player, ServerLevel level, PortalConfig.Destination destination);
    }

    private static final Mover REAL_MOVER = (player, level, d) -> {
        player.stopRiding();
        player.resetFallDistance();
        player.teleportTo(level, d.x(), d.y(), d.z(), d.yaw(), 0f);
        return true;
    };

    private static final java.util.Map<UUID, Long> WALKED_IN = new java.util.HashMap<>();

    static final String DAY_CHANGED = "La file de l'arène a été vidée : l'arène du jour a changé.";
    public static final String ARENA_SOON = "L'arène n'est pas encore ouverte. Revenez bientôt.";

    public record Result(String message, boolean ok)
    {
    }

    private PortalService()
    {
    }

    public static void register(final PayloadRegistrar r)
    {
        r.playToServer(PortalActionPayload.TYPE, PortalActionPayload.STREAM_CODEC, PortalService::onAction);
        Net.toClient(r, PortalStatePayload.TYPE, PortalStatePayload.STREAM_CODEC, p -> fr.kodistan.interregne.client.cite.PortalScreen.receive(p));
    }

    // --- what the destination is -----------------------------------------------------------------------------

    @Nullable
    private static ServerLevel levelOf(final MinecraftServer server, final PortalConfig.Destination d)
    {
        return server.getLevel(ResourceKey.create(Registries.DIMENSION, d.dimension()));
    }

    /**
     * Whether stepping into this portal takes you somewhere now: a destination is configured and its dimension exists.
     */
    public static boolean active(final MinecraftServer server, final PortalDefs.Def def)
    {
        return active(server, def, ArenaDuJour.now());
    }

    private static boolean active(final MinecraftServer server, final PortalDefs.Def def, final Instant now)
    {
        final PortalConfig.Destination d = PortalConfig.destination(def, now);
        return d != null && levelOf(server, d) != null;
    }

    /**
     * {@link PortalStatePayload#ACTIVE}, {@link PortalStatePayload#SOON} (no destination yet) or
     * {@link PortalStatePayload#UNAVAILABLE} (a destination whose dimension does not exist).
     */
    public static int status(final MinecraftServer server, final PortalDefs.Def def, final Instant now)
    {
        final PortalConfig.Destination d = PortalConfig.destination(def, now);
        if (d == null)
        {
            return PortalStatePayload.SOON;
        }
        return levelOf(server, d) == null ? PortalStatePayload.UNAVAILABLE : PortalStatePayload.ACTIVE;
    }

    private static String missingDimension(final String name, final PortalConfig.Destination d)
    {
        return name + " mène à une dimension qui n'existe pas (" + d.dimension() + "). Prévenez un intendant.";
    }

    // --- one player, one portal ------------------------------------------------------------------------------

    /**
     * A player uses a portal: through it if it has a destination, else into its line for a dungeon ({@code toggle}: a
     * second use leaves the line; a player merely standing in the portal never does). The arena without a destination
     * has no line: it answers {@link #ARENA_SOON}.
     */
    public static Result use(final ServerPlayer player, final PortalDefs.Def def, final boolean toggle, final Mover mover)
    {
        final MinecraftServer server = player.server;
        final Instant now = ArenaDuJour.now();
        final String name = PortalConfig.name(def, now);
        final String line = PortalQueues.key(def, ArenaDuJour.jour(now));
        final PortalConfig.Destination d = PortalConfig.destination(def, now);
        if (d != null)
        {
            final ServerLevel level = levelOf(server, d);
            if (level == null)
            {
                return new Result(missingDimension(name, d), false);
            }
            QUEUES.leave(player.getUUID());
            return mover.move(player, level, d) ? new Result("Vous franchissez le portail : " + name + ".", true)
                     : new Result("Le portail " + name + " n'a pas pu vous emmener.", false);
        }
        if (!def.dungeon())
        {
            return new Result(ARENA_SOON, true);
        }
        final UUID id = player.getUUID();
        if (QUEUES.position(line, id) > 0)
        {
            if (toggle)
            {
                QUEUES.leave(id);
                return new Result("Vous quittez la file de " + name + ".", true);
            }
            return new Result(name + " : vous êtes toujours en file, place " + QUEUES.position(line, id) + ".", true);
        }
        final int place = QUEUES.join(line, id, server.overworld().getGameTime());
        if (place == 0)
        {
            return new Result("La file de " + name + " est pleine (" + PortalQueues.MAX_LENGTH + "). Réessayez plus tard.", false);
        }
        return new Result(name + " n'est pas encore ouvert. Vous êtes inscrit : place " + place + ". Vous y serez envoyé dès son ouverture.", true);
    }

    public static Result use(final ServerPlayer player, final PortalDefs.Def def, final boolean toggle)
    {
        return use(player, def, toggle, REAL_MOVER);
    }

    /**
     * A player walks into a portal block: the same, but never leaves a line, and an inactive one answers at most once a
     * few seconds.
     */
    public static void walkedIn(final ServerPlayer player, final PortalDefs.Def def)
    {
        final long now = player.serverLevel().getGameTime();
        final Long last = WALKED_IN.get(player.getUUID());
        if (last != null && now - last < WALK_IN_COOLDOWN)
        {
            return;
        }
        WALKED_IN.put(player.getUUID(), now);
        final Result result = use(player, def, false);
        player.displayClientMessage(Component.literal(result.message()), true);
    }

    // --- the portal keeper's window ---------------------------------------------------------------------------

    public static void onAction(final PortalActionPayload payload, final IPayloadContext context)
    {
        if (!(context.player() instanceof ServerPlayer player))
        {
            return;
        }
        final Entity entity = player.serverLevel().getEntity(payload.entity());
        if (!(entity instanceof ShopkeeperEntity keeper) || !keeper.isAlive() || !KEEPER.equals(keeper.vendor()) || player.distanceToSqr(keeper) > ShopService.REACH_SQ)
        {
            return;
        }
        final PortalDefs.Def def = PortalDefs.byIndex(payload.index());
        final Result result;
        switch (payload.action())
        {
            case PortalActionPayload.JOIN, PortalActionPayload.ENTER ->
            {
                if (def == null)
                {
                    result = new Result("Ce portail n'existe pas.", false);
                }
                else if (payload.action() == PortalActionPayload.ENTER && def.dungeon() && PortalConfig.destination(def, ArenaDuJour.now()) == null)
                {
                    result = new Result(PortalConfig.name(def) + " n'est pas ouvert : inscrivez-vous plutôt.", false);
                }
                else
                {
                    result = use(player, def, false);
                }
            }
            case PortalActionPayload.LEAVE -> result = QUEUES.leave(player.getUUID()) ? new Result("Vous quittez la file d'attente.", true)
                                                          : new Result("Vous n'êtes dans aucune file.", false);
            default -> result = new Result("", true);
        }
        open(player, keeper, result.message(), result.ok());
    }

    public static void open(final ServerPlayer player, final ShopkeeperEntity keeper, final String notice, final boolean ok)
    {
        PacketDistributor.sendToPlayer(player, state(player, keeper.getId(), notice, ok));
    }

    /**
     * What the window shows this player.
     */
    public static PortalStatePayload state(final ServerPlayer player, final int entity, final String notice, final boolean ok)
    {
        final Instant now = ArenaDuJour.now();
        final List<PortalStatePayload.Row> rows = new ArrayList<>();
        for (final PortalDefs.Def def : PortalDefs.all())
        {
            final String line = PortalQueues.key(def, ArenaDuJour.jour(now));
            final String name = PortalConfig.name(def, now);
            final int status = status(player.server, def, now);
            final String why = switch (status)
            {
                case PortalStatePayload.UNAVAILABLE -> missingDimension(name, PortalConfig.destination(def, now));
                case PortalStatePayload.SOON -> def.dungeon() ? "" : ARENA_SOON;
                default -> "";
            };
            rows.add(new PortalStatePayload.Row(def.index(), name, def.dungeon(), status, QUEUES.size(line), QUEUES.position(line, player.getUUID()), why));
        }
        return new PortalStatePayload(entity, rows, notice, ok);
    }

    // --- emptying the lines --------------------------------------------------------------------------------------

    /**
     * Empties the arena lines of the days gone by, without sending anybody, then sends, in order, everybody waiting at
     * a portal that now has a destination. Returns how many were sent.
     */
    public static int release(final MinecraftServer server, final Function<UUID, ServerPlayer> finder, final Mover mover)
    {
        final Instant now = ArenaDuJour.now();
        final int day = ArenaDuJour.jour(now);
        int sent = 0;
        for (final PortalDefs.Def def : PortalDefs.all())
        {
            if (def.dungeon())
            {
                continue;
            }
            for (final UUID id : QUEUES.dropOtherDays(def.id(), PortalQueues.key(def, day)))
            {
                final ServerPlayer player = finder.apply(id);
                if (player != null)
                {
                    player.displayClientMessage(Component.literal(DAY_CHANGED), false);
                }
            }
        }
        for (final PortalDefs.Def def : PortalDefs.all())
        {
            final String line = PortalQueues.key(def, day);
            if (QUEUES.size(line) == 0 || !active(server, def, now))
            {
                continue;
            }
            final PortalConfig.Destination d = PortalConfig.destination(def, now);
            final ServerLevel level = levelOf(server, d);
            for (final UUID id : QUEUES.drain(line))
            {
                final ServerPlayer player = finder.apply(id);
                if (player == null || !player.isAlive() || level == null)
                {
                    continue;
                }
                if (mover.move(player, level, d))
                {
                    player.displayClientMessage(Component.literal(PortalConfig.name(def, now) + " s'ouvre : vous y êtes envoyé."), false);
                    sent++;
                }
            }
        }
        return sent;
    }

    @SubscribeEvent
    public static void onServerTick(final ServerTickEvent.Post event)
    {
        final MinecraftServer server = event.getServer();
        if (server.getTickCount() % TICK_PERIOD != 0)
        {
            return;
        }
        for (final UUID id : QUEUES.expire(server.overworld().getGameTime()))
        {
            final ServerPlayer player = server.getPlayerList().getPlayer(id);
            if (player != null)
            {
                player.displayClientMessage(Component.literal("Votre attente à la salle des portails a expiré : vous n'êtes plus en file."), false);
            }
        }
        release(server, id -> server.getPlayerList().getPlayer(id), REAL_MOVER);
    }

    @SubscribeEvent
    public static void onServerStopped(final net.neoforged.neoforge.event.server.ServerStoppedEvent event)
    {
        // A single-player world is reopened in the same process: its lines must not outlive it
        QUEUES.clear();
        WALKED_IN.clear();
    }

    @SubscribeEvent
    public static void onLogout(final PlayerEvent.PlayerLoggedOutEvent event)
    {
        QUEUES.leave(event.getEntity().getUUID());
        WALKED_IN.remove(event.getEntity().getUUID());
    }
}
