package fr.kodistan.interregne.arena.gimmick;

import com.mojang.brigadier.arguments.StringArgumentType;
import com.mojang.brigadier.context.CommandContext;
import fr.kodistan.interregne.InterregneMod;
import fr.kodistan.interregne.arena.ArenaCommands;
import fr.kodistan.interregne.arena.ArenaDefinition;
import fr.kodistan.interregne.arena.ArenaImporter;
import fr.kodistan.interregne.arena.ArenaLayout;
import fr.kodistan.interregne.arena.ArenaLayouts;
import fr.kodistan.interregne.arena.ArenaRuntime;
import fr.kodistan.interregne.arena.ArenaSessions;
import fr.kodistan.interregne.arena.ArenaSounds;
import fr.kodistan.interregne.arena.ArenaTargets;
import fr.kodistan.interregne.arena.Arenas;
import fr.kodistan.interregne.arena.objective.ArenaObjectives;
import fr.kodistan.interregne.network.ArenaEventPayload;
import fr.kodistan.interregne.network.ArenaGimmickPayload;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.commands.Commands;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.Tag;
import net.minecraft.network.chat.Component;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundSource;
import net.neoforged.neoforge.network.PacketDistributor;
import org.jetbrains.annotations.Nullable;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Random;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.function.BiConsumer;
import java.util.function.Supplier;

/**
 * The gimmick and the periodic events of the open arena (mod/docs/arenes-gameplay.md, 2.2 and 2.5): opens and closes
 * the arena's {@link ArenaGimmick}, runs its {@link ArenaEventClock} with the common events (the Frenzy) so that two
 * events never overlap, ticks the gimmick with {@link ArenaTargets#fighters}, and sends each player the
 * {@link ArenaGimmickPayload} that the features fill ({@link #addStateProvider}).
 * <p>
 * Everything runs on {@link ArenaRuntime}'s hooks and timer: the clock only moves while someone plays.
 */
public final class ArenaEvents
{
    /** What a common event (not an arena's own) does at each of its phases; it plays its own sound at the warning. */
    @FunctionalInterface
    public interface CommonEvent
    {
        void onPhase(ServerLevel level, ArenaDefinition arena, ArenaEventClock.Phase phase);
    }

    private record Common(Supplier<ArenaEventClock.Spec> spec, CommonEvent handler)
    {
    }

    /** The state of the open arena, null while none is open. */
    private static final class Open
    {
        final String arena;
        @Nullable
        final ArenaGimmick gimmick;
        final ArenaEventClock clock;
        int ticks;
        /** Game time of the clock's last tick. */
        long tickedAt = Long.MIN_VALUE;

        Open(final String arena, @Nullable final ArenaGimmick gimmick, final ArenaEventClock clock)
        {
            this.arena = arena;
            this.gimmick = gimmick;
            this.clock = clock;
        }
    }

    public static final SoundEvent WARNING_SOUND = ArenaSounds.of("arene.evenement.preavis");
    /** The state is sent at most this often when it changes on its own (countdowns, captures). */
    public static final int PUSH_TICKS = 20;

    private static final Map<String, Common> COMMON = new ConcurrentHashMap<>();
    private static final List<BiConsumer<ServerPlayer, ArenaGimmickPayload.Builder>> PROVIDERS = new CopyOnWriteArrayList<>();
    /** What each player was last sent, as {@link #settled} sees it. */
    private static final Map<UUID, ArenaGimmickPayload> SENT = new ConcurrentHashMap<>();
    @Nullable
    private static volatile Open open;
    private static boolean registered;

    private ArenaEvents()
    {
    }

