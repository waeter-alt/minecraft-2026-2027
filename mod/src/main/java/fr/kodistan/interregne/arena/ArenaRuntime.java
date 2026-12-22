package fr.kodistan.interregne.arena;

import fr.kodistan.interregne.Config;
import fr.kodistan.interregne.InterregneMod;
import fr.kodistan.interregne.arena.gimmick.ArenaEvents;
import net.minecraft.ChatFormatting;
import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;
import net.minecraft.network.protocol.game.ClientboundSetSubtitleTextPacket;
import net.minecraft.network.protocol.game.ClientboundSetTitleTextPacket;
import net.minecraft.network.protocol.game.ClientboundSetTitlesAnimationPacket;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.AABB;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.event.server.ServerStartedEvent;
import net.neoforged.neoforge.event.server.ServerStoppedEvent;
import net.neoforged.neoforge.event.server.ServerStoppingEvent;
import net.neoforged.neoforge.event.tick.ServerTickEvent;
import org.jetbrains.annotations.Nullable;

import fr.kodistan.interregne.admin.Pause;
import java.time.Clock;
import java.time.Duration;
import java.time.LocalDate;
import java.time.ZonedDateTime;
import java.util.List;
import java.util.Objects;
import java.util.Optional;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.function.Consumer;
import java.util.function.Predicate;
import java.util.function.Supplier;

/**
 * Which arena is open right now. Every second the rotation is asked which arena should be; when it changes, the
 * open one closes and the new one is placed again (if {@code arena.autoImport}), then opens. Placing on every opening
 * also repairs what the traps of the day before broke.
 * <p>
 * The lot 2-4 features hook in here (docs/oneshot/mode-pvp-conception.md, 1.4): {@link #onOpened} runs on each of the
 * three ways an arena opens (automatic import, {@link #reimport}, opening without import when autoImport is off),
 * {@link #onClosed} when it closes. What stands in the arena (counter clerks, pedestals) is put back lazily by
 * {@link #ensureFixtures}, which never loads a chunk; timers only run while someone plays in the open arena.
 */
@EventBusSubscriber(modid = InterregneMod.MODID)
public final class ArenaRuntime
{
    @Nullable
    private static String open;
    /** The arena whose import runs before it opens. */
    @Nullable
    private static String opening;
    /**
     * An arena whose import failed is not tried again every second; a command (/arene ouvrir, auto, importer…) retries.
     * Only holds while the rotation still wants it: its next turn in the rotation tries again.
     */
    @Nullable
    private static String failed;
    private static boolean started;
    /** Imports started by the server itself at startup: none in the GameTest server. */
    private static int startupImports;

    private ArenaRuntime()
    {
    }

    /** What a feature does at an opening or a closing, or to put its fixtures back. */
    @FunctionalInterface
    public interface ArenaHook
    {
        void run(ServerLevel level, ArenaDefinition arena);
    }

    private static final List<ArenaHook> OPEN_HOOKS = new CopyOnWriteArrayList<>();
    private static final List<ArenaHook> CLOSE_HOOKS = new CopyOnWriteArrayList<>();
    private static final List<ArenaHook> FIXTURES = new CopyOnWriteArrayList<>();
    private static final List<Timer> TIMERS = new CopyOnWriteArrayList<>();
    /** Fixtures are checked this often while someone plays in the open arena. */
    public static final int FIXTURE_TICKS = 100;

    /** A timer of a feature (pedestals, airdrops), run every tick while someone plays in the open arena. */
    @FunctionalInterface
    public interface Timer
    {
        void tick(ServerLevel level, ArenaDefinition arena, List<ServerPlayer> players);
    }

    public static void addOpenHook(final ArenaHook hook)
    {
        OPEN_HOOKS.add(hook);
    }

    public static void addCloseHook(final ArenaHook hook)
    {
        CLOSE_HOOKS.add(hook);
    }

    /** Puts back what is missing; must do nothing when all is there, and never load a chunk (see {@link #ensureBlock}). */
    public static void addFixture(final ArenaHook fixture)
    {
        FIXTURES.add(fixture);
    }

    public static void addTimer(final Timer timer)
    {
        TIMERS.add(timer);
    }

    /** For the GameTests, which add hooks of their own for the time of a test. */
    public static void removeHook(final Object hook)
    {
        OPEN_HOOKS.remove(hook);
        CLOSE_HOOKS.remove(hook);
        FIXTURES.remove(hook);
        TIMERS.remove(hook);
    }

    /** An arena is open: each feature sets itself up, then the fixtures are put where their chunks are loaded. */
    static void onOpened(final MinecraftServer server, final String id)
    {
        final ArenaDefinition arena = Arenas.get(id);
        final ServerLevel level = arena == null ? null : ArenaImporter.level(server, arena);
        if (level == null)
        {
            return;
        }
        run(OPEN_HOOKS, level, arena, "ouverture");
        ensureFixtures(level, arena);
    }

