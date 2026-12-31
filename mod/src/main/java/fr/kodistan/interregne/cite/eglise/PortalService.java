package fr.kodistan.interregne.cite.eglise;

import fr.kodistan.interregne.InterregneMod;
import fr.kodistan.interregne.arena.ArenaDefinition;
import fr.kodistan.interregne.arena.ArenaRotation;
import fr.kodistan.interregne.arena.ArenaRuntime;
import fr.kodistan.interregne.arena.ArenaSessions;
import fr.kodistan.interregne.arena.ArenaState;
import fr.kodistan.interregne.arena.Arenas;
import fr.kodistan.interregne.cite.shop.ShopService;
import fr.kodistan.interregne.cite.shop.ShopkeeperEntity;
import fr.kodistan.interregne.network.Net;
import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.Registries;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceKey;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.level.GameType;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.event.entity.player.PlayerEvent;
import net.neoforged.neoforge.event.tick.ServerTickEvent;
import net.neoforged.neoforge.network.PacketDistributor;
import net.neoforged.neoforge.network.handling.IPayloadContext;
import net.neoforged.neoforge.network.registration.PayloadRegistrar;
import org.jetbrains.annotations.Nullable;

import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import java.util.function.Function;

/**
 * The portals of the hall on the server. The arena portal sends the player into the arena open at that moment
 * ({@link ArenaSessions#enter}, the same entry as /arene rejoindre) or answers why not, as it is: in preparation,
 * closed by an admin, none today. A dungeon with a destination takes you there; without one (nothing configured yet)
 * it puts you in its line, and the line empties, in order, the moment its destination exists. Everything is decided
 * here: the client only asks, and a request from a screen is checked against the portal keeper's reach.
 * <p>
 * Coming back from the arena, the player stands in front of the portal ({@link PortalExit}), and the portal waits
 * {@link #RETURN_GRACE} ticks before taking them again: never straight back in.
 */
@EventBusSubscriber(modid = InterregneMod.MODID)
public final class PortalService
{
    public static final String KEEPER = "portier_portails";

    /** The lines of the dungeons. */
    public static final PortalQueues QUEUES = new PortalQueues();

    /** A player walking into a portal is answered at most once in this many ticks, so standing in it does not spam. */
    private static final int WALK_IN_COOLDOWN = 60;
    /** After coming back from the arena, the portal does not take the player again for this long (5 s). */
    public static final int RETURN_GRACE = 100;
    private static final int TICK_PERIOD = 20;

    /**
     * Puts a player at a dungeon's destination: false when it could not be done. Replaceable so tests need no real
     * player connection.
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

    /** Players who touched a portal block during this tick, taken through it at its end ({@link #touched}). */
    private static final java.util.Map<UUID, Touch> TOUCHED = new java.util.LinkedHashMap<>();

    private record Touch(PortalDefs.Def def, ServerLevel level, BlockPos portal)
    {
    }

    public static final String JUST_BACK = "Tu reviens de l'arène : attends un instant avant d'y retourner.";
    public static final String NO_SAFE_EXIT = "Ce portail n'a pas de sortie sûre devant lui : préviens un intendant.";
    public static final String CREATIVE_WALK = "En créatif, clique sur le portail pour entrer dans l'arène.";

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

    // --- what the portal leads to ----------------------------------------------------------------------------

    @Nullable
    private static ServerLevel levelOf(final MinecraftServer server, final PortalConfig.Destination d)
    {
        return server.getLevel(ResourceKey.create(Registries.DIMENSION, d.dimension()));
    }

    /**
     * The arena the portal shows: the open one, else the one being placed, else the one that failed; null when none.
     */
    @Nullable
    private static ArenaDefinition shownArena()
    {
        final String id = switch (ArenaRuntime.status())
        {
            case OPEN -> ArenaRuntime.open();
            case PREPARING -> ArenaRuntime.preparing();
            case FAILED -> ArenaRuntime.failedArena();
            case CLOSED -> null;
        };
        return id == null ? null : Arenas.get(id);
    }

    /**
     * The portal's name: for the arena, "Arène du jour : <the arena open now>", the plain name while there is none.
     */
    public static String name(final PortalDefs.Def def)
    {
        final String base = PortalConfig.name(def);
        if (def.dungeon())
        {
            return base;
        }
        final ArenaDefinition arena = shownArena();
        return arena == null ? base : base + " : " + arena.name();
    }