    /** Called once from {@code ArenaRegistries}: hooks into the arena runtime, and {@code /arene dev evenement|gimmick}. */
    public static synchronized void register()
    {
        if (registered)
        {
            return;
        }
        registered = true;
        ArenaRuntime.addOpenHook(ArenaEvents::onOpened);
        ArenaRuntime.addCloseHook(ArenaEvents::close);
        ArenaRuntime.addTimer(ArenaEvents::tick);
        ArenaSessions.addExitHook(player -> SENT.remove(player.getUUID()));
        ArenaCommands.addDev("evenement", () -> Commands.literal("evenement")
          .then(Commands.argument("id", StringArgumentType.word())
            .executes(context -> devEvent(context, ArenaEventClock.Phase.WARNING))
            .then(Commands.literal("preavis").executes(context -> devEvent(context, ArenaEventClock.Phase.WARNING)))
            .then(Commands.literal("actif").executes(context -> devEvent(context, ArenaEventClock.Phase.ACTIVE)))
            .then(Commands.literal("fin").executes(context -> devEvent(context, ArenaEventClock.Phase.END)))));
        ArenaCommands.addDev("gimmick", () -> Commands.literal("gimmick")
          .then(Commands.argument("quoi", StringArgumentType.word()).executes(ArenaEvents::devGimmick)));
    }

    /**
     * A periodic event of every arena (the Frenzy), run by the same clock as the arena's own: never at the same time.
     *
     * @param id   the id of the spec: given apart, because the parts register before the config is loaded
     * @param spec read only at each opening (its timings come from the config), its id must be {@code id}
     */
    public static void addCommonEvent(final String id, final Supplier<ArenaEventClock.Spec> spec, final CommonEvent handler)
    {
        COMMON.put(id, new Common(spec, handler));
    }

    /** What a feature puts in each player's {@link ArenaGimmickPayload} (objectives, bounty, safe zone, gimmick extras). */
    public static void addStateProvider(final BiConsumer<ServerPlayer, ArenaGimmickPayload.Builder> provider)
    {
        PROVIDERS.add(provider);
    }

    /** For the GameTests, which add providers of their own for the time of a test. */
    public static void removeStateProvider(final BiConsumer<ServerPlayer, ArenaGimmickPayload.Builder> provider)
    {
        PROVIDERS.remove(provider);
    }

    /** The gimmick of the open arena, null without one or without an open arena. */
    @Nullable
    public static ArenaGimmick gimmick()
    {
        final Open state = open;
        return state == null ? null : state.gimmick;
    }

    /**
     * /arene gimmick: the open arena's own event, active at once, without its countdown.
     *
     * @return its id, null when this arena has no gimmick event
     */
    @Nullable
    public static String startGimmick(final ServerLevel level, final ArenaDefinition arena)
    {
        final Open state = open;
        if (state == null || !state.arena.equals(arena.id()) || state.gimmick == null || state.gimmick.events().isEmpty())
        {
            return null;
        }
        final String id = state.gimmick.events().getFirst().id();
        if (!active(id))
        {
            apply(level, arena, ArenaLayouts.get(arena), state, state.clock.force(id, ArenaEventClock.Phase.ACTIVE));
        }
        return id;
    }

    /** The ids of the periodic events of the open arena (its gimmick's and the common ones), empty without one. */
    public static List<String> eventIds()
    {
        final Open state = open;
        return state == null ? List.of() : state.clock.specs().stream().map(ArenaEventClock.Spec::id).toList();
    }

    /**
     * /admin: forces an event of the open arena into a phase, as {@code /arene dev evenement} does, but whoever asks: the
     * admin need not play in the arena.
     *
     * @return null when done, or why not
     */
    @Nullable
    public static String force(final MinecraftServer server, final String id, final ArenaEventClock.Phase phase)
    {
        final Open state = open;
        final ArenaDefinition arena = state == null ? null : Arenas.get(state.arena);
        final ServerLevel level = arena == null ? null : ArenaImporter.level(server, arena);
        if (state == null || level == null)
        {
            return "Aucune arène ouverte.";
        }
        final List<ArenaEventClock.Transition> transitions;
        try
        {
            transitions = state.clock.force(id, phase);
        }
        catch (final IllegalArgumentException e)
        {
            return "Événement inconnu dans cette arène : " + id + ".";
        }
        apply(level, arena, ArenaLayouts.get(arena), state, transitions);
        return null;
    }

    /** What runs now in the open arena ({@link ArenaEventClock.Status#REST} without an open arena). */
    public static ArenaEventClock.Status status()
    {
        final Open state = open;
        return state == null ? ArenaEventClock.Status.REST : state.clock.status();
    }