    /** An arena closed (everyone inside already sent home): each feature takes its things away. */
    static void onClosed(final MinecraftServer server, @Nullable final String id)
    {
        final ArenaDefinition arena = id == null ? null : Arenas.get(id);
        final ServerLevel level = arena == null ? null : ArenaImporter.level(server, arena);
        if (level != null)
        {
            run(CLOSE_HOOKS, level, arena, "fermeture");
        }
    }

    /**
     * Puts back the fixtures of the open arena that are missing, where their chunk is loaded: at an opening, at each
     * entry, and every {@link #FIXTURE_TICKS} while someone plays there. Harmless to call again and again. Nothing for an
     * arena that is not the open one.
     */
    public static void ensureFixtures(final ServerLevel level, final ArenaDefinition arena)
    {
        if (arena.id().equals(open))
        {
            run(FIXTURES, level, arena, "installations");
        }
    }

    private static void run(final List<ArenaHook> hooks, final ServerLevel level, final ArenaDefinition arena, final String what)
    {
        for (final ArenaHook hook : hooks)
        {
            try
            {
                hook.run(level, arena);
            }
            catch (final RuntimeException e)
            {
                InterregneMod.LOGGER.error("Arène {} : crochet de {} en échec", arena.id(), what, e);
            }
        }
    }

    /**
     * Places a block if it is not already there and its chunk is loaded.
     *
     * @return whether it was placed
     */
    public static boolean ensureBlock(final ServerLevel level, final BlockPos pos, final BlockState state)
    {
        if (!level.isLoaded(pos) || level.getBlockState(pos).equals(state))
        {
            return false;
        }
        return level.setBlockAndUpdate(pos, state);
    }

    /**
     * Adds an entity if none that matches stands within one block of the position and the chunk's entities are loaded.
     * Loaded blocks are not enough: entities load after them, and one added before would be a second one once the
     * saved ones arrive.
     *
     * @return the entity added, null when one was there or the chunk's entities are not loaded
     */
    @Nullable
    public static Entity ensureEntity(final ServerLevel level, final BlockPos pos, final Predicate<Entity> matches,
      final Supplier<? extends Entity> make)
    {
        if (!level.areEntitiesLoaded(ChunkPos.asLong(pos)) || !level.getEntities((Entity) null, new AABB(pos).inflate(1), matches).isEmpty())
        {
            return null;
        }
        final Entity entity = make.get();
        entity.moveTo(pos.getX() + 0.5, pos.getY(), pos.getZ() + 0.5, entity.getYRot(), entity.getXRot());
        return level.addFreshEntity(entity) ? entity : null;
    }

    /** The day the arena was last looked at (see {@link #dayChanged}). */
    @Nullable
    private static LocalDate day;
    /** The day whose end was announced to the players inside (see {@link #warnBeforeMidnight}). */
    @Nullable
    private static LocalDate warned;
    /** How long before midnight the players inside are told the arena changes. */
    static final int WARN_SECONDS = 60;

    /** The open arena, or null: none today, or being placed. */
    @Nullable
    public static String open()
    {
        return open;
    }

    /** Where the arena of the moment stands, for the portal of the hall and /admin. */
    public enum Status
    {
        /** {@link #open()} can be entered. */
        OPEN,
        /** {@link #preparing()} is being placed and opens once it is. */
        PREPARING,
        /** The placing of {@link #failedArena()} failed; a command or its next turn in the rotation tries again. */
        FAILED,
        /** No arena: none today, closed by an admin (see {@link ArenaState#forcing()}), or the server not started. */
        CLOSED
    }

    public static Status status()
    {
        if (open != null)
        {
            return Status.OPEN;
        }
        if (opening != null)
        {
            return Status.PREPARING;
        }
        return failed != null ? Status.FAILED : Status.CLOSED;
    }

    /** The arena being placed before it opens, or null. */
    @Nullable
    public static String preparing()
    {
        return opening;
    }

    /** The arena whose placing failed, or null. */
    @Nullable
    public static String failedArena()
    {
        return failed;
    }

    public static int startupImports()
    {
        return startupImports;
    }

    /** Whether the rotation may open this arena on this server. */
    public static boolean openable(final MinecraftServer server, final String id)
    {
        final ArenaDefinition arena = Arenas.get(id);
        return arena != null && arena.openable() && ArenaImporter.level(server, arena) != null;
    }

    @SubscribeEvent
    public static void onServerStarted(final ServerStartedEvent event)
    {
        open = null;
        opening = null;
        failed = null;
        startupImports = 0;
        started = true;
        update(event.getServer(), true);
    }