    /**
     * {@link PortalStatePayload#ACTIVE}, {@link PortalStatePayload#SOON} (a dungeon without destination),
     * {@link PortalStatePayload#UNAVAILABLE}, {@link PortalStatePayload#PREPARING} or {@link PortalStatePayload#CLOSED}.
     */
    public static int status(final MinecraftServer server, final PortalDefs.Def def)
    {
        if (!def.dungeon())
        {
            return switch (ArenaRuntime.status())
            {
                case OPEN -> ArenaSessions.unavailable(server) == null ? PortalStatePayload.ACTIVE : PortalStatePayload.UNAVAILABLE;
                case PREPARING -> PortalStatePayload.PREPARING;
                case FAILED -> PortalStatePayload.UNAVAILABLE;
                case CLOSED -> PortalStatePayload.CLOSED;
            };
        }
        final PortalConfig.Destination d = PortalConfig.destination(def);
        if (d == null)
        {
            return PortalStatePayload.SOON;
        }
        if (levelOf(server, d) == null)
        {
            return PortalStatePayload.UNAVAILABLE;
        }
        // One of Luca's dungeons, still being posed in this world, or reset for its next group
        final DonjonInstances.Instance instance = DonjonInstances.byDimension(d.dimension());
        return instance != null && (!DonjonInstances.posed(server, instance) || DonjonInstances.preparing(instance)) ? PortalStatePayload.PREPARING
                 : PortalStatePayload.ACTIVE;
    }

    /** Whether this destination takes a player now: one of Luca's dungeons is first reset for each new group, which waits in line. */
    private static boolean ready(final MinecraftServer server, final PortalConfig.Destination d)
    {
        final DonjonInstances.Instance instance = DonjonInstances.byDimension(d.dimension());
        return instance == null || DonjonInstances.ready(server, instance);
    }

    /**
     * Whether stepping into this portal takes you somewhere now.
     */
    public static boolean active(final MinecraftServer server, final PortalDefs.Def def)
    {
        return status(server, def) == PortalStatePayload.ACTIVE;
    }

    private static String missingDimension(final String name, final PortalConfig.Destination d)
    {
        return name + " mène à une dimension qui n'existe pas (" + d.dimension() + "). Préviens un intendant.";
    }

    // --- one player, one portal ------------------------------------------------------------------------------

    /**
     * A player uses a portal. The arena: in at once, or why not; {@code portal} is the portal block used, the way back
     * is in front of it (null from the keeper's window: where the player stands). A dungeon: through it if it has a
     * destination, else into its line ({@code toggle}: a second use leaves the line; a player merely standing in the
     * portal never does).
     */
    public static Result use(final ServerPlayer player, final PortalDefs.Def def, final boolean toggle, @Nullable final BlockPos portal,
      final Mover mover)
    {
        if (DonjonInstances.isDungeon(player.level()))
        {
            // Every portal inside a dungeon is its way back
            return DonjonInstances.back(player);
        }
        if (!def.dungeon())
        {
            return enterArena(player, def, portal);
        }
        final MinecraftServer server = player.server;
        final String name = name(def);
        final String line = PortalQueues.key(def);
        final PortalConfig.Destination d = PortalConfig.destination(def);
        if (d != null && status(server, def) != PortalStatePayload.PREPARING)
        {
            final ServerLevel level = levelOf(server, d);
            if (level == null)
            {
                return new Result(missingDimension(name, d), false);
            }
            if (portal != null && DonjonInstances.ticksSinceReturn(player) < DonjonInstances.RETURN_GRACE)
            {
                return new Result(DonjonInstances.JUST_BACK, false);
            }
            if (ready(server, d))
            {
                QUEUES.leave(player.getUUID());
                enterDungeon(player, d, portal);
                return mover.move(player, level, d) ? new Result("Tu franchis le portail : " + name + ".", true)
                         : new Result("Le portail " + name + " n'a pas pu t'emmener.", false);
            }
        }
        final UUID id = player.getUUID();
        if (d == null)
        {
            // No destination yet (the Tour des Souffles): a line here would never move, so nobody is put in one; a place in
            // another dungeon's line is kept
            if (QUEUES.position(line, id) > 0)
            {
                QUEUES.leave(id);
            }
            return new Result(notOpen(name), false);
        }
        if (QUEUES.position(line, id) > 0)
        {
            if (toggle)
            {
                QUEUES.leave(id);
                return new Result("Tu quittes la file de " + name + ".", true);
            }
            return new Result(name + " : tu es toujours en file, place " + QUEUES.position(line, id) + ".", true);
        }
        final int place = QUEUES.join(line, id, server.overworld().getGameTime());
        if (place == 0)
        {
            return new Result("La file de " + name + " est pleine : réessaie plus tard.", false);
        }
        return new Result(name + " se prépare. Tu es inscrit : place " + place + ". Tu y seras envoyé dès son ouverture.", true);
    }