    /** The next event of the open arena ({@link ArenaEventClock#next}), null without one. */
    @Nullable
    public static ArenaEventClock.Next next()
    {
        final Open state = open;
        return state == null ? null : state.clock.next();
    }

    /**
     * The game time the clock's countdowns are counted from: adding what is left to it gives the same time whether the
     * clock has already ticked in this tick or not.
     */
    public static long clockTime(final ServerLevel level)
    {
        final Open state = open;
        final long now = level.getGameTime();
        return state != null && state.tickedAt == now ? now : now - 1;
    }

    /** Whether this event runs now (announced or active) in the open arena. */
    public static boolean running(final String event)
    {
        final ArenaEventClock.Status status = status();
        return status.running() && status.event().equals(event);
    }

    /** Whether this event is in its active phase now. */
    public static boolean active(final String event)
    {
        final ArenaEventClock.Status status = status();
        return status.phase() == ArenaEventClock.Phase.ACTIVE && status.event().equals(event);
    }

    // ---------------------------------------------------------------------------------------------------------------
    // Opening, closing

    private static void onOpened(final ServerLevel level, final ArenaDefinition arena)
    {
        final Open previous = open;
        if (previous != null)
        {
            final ArenaDefinition before = Arenas.get(previous.arena);
            final ServerLevel beforeLevel = before == null ? null : ArenaImporter.level(level.getServer(), before);
            if (beforeLevel != null)
            {
                close(beforeLevel, before);
            }
            open = null;
        }
        final ArenaLayout layout = ArenaLayouts.get(arena);
        final ArenaGimmick gimmick = Gimmicks.of(layout);
        final List<ArenaEventClock.Spec> specs = new ArrayList<>();
        if (gimmick != null)
        {
            try
            {
                specs.addAll(gimmick.events());
            }
            catch (final RuntimeException e)
            {
                InterregneMod.LOGGER.error("Arène {} : événements du gimmick illisibles", arena.id(), e);
            }
        }
        for (final Map.Entry<String, Common> common : COMMON.entrySet())
        {
            try
            {
                final ArenaEventClock.Spec spec = common.getValue().spec().get();
                if (spec.id().equals(common.getKey()))
                {
                    specs.add(spec);
                }
                else
                {
                    InterregneMod.LOGGER.error("Arène {} : événement commun {} inscrit sous l'id {}", arena.id(), spec.id(), common.getKey());
                }
            }
            catch (final RuntimeException e)
            {
                InterregneMod.LOGGER.error("Arène {} : événement commun illisible", arena.id(), e);
            }
        }
        open = new Open(arena.id(), gimmick, new ArenaEventClock(specs, new Random()));
        SENT.clear();
        if (gimmick != null)
        {
            safely(arena, "ouverture du gimmick", () -> gimmick.onOpen(level, arena, layout));
        }
    }

    /**
     * The arena closes (or the server stops, before the levels are saved): the event running ends (its END phase takes
     * its effects away), then the gimmick puts back what it changed. Harmless when run twice.
     */
    public static void close(final ServerLevel level, final ArenaDefinition arena)
    {
        final Open state = open;
        if (state == null || !state.arena.equals(arena.id()))
        {
            return;
        }
        open = null;
        final ArenaLayout layout = ArenaLayouts.get(arena);
        apply(level, arena, layout, state, state.clock.stop());
        if (state.gimmick != null)
        {
            safely(arena, "fermeture du gimmick", () -> state.gimmick.onClose(level, arena, layout));
        }
        SENT.clear();
    }

    /** From {@code ArenaRuntime} at the server stop, before the levels are saved. */
    public static void stopping(final MinecraftServer server, @Nullable final String arenaId)
    {
        final ArenaDefinition arena = arenaId == null ? null : Arenas.get(arenaId);
        final ServerLevel level = arena == null ? null : ArenaImporter.level(server, arena);
        if (level != null)
        {
            close(level, arena);
        }
        else
        {
            open = null;
        }
    }

    // ---------------------------------------------------------------------------------------------------------------
    // The timer (only while someone plays in the open arena)