    /**
     * Before the levels are saved: the gimmick of the open arena puts back what it changed (rising lava, trapdoor
     * floors), or the save would keep it. The closing at {@link #onServerStopped} comes too late for that.
     */
    @SubscribeEvent
    public static void onServerStopping(final ServerStoppingEvent event)
    {
        if (open != null)
        {
            try
            {
                ArenaEvents.stopping(event.getServer(), open);
            }
            catch (final RuntimeException e)
            {
                InterregneMod.LOGGER.error("Arène {} : fermeture du gimmick à l'arrêt en échec", open, e);
            }
        }
    }

    @SubscribeEvent
    public static void onServerStopped(final ServerStoppedEvent event)
    {
        started = false;
        if (open != null)
        {
            // Nothing of the features' state (pedestals, timers) lives on into the next start, in solo especially
            onClosed(event.getServer(), open);
        }
        open = null;
        opening = null;
        ArenaImporter.stopAll();
    }

    @SubscribeEvent
    public static void onServerTick(final ServerTickEvent.Post event)
    {
        if (!started)
        {
            return;
        }
        ArenaImporter.tick();
        if (event.getServer().getTickCount() % 20 == 0)
        {
            update(event.getServer(), false);
        }
        tickOpen(event.getServer());
    }

    /** Timers and fixtures of the open arena, only while someone plays there. */
    private static void tickOpen(final MinecraftServer server)
    {
        final ArenaDefinition arena = open == null ? null : Arenas.get(open);
        final ServerLevel level = arena == null ? null : ArenaImporter.level(server, arena);
        if (level == null)
        {
            return;
        }
        final List<ServerPlayer> players = ArenaSessions.playersIn(server, arena.id());
        if (players.isEmpty())
        {
            return;
        }
        for (final Timer timer : TIMERS)
        {
            try
            {
                timer.tick(level, arena, players);
            }
            catch (final RuntimeException e)
            {
                InterregneMod.LOGGER.error("Arène {} : minuterie en échec", arena.id(), e);
            }
        }
        if (server.getTickCount() % FIXTURE_TICKS == 0)
        {
            ensureFixtures(level, arena);
        }
    }

    /** Whether the timers of the open arena run now: someone plays in it. */
    public static boolean timersRun(final MinecraftServer server)
    {
        return open != null && !ArenaSessions.playersIn(server, open).isEmpty();
    }

    /** Applies a forcing at once rather than at the next second. */
    public static void apply(final MinecraftServer server)
    {
        failed = null;
        update(server, false);
    }

    /**
     * Places an arena again now. The open arena closes for the time of the import, then reopens.
     */
    public static ArenaImporter.Job reimport(final MinecraftServer server, final ArenaDefinition arena,
      final Consumer<ArenaImporter.Result> done)
    {
        final boolean wasOpen = arena.id().equals(open);
        if (wasOpen)
        {
            close(server);
            opening = arena.id();
        }
        return ArenaImporter.start(server, arena, result -> {
            final boolean stillOpening = wasOpen && arena.id().equals(opening);
            if (stillOpening)
            {
                opening = null;
            }
            // Opened here rather than through update(): this runs inside the importer's tick, where starting an
            // import again would modify the jobs being iterated
            if (result.success() && reopens(arena.id(), stillOpening, failed))
            {
                failed = null;
                open = arena.id();
                InterregneMod.LOGGER.info("Arène ouverte : {}", arena.name());
                onOpened(server, arena.id());
            }
            done.accept(result);
        });
    }

    /**
     * Whether a successful re-placing opens the arena: it was open before, or the rotation wants it and only its
     * automatic placing had failed.
     */
    static boolean reopens(final String arena, final boolean stillOpening, @Nullable final String failed)
    {
        return stillOpening || arena.equals(failed);
    }

    /** The failure still to honour once the rotation wants {@code target}: none as soon as it wants another arena. */
    @Nullable
    static String failedFor(@Nullable final String failed, @Nullable final String target)
    {
        return Objects.equals(failed, target) ? failed : null;
    }

    /** Whether the day changed since the last look: the arena of the new day opens with a clean score, even when it is the same arena. */
    static boolean dayChanged(@Nullable final LocalDate known, final LocalDate today)
    {
        return !today.equals(known);
    }

    /** Seconds left before the next midnight, Paris time (23 or 25 h days included). */
    static long secondsToMidnight(final Clock clock)
    {
        final ZonedDateTime now = ZonedDateTime.now(clock.withZone(ArenaRotation.PARIS));
        return Duration.between(now, now.toLocalDate().plusDays(1).atStartOfDay(ArenaRotation.PARIS)).getSeconds();
    }