    private static String notOpen(final String name)
    {
        return name + " n'est pas encore ouvert.";
    }

    /**
     * Before going into one of Luca's dungeons: the way back, in front of the portal used, or of the one the player stands in
     * while they wait in its line (else where they stand: the keeper's window, a line left on foot).
     */
    private static void enterDungeon(final ServerPlayer player, final PortalConfig.Destination d, @Nullable final BlockPos portal)
    {
        final DonjonInstances.Instance instance = DonjonInstances.byDimension(d.dimension());
        if (instance != null)
        {
            final CompoundTag departure = PortalExit.inFront(player.serverLevel(), portal == null ? player.blockPosition() : portal, player.position());
            DonjonInstances.enter(player, instance, departure != null ? departure : PortalExit.standing(player));
        }
    }

    public static Result use(final ServerPlayer player, final PortalDefs.Def def, final boolean toggle, @Nullable final BlockPos portal)
    {
        return use(player, def, toggle, portal, REAL_MOVER);
    }

    /**
     * The arena portal: the same entry as /arene rejoindre, its refusal shown as it is, with the way back set in front
     * of the portal. Never right after coming back ({@link #RETURN_GRACE}).
     */
    private static Result enterArena(final ServerPlayer player, final PortalDefs.Def def, @Nullable final BlockPos portal)
    {
        if (ArenaSessions.inGame(player))
        {
            return new Result("Tu es déjà dans l'arène.", false);
        }
        if (ArenaSessions.ticksSinceReturn(player) < RETURN_GRACE)
        {
            return new Result(JUST_BACK, false);
        }
        final String closed = ArenaSessions.unavailable(player.server);
        if (closed != null)
        {
            return new Result(closed, false);
        }
        final CompoundTag departure = portal == null ? PortalExit.standing(player) : PortalExit.inFront(player.serverLevel(), portal, player.position());
        if (departure == null)
        {
            InterregneMod.LOGGER.warn("Cité : portail de l'arène sans sortie sûre en {} (joueur {})", portal == null ? player.blockPosition() : portal,
              player.getGameProfile().getName());
            return new Result(NO_SAFE_EXIT, false);
        }
        final String name = name(def);
        QUEUES.leave(player.getUUID());
        final String refusal = ArenaSessions.enter(player, departure);
        return refusal == null ? new Result("Tu franchis le portail : " + name + ".", true) : new Result(refusal, false);
    }

    /**
     * A player's movement brings them into a portal block: through it at the end of the tick, never from here. The server
     * handles that movement in {@code handleMovePlayer}, which puts the player back at the walked position once the block
     * has answered: taken to the arena meanwhile, they stood for a tick at the portal's coordinates in the arena, out of
     * their starting room, and were thrown out of it as an intruder on arriving (A1).
     */
    public static void touched(final ServerPlayer player, final PortalDefs.Def def, final BlockPos portal)
    {
        TOUCHED.putIfAbsent(player.getUUID(), new Touch(def, player.serverLevel(), portal.immutable()));
    }

    private static void takeThrough(final MinecraftServer server)
    {
        if (TOUCHED.isEmpty())
        {
            return;
        }
        final java.util.Map<UUID, Touch> touched = new java.util.LinkedHashMap<>(TOUCHED);
        TOUCHED.clear();
        touched.forEach((id, touch) -> {
            final ServerPlayer player = server.getPlayerList().getPlayer(id);
            if (player != null && player.isAlive() && player.level() == touch.level())
            {
                walkedIn(player, touch.def(), touch.portal());
            }
        });
    }