    private static void tick(final ServerLevel level, final ArenaDefinition arena, final List<ServerPlayer> players)
    {
        Open state = open;
        if (state == null || !state.arena.equals(arena.id()))
        {
            // Opened before these hooks were there (GameTests), or a stale state
            onOpened(level, arena);
            state = open;
            if (state == null)
            {
                return;
            }
        }
        final ArenaLayout layout = ArenaLayouts.get(arena);
        state.ticks++;
        state.tickedAt = level.getGameTime();
        apply(level, arena, layout, state, state.clock.tick(1));
        if (state.gimmick != null)
        {
            final Open current = state;
            safely(arena, "tick du gimmick", () -> current.gimmick.tick(level, arena, layout, ArenaTargets.fighters(level, arena)));
        }
        if (state.ticks % PUSH_TICKS == 0)
        {
            for (final ServerPlayer player : players)
            {
                push(player);
            }
        }
    }

    private static void apply(final ServerLevel level, final ArenaDefinition arena, final ArenaLayout layout, final Open state,
      final List<ArenaEventClock.Transition> transitions)
    {
        for (final ArenaEventClock.Transition transition : transitions)
        {
            InterregneMod.LOGGER.info("Arène {} : événement {} -> {}", arena.id(), transition.event(), transition.phase());
            if (transition.phase() == ArenaEventClock.Phase.WARNING)
            {
                PacketDistributor.sendToPlayersInDimension(level, ArenaEventPayload.event(transition.event()));
            }
            final Common common = COMMON.get(transition.event());
            if (common != null)
            {
                safely(arena, "événement " + transition.event(), () -> common.handler().onPhase(level, arena, transition.phase()));
            }
            else if (state.gimmick != null)
            {
                safely(arena, "événement " + transition.event(),
                  () -> state.gimmick.onEventPhase(level, arena, layout, transition.event(), transition.phase()));
            }
        }
        if (!transitions.isEmpty())
        {
            pushAll(level.getServer(), arena.id());
        }
    }

    /** The warning of an event that has no sound of its own. */
    static void noticeSound(final ServerLevel level, final ArenaDefinition arena)
    {
        for (final ServerPlayer player : ArenaSessions.playersIn(level.getServer(), arena.id()))
        {
            player.playNotifySound(WARNING_SOUND, SoundSource.MASTER, 1, 1);
        }
    }

    private static void safely(final ArenaDefinition arena, final String what, final Runnable action)
    {
        try
        {
            action.run();
        }
        catch (final RuntimeException e)
        {
            InterregneMod.LOGGER.error("Arène {} : {} en échec", arena.id(), what, e);
        }
    }

    // ---------------------------------------------------------------------------------------------------------------
    // The state sent to each player

    /** The state of the lots 5 to 8 features as this player sees it now. */
    public static ArenaGimmickPayload state(final ServerPlayer player)
    {
        final Open state = open;
        final String arena = ArenaSessions.arenaOf(player);
        final ArenaGimmickPayload.Builder builder = new ArenaGimmickPayload.Builder(arena == null ? "" : arena);
        if (state != null && state.arena.equals(arena))
        {
            final ArenaEventClock.Status status = state.clock.status();
            if (status.running())
            {
                builder.event = status.event();
                builder.phase = status.phase() == ArenaEventClock.Phase.WARNING ? ArenaGimmickPayload.WARNING : ArenaGimmickPayload.ACTIVE;
                builder.ticksLeft = status.ticksLeft();
                builder.phaseTicks = status.phaseTicks();
            }
        }
        for (final BiConsumer<ServerPlayer, ArenaGimmickPayload.Builder> provider : PROVIDERS)
        {
            try
            {
                provider.accept(player, builder);
            }
            catch (final RuntimeException e)
            {
                InterregneMod.LOGGER.error("Arène : état de gimmick en échec pour {}", player.getGameProfile().getName(), e);
            }
        }
        return builder.build();
    }

    /** Sends the player their state if it changed since the last one (features call this at once on a change). */
    public static void push(final ServerPlayer player)
    {
        if (ArenaSessions.arenaOf(player) == null)
        {
            return;
        }
        final ArenaGimmickPayload payload = state(player);
        final ArenaGimmickPayload settled = settled(payload, player.serverLevel());
        if (!settled.equals(SENT.put(player.getUUID(), settled)))
        {
            PacketDistributor.sendToPlayer(player, payload);
        }
    }