    /** Whether to tell the players inside now: the open arena is not tomorrow's, midnight is near, and not told yet today. */
    static boolean warnNow(final long secondsLeft, @Nullable final String open, @Nullable final String tomorrow, final boolean toldToday)
    {
        return open != null && !toldToday && secondsLeft <= WARN_SECONDS && !open.equals(tomorrow);
    }

    /**
     * A minute before midnight, the players inside learn that the arena changes and that they will be sent back where
     * they came from (no game is kept on past midnight): a title on screen, and the same in the chat.
     */
    private static void warnBeforeMidnight(final MinecraftServer server, final LocalDate today)
    {
        final Clock clock = Clock.systemUTC();
        final long left = secondsToMidnight(clock);
        if (left > WARN_SECONDS)
        {
            return;
        }
        final String tomorrow = ArenaRotation.open(today.plusDays(1), ArenaState.get(server).forcing(),
          ArenaRotation.parse(Config.ARENA_ROTATION.get()), id -> openable(server, id)).orElse(null);
        if (!warnNow(left, open, tomorrow, today.equals(warned)))
        {
            return;
        }
        warned = today;
        final List<ServerPlayer> players = ArenaSessions.playersIn(server, open);
        if (players.isEmpty())
        {
            return;
        }
        final ArenaDefinition next = tomorrow == null ? null : Arenas.get(tomorrow);
        final Component title = Component.literal("L'arène change à minuit").withStyle(ChatFormatting.GOLD);
        final Component subtitle = Component.literal("Dans " + Math.max(1, left) + " s, tu seras ramené là d'où tu es venu.");
        final Component chat = Component.literal("Minuit dans " + Math.max(1, left) + " s : l'arène change"
          + (next == null ? "" : " (demain : " + next.name() + ")") + ", tu seras ramené là d'où tu es venu.").withStyle(ChatFormatting.GOLD);
        for (final ServerPlayer player : players)
        {
            player.connection.send(new ClientboundSetTitlesAnimationPacket(10, 100, 20));
            player.connection.send(new ClientboundSetSubtitleTextPacket(subtitle));
            player.connection.send(new ClientboundSetTitleTextPacket(title));
            player.sendSystemMessage(chat);
        }
        InterregneMod.LOGGER.info("Arène {} : fin de journée annoncée à {} joueur(s)", open, players.size());
    }

    private static void update(final MinecraftServer server, final boolean startup)
    {
        final LocalDate today = ArenaRotation.today(Clock.systemUTC());
        if (dayChanged(day, today))
        {
            day = today;
            ArenaScoring.newOpening();
        }
        if (!startup && open != null)
        {
            warnBeforeMidnight(server, today);
        }
        final Optional<String> wanted = ArenaRotation.open(today, ArenaState.get(server).forcing(),
          ArenaRotation.parse(Config.ARENA_ROTATION.get()), id -> openable(server, id));
        // The admin pause closes the arena (portal included); it reopens at the resume (Pause calls apply)
        final String target = Pause.active() ? null : wanted.orElse(null);
        failed = failedFor(failed, target);
        if (Objects.equals(target, open) || (target != null && (target.equals(opening) || target.equals(failed))))
        {
            return;
        }
        if (open != null)
        {
            close(server);
        }
        opening = null;
        if (target == null)
        {
            return;
        }
        final ArenaDefinition arena = Arenas.get(target);
        if (!ArenaImporter.autoImport())
        {
            open = target;
            InterregneMod.LOGGER.info("Arène ouverte : {} (pose automatique coupée)", arena.name());
            onOpened(server, target);
            return;
        }
        if (startup)
        {
            startupImports++;
        }
        opening = target;
        ArenaImporter.start(server, arena, result -> {
            if (target.equals(opening))
            {
                opening = null;
                if (result.success())
                {
                    open = target;
                    InterregneMod.LOGGER.info("Arène ouverte : {}", arena.name());
                    onOpened(server, target);
                }
                else
                {
                    failed = target;
                }
            }
        });
    }

    private static void close(final MinecraftServer server)
    {
        // Everyone inside goes home at once (at midnight they were told a minute before, warnBeforeMidnight)
        InterregneMod.LOGGER.info("Arène fermée : {}", open);
        final String closing = open;
        open = null;
        // Pause, midnight or an admin's change: the kits bought are refunded to whoever is inside.
        // TODO Duncan à confirmer : remboursement du kit au changement d'arène de minuit.
        for (final ServerPlayer player : ArenaSessions.playersIn(server, closing))
        {
            ArenaSessions.safely(player, "remboursement des kits", () -> ArenaLoadout.refundKits(player));
        }
        ArenaSessions.closeArena(server, closing);
        ArenaScoring.newOpening();
        onClosed(server, closing);
    }
}