    /**
     * A player walks into a portal block: the same, but never leaves a line, and answers at most once a few seconds.
     * A player in creative mode is not pulled into the arena by walking through it (building the hall): a click does it.
     */
    public static void walkedIn(final ServerPlayer player, final PortalDefs.Def def, final BlockPos portal)
    {
        final long now = player.serverLevel().getGameTime();
        final Long last = WALKED_IN.get(player.getUUID());
        if (last != null && now - last < WALK_IN_COOLDOWN)
        {
            return;
        }
        WALKED_IN.put(player.getUUID(), now);
        if (!def.dungeon() && player.gameMode.getGameModeForPlayer() == GameType.CREATIVE)
        {
            player.displayClientMessage(Component.literal(CREATIVE_WALK), true);
            return;
        }
        final Result result = use(player, def, false, portal);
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
                else
                {
                    final Result used = use(player, def, false, null);
                    // The window's line already says « Ta place : N sur M »: the sentence is for a player walking into the portal
                    result = payload.action() == PortalActionPayload.JOIN && used.ok() ? new Result("", true) : used;
                }
            }
            case PortalActionPayload.LEAVE -> result = QUEUES.leave(player.getUUID()) ? new Result("", true)
                                                          : new Result("Tu n'es dans aucune file.", false);
            default -> result = new Result("", true);
        }
        if (ArenaSessions.inGame(player))
        {
            // Gone into the arena: the window would open again over it
            return;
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
        final MinecraftServer server = player.server;
        final List<PortalStatePayload.Row> rows = new ArrayList<>();
        for (final PortalDefs.Def def : PortalDefs.all())
        {
            final String name = name(def);
            final int status = status(server, def);
            if (!def.dungeon())
            {
                final String open = ArenaRuntime.open();
                final int inside = open == null ? 0 : ArenaSessions.playingIn(server, open).size();
                final String why = status == PortalStatePayload.ACTIVE ? "" : ArenaSessions.unavailable(server);
                rows.add(new PortalStatePayload.Row(def.index(), name, false, status, inside, 0, why == null ? "" : why));
                continue;
            }
            final String line = PortalQueues.key(def);
            final String why = status == PortalStatePayload.UNAVAILABLE ? missingDimension(name, PortalConfig.destination(def))
                               : status == PortalStatePayload.SOON ? notOpen(name) : "";
            rows.add(new PortalStatePayload.Row(def.index(), name, true, status, QUEUES.size(line), QUEUES.position(line, player.getUUID()), why));
        }
        return new PortalStatePayload(entity, rows, notice, ok);
    }

    // --- /admin --------------------------------------------------------------------------------------------------

    /** A player in a line: who, and for how many game ticks. */
    public record Waiting(UUID player, String name, long waitedTicks)
    {
    }

    /**
     * @param status    where the arena stands;
     * @param arena     the arena shown at the portal (open, being placed, failed), null when none;
     * @param name      the portal's name as players read it;
     * @param mode      the admins' forcing (rotation, forced, closed);
     * @param inside    the players in a game in the open arena;
     * @param why       what the portal answers now, empty when it takes players.
     */
    public record ArenaView(ArenaRuntime.Status status, @Nullable String arena, String name, ArenaRotation.Mode mode, List<ServerPlayer> inside,
      String why)
    {
    }

    /**
     * @param destination where it leads, null when not set;
     * @param dedicated   whether that destination is a dimension of its own (not a vanilla one): only then are the
     *                    players found in it the dungeon's;
     * @param queue       the line, in order;
     * @param inside      the players in the destination's dimension when it is dedicated, else empty.
     */
    public record DungeonView(PortalDefs.Def def, String name, @Nullable PortalConfig.Destination destination, boolean dedicated,
      List<Waiting> queue, List<ServerPlayer> inside)
    {
    }

    public record AdminView(ArenaView arena, List<DungeonView> dungeons)
    {
    }

    /**
     * What the portals look like for /admin (conception-admin.md 2.8, 2.10), read without changing anything.
     */
    public static AdminView adminView(final MinecraftServer server)
    {
        final PortalDefs.Def arenaDef = PortalDefs.byId(PortalDefs.ARENA);
        final ArenaDefinition shown = shownArena();
        final String open = ArenaRuntime.open();
        final String why = ArenaSessions.unavailable(server);
        final ArenaView arena = new ArenaView(ArenaRuntime.status(), shown == null ? null : shown.id(), name(arenaDef),
          ArenaState.get(server).forcing().mode(), open == null ? List.of() : ArenaSessions.playersIn(server, open), why == null ? "" : why);
        final long now = server.overworld().getGameTime();
        final List<DungeonView> dungeons = new ArrayList<>();
        for (final PortalDefs.Def def : PortalDefs.all())
        {
            if (!def.dungeon())
            {
                continue;
            }
            final String line = PortalQueues.key(def);
            final List<Waiting> queue = new ArrayList<>();
            for (final UUID id : QUEUES.peek(line))
            {
                final ServerPlayer player = server.getPlayerList().getPlayer(id);
                queue.add(new Waiting(id, player == null ? id.toString() : player.getGameProfile().getName(), Math.max(0, now - QUEUES.since(line, id))));
            }
            final PortalConfig.Destination d = PortalConfig.destination(def);
            final boolean dedicated = d != null && !"minecraft".equals(d.dimension().getNamespace());
            final ServerLevel level = dedicated ? levelOf(server, d) : null;
            dungeons.add(new DungeonView(def, name(def), d, dedicated, List.copyOf(queue), level == null ? List.of() : List.copyOf(level.players())));
        }
        return new AdminView(arena, List.copyOf(dungeons));
    }

    // --- emptying the lines --------------------------------------------------------------------------------------

    /**
     * Sends, in order, everybody waiting at a dungeon that now has a destination. Returns how many were sent.
     */
    public static int release(final MinecraftServer server, final Function<UUID, ServerPlayer> finder, final Mover mover)
    {
        int sent = 0;
        for (final PortalDefs.Def def : PortalDefs.all())
        {
            final String line = PortalQueues.key(def);
            if (!def.dungeon() || QUEUES.size(line) == 0 || !active(server, def))
            {
                continue;
            }
            final PortalConfig.Destination d = PortalConfig.destination(def);
            if (!ready(server, d))
            {
                continue;
            }
            final ServerLevel level = levelOf(server, d);
            for (final UUID id : QUEUES.drain(line))
            {
                final ServerPlayer player = finder.apply(id);
                if (player == null || !player.isAlive() || level == null)
                {
                    continue;
                }
                enterDungeon(player, d, null);
                if (mover.move(player, level, d))
                {
                    player.displayClientMessage(Component.literal(name(def) + " s'ouvre : tu y es envoyé."), false);
                    sent++;
                }
            }
        }
        return sent;
    }

    public static int release(final MinecraftServer server)
    {
        return release(server, id -> server.getPlayerList().getPlayer(id), REAL_MOVER);
    }

    @SubscribeEvent
    public static void onServerTick(final ServerTickEvent.Post event)
    {
        final MinecraftServer server = event.getServer();
        takeThrough(server);
        if (server.getTickCount() % TICK_PERIOD != 0)
        {
            return;
        }
        // The Intendance's pause: a wait never runs out while the game is held
        for (final UUID id : fr.kodistan.interregne.admin.Pause.active() ? List.<UUID>of() : QUEUES.expire(server.overworld().getGameTime()))
        {
            final ServerPlayer player = server.getPlayerList().getPlayer(id);
            if (player != null)
            {
                player.displayClientMessage(Component.literal("Ton attente à la salle des portails a expiré : tu n'es plus en file."), false);
            }
        }
        release(server);
    }

    @SubscribeEvent
    public static void onServerStopped(final net.neoforged.neoforge.event.server.ServerStoppedEvent event)
    {
        // A single-player world is reopened in the same process: its lines must not outlive it
        QUEUES.clear();
        WALKED_IN.clear();
        TOUCHED.clear();
    }

    @SubscribeEvent
    public static void onLogout(final PlayerEvent.PlayerLoggedOutEvent event)
    {
        QUEUES.leave(event.getEntity().getUUID());
        WALKED_IN.remove(event.getEntity().getUUID());
        TOUCHED.remove(event.getEntity().getUUID());
    }
}