    /**
     * The state with each countdown turned into the time it ends at: the client runs them on by itself, so one that only
     * went on is nothing new to send.
     */
    private static ArenaGimmickPayload settled(final ArenaGimmickPayload payload, final ServerLevel level)
    {
        final long objectives = ArenaObjectives.clockTime(level);
        final CompoundTag extra = payload.extra().copy();
        for (final Tag tag : extra.getList(ArenaObjectives.EXTRA_LIST, Tag.TAG_COMPOUND))
        {
            final CompoundTag detail = (CompoundTag) tag;
            for (final String countdown : ArenaObjectives.COUNTDOWNS)
            {
                if (detail.contains(countdown))
                {
                    detail.putLong(countdown, objectives + detail.getInt(countdown));
                }
            }
        }
        return new ArenaGimmickPayload(payload.arena(), payload.event(), payload.phase(),
          payload.eventRunning() ? (int) (clockTime(level) + payload.ticksLeft()) : 0, payload.phaseTicks(), payload.objectives(), payload.bounty(),
          payload.inSafeZone(), extra);
    }

    /** {@link #push} to everyone in the arena, for a change they must not wait {@link #PUSH_TICKS} to see. */
    public static void pushAll(final MinecraftServer server, final String arena)
    {
        for (final ServerPlayer player : ArenaSessions.playersIn(server, arena))
        {
            push(player);
        }
    }

    // ---------------------------------------------------------------------------------------------------------------
    // Dev commands

    /** {@code /arene dev evenement <id> [preavis|actif|fin]}: an event of the open arena forced into a phase. */
    private static int devEvent(final CommandContext<CommandSourceStack> context, final ArenaEventClock.Phase phase)
    {
        final String id = StringArgumentType.getString(context, "id");
        final Open state = open;
        final ArenaDefinition arena = state == null ? null : Arenas.get(state.arena);
        final ServerLevel level = arena == null ? null : ArenaImporter.level(context.getSource().getServer(), arena);
        if (state == null || level == null)
        {
            context.getSource().sendFailure(Component.translatable("interregne.arena.dev.no_arena"));
            return 0;
        }
        final List<ArenaEventClock.Transition> transitions;
        try
        {
            transitions = state.clock.force(id, phase);
        }
        catch (final IllegalArgumentException e)
        {
            final List<String> known = state.clock.specs().stream().map(ArenaEventClock.Spec::id).toList();
            context.getSource().sendFailure(Component.translatable("interregne.arena.dev.event_unknown", id, String.join(", ", known)));
            return 0;
        }
        ArenaCommands.devLog(context.getSource(), "événement " + id + " -> " + phase);
        apply(level, arena, ArenaLayouts.get(arena), state, transitions);
        context.getSource().sendSuccess(() -> Component.translatable("interregne.arena.dev.event", id, phase.name().toLowerCase(java.util.Locale.ROOT)),
          false);
        return 1;
    }

    /** {@code /arene dev gimmick <quoi>}: something of the open arena's gimmick triggered now. */
    private static int devGimmick(final CommandContext<CommandSourceStack> context)
    {
        final String what = StringArgumentType.getString(context, "quoi");
        final Open state = open;
        final ArenaDefinition arena = state == null ? null : Arenas.get(state.arena);
        final ServerLevel level = arena == null ? null : ArenaImporter.level(context.getSource().getServer(), arena);
        if (state == null || level == null || state.gimmick == null)
        {
            context.getSource().sendFailure(Component.translatable("interregne.arena.dev.no_arena"));
            return 0;
        }
        ArenaCommands.devLog(context.getSource(), "gimmick " + what);
        if (!state.gimmick.devTrigger(level, arena, ArenaLayouts.get(arena), what))
        {
            context.getSource().sendFailure(Component.translatable("interregne.arena.dev.unknown", what));
            return 0;
        }
        context.getSource().sendSuccess(() -> Component.translatable("interregne.arena.dev.gimmick", what), false);
        return 1;
    }
}
