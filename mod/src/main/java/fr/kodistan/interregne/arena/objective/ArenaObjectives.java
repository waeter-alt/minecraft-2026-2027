package fr.kodistan.interregne.arena.objective;

import com.mojang.brigadier.arguments.StringArgumentType;
import com.mojang.brigadier.context.CommandContext;
import fr.kodistan.interregne.Config;
import fr.kodistan.interregne.InterregneMod;
import fr.kodistan.interregne.arena.ArenaCamps;
import fr.kodistan.interregne.arena.ArenaIncognito;
import fr.kodistan.interregne.arena.ArenaCommands;
import fr.kodistan.interregne.arena.ArenaDefinition;
import fr.kodistan.interregne.arena.ArenaImporter;
import fr.kodistan.interregne.arena.ArenaLayout;
import fr.kodistan.interregne.arena.ArenaLayouts;
import fr.kodistan.interregne.arena.ArenaObjectiveParts;
import fr.kodistan.interregne.arena.ArenaPace;
import fr.kodistan.interregne.arena.ArenaPickups;
import fr.kodistan.interregne.arena.ArenaRuntime;
import fr.kodistan.interregne.arena.ArenaScoring;
import fr.kodistan.interregne.arena.ArenaSessions;
import fr.kodistan.interregne.arena.ArenaSounds;
import fr.kodistan.interregne.arena.ArenaTargets;
import fr.kodistan.interregne.arena.Arenas;
import fr.kodistan.interregne.arena.gimmick.ArenaEventClock;
import fr.kodistan.interregne.arena.gimmick.ArenaEvents;
import fr.kodistan.interregne.arena.gimmick.ArenaGimmick;
import fr.kodistan.interregne.arena.gimmick.Gimmicks;
import fr.kodistan.interregne.colony.ColonyColors;
import fr.kodistan.interregne.network.ArenaEventPayload;
import fr.kodistan.interregne.network.ArenaGimmickPayload;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.commands.Commands;
import net.minecraft.core.BlockPos;
import net.minecraft.core.particles.DustParticleOptions;
import net.minecraft.core.particles.ParticleOptions;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.network.PacketDistributor;
import org.jetbrains.annotations.Nullable;
import org.joml.Vector3f;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Random;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.function.Predicate;

/**
 * The objectives of the open arena (mod/docs/arenes-gameplay.md, 2.4 and 6), read from {@code ArenaLayout.objectives}:
 * <ul>
 *   <li>{@code zone} (king of the hill): one side alone inside fills the bar (an enemy side alone drains it first), two
 *   sides freeze it (contested), nobody lets it go down slowly. Full: every player of the side inside is paid, the next
 *   place is shown at once and opens {@code objectiveMoveSeconds} later. A hill nobody stands on moves after
 *   {@code objectiveTimeoutSeconds}. It is never put on a place the gimmick has {@linkplain ArenaGimmick#submerged
 *   drowned}, and leaves one at once when it is. The client draws it from the state sent to it, no particle.</li>
 *   <li>{@code porteur} (relic): picked up by walking over it, the carrier glows; holding it {@code carrierHoldSeconds}
 *   is one capture, then it goes back to a base. Dropped where its carrier dies, back to its base 10 s later; back at
 *   once when its carrier leaves the arena.</li>
 *   <li>{@code porte} (golden door): opens at one of its places every {@code intervalle} s, the first one through wins,
 *   then it closes; the next place is known (and shown) before it opens.</li>
 * </ul>
 * Payment goes through {@link ArenaScoring#objective}, whose guards make a capture without an active opponent pay
 * nothing (the HUD says it). The capture time, the places used and the number of hills follow {@link ArenaPace}.
 * Gimmicks hook in with {@link #addCaptureListener} and the queries ({@link #carrier}, {@link #setEnabled}, {@link #drop}).
 */
public final class ArenaObjectives
{
    public static final String ZONE = "zone";
    public static final String CARRIER = "porteur";
    public static final String DOOR = "porte";

    /** A dropped relic waits this long on the ground, then goes back to its base. */
    public static final int DROP_SECONDS = 10;
    /**
     * Whoever was just paid for a relic cannot take it back before this delay, nor before stepping off it: otherwise a
     * single-base relic is farmed by standing on it.
     */
    public static final int REPICK_SECONDS = 10;
    /** Door defaults, for an entry without {@code intervalle}, {@code duree} or {@code premiere}. */
    public static final int DOOR_INTERVAL_SECONDS = 60;
    public static final int DOOR_OPEN_SECONDS = 30;
    public static final int DOOR_FIRST_SECONDS = 15;
    static final double DOOR_RADIUS = 1.5;
    static final double DOOR_HEIGHT = 3;
    /** How near a relic a player passes to pick it up (horizontally), and its vertical reach. */
    static final double PICKUP_RADIUS = 1.5;
    /** An announcement stays in the state this long (a player who arrives later does not see an old one). */
    static final int ANNOUNCE_TICKS = 60;
    /** Particles of the relics and doors, this often. */
    static final int PARTICLE_TICKS = 10;

    public static final SoundEvent CAPTURE_SOUND = ArenaSounds.of("arene.objectif.capture");
    public static final SoundEvent CONTEST_SOUND = ArenaSounds.of("arene.objectif.conteste");

    /** Keys of the state's {@code extra}: the list of per-objective details, and the last announcement. */
    public static final String EXTRA_LIST = "objectifs";
    public static final String EXTRA_ANNOUNCE = "objectif_annonce";
    /** In a detail: ticks before it opens, ticks before it is held or closes, ticks before a dropped relic goes back. */
    /** Present when the event running, or about to, makes the hill deadly ({@link ArenaGimmick#menaces}). */
    public static final String MENACE = "menace";
    private static final String WAIT = "attente";
    private static final String LEFT = "reste";
    private static final String ON_GROUND = "sol";
    /** The keys of a detail that go down by themselves, in ticks. */
    public static final List<String> COUNTDOWNS = List.of(WAIT, LEFT, ON_GROUND);

    /** What a gimmick does when an objective is taken (Forge, Feu de la tour, Noyau, Cœur, Porte dorée). */
    @FunctionalInterface
    public interface CaptureListener
    {
        /**
         * @param where   the place taken (hill centre, the carrier's position, the door)
         * @param winners the players paid (the side inside the hill, the carrier, the first through the door)
         */
        void onCapture(ServerLevel level, ArenaDefinition arena, ArenaLayout.Objective objective, Vec3 where, List<ServerPlayer> winners);
    }

    /** A side of the melee: a colony, or a player on their own without one. */
    record Side(String key, String name, UUID first, int colony)
    {
        static Side of(final ServerPlayer player)
        {
            final Integer colony = ArenaCamps.colonyOf(player);
            return new Side(colony == null ? "p" + player.getUUID() : "c" + colony, player.getGameProfile().getName(), player.getUUID(),
              colony == null ? -1 : colony);
        }
    }

    private abstract static class Live
    {
        final ArenaLayout.Objective def;
        boolean enabled;

        Live(final ArenaLayout.Objective def)
        {
            this.def = def;
            this.enabled = !def.options().has("auDepart") || def.options().get("auDepart").getAsBoolean();
        }
    }

    private static final class Hill
    {
        int place;
        /** Capture ticks gained by {@link #side}. */
        int got;
        @Nullable
        Side side;
        boolean contested;
        /** The {@link Side#key} of each side standing in it. */
        Set<String> inside = Set.of();
        /** Ticks before it opens at {@link #place}, 0 when open. */
        int wait;
        /** Ticks open since it came to this place. */
        int open;
    }

    private static final class Zone extends Live
    {
        final List<Hill> hills = new ArrayList<>();

        Zone(final ArenaLayout.Objective def)
        {
            super(def);
        }
    }

    private static final class Carrier extends Live
    {
        int place;
        @Nullable
        UUID carrier;
        String carrierName = "";
        int colony = -1;
        int held;
        /** Where it lies after a death, null at its base or carried. */
        @Nullable
        Vec3 ground;
        @Nullable
        UUID droppedBy;
        int dropLeft;
        @Nullable
        Vec3 lastGround;
        @Nullable
        UUID entity;
        /** The last one paid, kept off the relic for {@link #REPICK_SECONDS} and until off its reach. */
        @Nullable
        UUID winner;
        int winnerLeft;
        final ItemStack item;

        Carrier(final ArenaLayout.Objective def)
        {
            super(def);
            this.item = item(def);
        }
    }

    private static final class Door extends Live
    {
        /** The place open now, -1 while closed. */
        int place = -1;
        /** The place it opens at next. */
        int next;
        /** Ticks left open, or before it opens. */
        int left;

        Door(final ArenaLayout.Objective def)
        {
            super(def);
        }
    }

    private record Announce(int seq, int tick, String key, String who, UUID whoId, int colony, String objective)
    {
    }

    private static final class Open
    {
        final String arena;
        final ArenaLayout layout;
        final List<Live> objectives = new ArrayList<>();
        final Random random = new Random();
        int players;
        int ticks;
        /** Game time of the last tick. */
        long tickedAt = Long.MIN_VALUE;
        @Nullable
        Announce announce;

        Open(final String arena, final ArenaLayout layout)
        {
            this.arena = arena;
            this.layout = layout;
        }
    }

    private static final List<CaptureListener> CAPTURE_LISTENERS = new CopyOnWriteArrayList<>();
    private static final AtomicInteger SEQ = new AtomicInteger();
    @Nullable
    private static volatile Open open;
    /** GameTests: the arena's own timer does nothing, the test ticks by hand. */
    private static volatile boolean manual;
    /** GameTests: the drowned hill places, in place of the gimmick's answer. */
    @Nullable
    private static volatile Predicate<BlockPos> submergedForTest;
    @Nullable
    private static volatile Predicate<BlockPos> menacedForTest;

    private ArenaObjectives()
    {
    }

    // ---------------------------------------------------------------------------------------------------------------
    // Hooks (from ArenaObjectiveParts)

    public static void register()
    {
        ArenaRuntime.addOpenHook(ArenaObjectives::onOpened);
        ArenaRuntime.addCloseHook(ArenaObjectives::onClosed);
        ArenaRuntime.addTimer((level, arena, players) -> {
            if (!manual)
            {
                tick(level, arena, players);
            }
        });
        ArenaSessions.addDeathHook(ArenaObjectives::onDeath);
        ArenaSessions.addExitHook(ArenaObjectives::onExit);
        ArenaEvents.addStateProvider(ArenaObjectives::provide);
        ArenaCommands.addDev("objectif", () -> Commands.literal("objectif")
          .then(Commands.argument("id", StringArgumentType.word())
            .executes(context -> dev(context, false))
            .then(Commands.literal("capturer").executes(context -> dev(context, true)))));
    }

    public static void addCaptureListener(final CaptureListener listener)
    {
        CAPTURE_LISTENERS.add(listener);
    }

    public static void removeCaptureListener(final CaptureListener listener)
    {
        CAPTURE_LISTENERS.remove(listener);
    }

    private static void onOpened(final ServerLevel level, final ArenaDefinition arena)
    {
        ensure(level, arena);
    }

    private static void onClosed(final ServerLevel level, final ArenaDefinition arena)
    {
        final Open state = open;
        if (state != null && state.arena.equals(arena.id()))
        {
            clear(level, state);
            open = null;
        }
    }

    /** The state of the arena, built again when its layout changed (a /reload, a GameTest's override). */
    private static Open ensure(final ServerLevel level, final ArenaDefinition arena)
    {
        final ArenaLayout layout = ArenaLayouts.get(arena);
        final Open state = open;
        if (state != null && state.arena.equals(arena.id()) && state.layout == layout)
        {
            return state;
        }
        if (state != null)
        {
            final ArenaDefinition before = Arenas.get(state.arena);
            final ServerLevel beforeLevel = before == null ? null : ArenaImporter.level(level.getServer(), before);
            clear(beforeLevel == null ? level : beforeLevel, state);
        }
        final Open fresh = new Open(arena.id(), layout);
        for (final ArenaLayout.Objective objective : layout.objectives())
        {
            switch (objective.type())
            {
                case ZONE -> fresh.objectives.add(new Zone(objective));
                case CARRIER -> fresh.objectives.add(new Carrier(objective));
                case DOOR ->
                {
                    final Door door = new Door(objective);
                    door.next = fresh.random.nextInt(objective.positions().size());
                    door.left = seconds(objective, "premiere", DOOR_FIRST_SECONDS) * 20;
                    fresh.objectives.add(door);
                }
                default -> InterregneMod.LOGGER.warn("Arène {} : objectif {} de type inconnu {}", arena.id(), objective.id(), objective.type());
            }
        }
        open = fresh;
        return fresh;
    }

    /** Entities gone, the glow taken from the carriers. */
    private static void clear(final ServerLevel level, final Open state)
    {
        for (final Live live : state.objectives)
        {
            if (live instanceof Carrier carrier)
            {
                final ServerPlayer player = carrier.carrier == null ? null : level.getServer().getPlayerList().getPlayer(carrier.carrier);
                if (player != null)
                {
                    player.removeEffect(MobEffects.GLOWING);
                }
                show(level, carrier, null);
            }
        }
    }

    // ---------------------------------------------------------------------------------------------------------------
    // The timer

    static void tick(final ServerLevel level, final ArenaDefinition arena, final List<ServerPlayer> players)
    {
        final Open state = ensure(level, arena);
        if (state.objectives.isEmpty())
        {
            return;
        }
        state.ticks++;
        state.tickedAt = level.getGameTime();
        state.players = (int) players.stream().filter(player -> !ArenaIncognito.is(player)).count();
        final List<ServerPlayer> fighters = ArenaTargets.fighters(level, arena);
        for (final Live live : state.objectives)
        {
            try
            {
                if (live instanceof Zone zone)
                {
                    tickZone(level, arena, state, zone, fighters);
                }
                else if (live instanceof Carrier carrier)
                {
                    tickCarrier(level, arena, state, carrier, fighters);
                }
                else if (live instanceof Door door)
                {
                    tickDoor(level, arena, state, door, fighters);
                }
            }
            catch (final RuntimeException e)
            {
                InterregneMod.LOGGER.error("Arène {} : objectif {} en échec", arena.id(), live.def.id(), e);
            }
        }
    }

    // Zone -----------------------------------------------------------------------------------------------------------

    private static int captureTicks(final Open state)
    {
        return ArenaPace.captureSeconds(state.players, Config.ARENA_OBJECTIVE_CAPTURE_MIN.get(), Config.ARENA_OBJECTIVE_CAPTURE_MAX.get()) * 20;
    }

    private static void tickZone(final ServerLevel level, final ArenaDefinition arena, final Open state, final Zone zone,
      final List<ServerPlayer> fighters)
    {
        if (!zone.enabled)
        {
            zone.hills.clear();
            return;
        }
        final int wanted = Math.max(1, Math.min(ArenaPace.activeHills(state.players), zone.def.positions().size()));
        while (zone.hills.size() < wanted)
        {
            final int place = pickHill(level, arena, state, zone.def, taken(zone, null), -1);
            if (submerged(level, state, zone.def.positions().get(place)))
            {
                break;
            }
            final Hill hill = new Hill();
            hill.place = place;
            zone.hills.add(hill);
        }
        for (int i = zone.hills.size() - 1; i >= 0 && zone.hills.size() > wanted; i--)
        {
            final Hill hill = zone.hills.get(i);
            if (hill.got == 0 && !hill.contested)
            {
                zone.hills.remove(i);
            }
        }
        final int captureTicks = captureTicks(state);
        final int timeout = Config.ARENA_OBJECTIVE_TIMEOUT_SECONDS.get() * 20;
        for (final Hill hill : List.copyOf(zone.hills))
        {
            if (submerged(level, state, zone.def.positions().get(hill.place)))
            {
                final int dry = pickHill(level, arena, state, zone.def, taken(zone, hill), hill.place);
                // Nowhere dry to go: it stays where it is rather than jump from one drowned place to another
                if (!submerged(level, state, zone.def.positions().get(dry)))
                {
                    move(level, arena, state, zone, hill, hill.wait);
                    announce(level, arena, state, "moved", null, zone.def.id());
                }
            }
            if (hill.wait > 0)
            {
                if (--hill.wait == 0)
                {
                    announce(level, arena, state, "opened", null, zone.def.id());
                }
                continue;
            }
            hill.open++;
            final Set<String> before = hill.inside;
            final Map<String, List<ServerPlayer>> inside = new LinkedHashMap<>();
            final Map<String, Side> sides = new LinkedHashMap<>();
            for (final ServerPlayer fighter : fighters)
            {
                if (inHill(zone.def, hill.place, fighter.position()))
                {
                    final Side side = Side.of(fighter);
                    inside.computeIfAbsent(side.key(), key -> new ArrayList<>()).add(fighter);
                    sides.putIfAbsent(side.key(), side);
                }
            }
            hill.inside = Set.copyOf(sides.keySet());
            if (inside.isEmpty())
            {
                hill.contested = false;
                // Nobody: the bar goes down at half the pace
                if (hill.got > 0 && hill.open % 2 == 0)
                {
                    hill.got--;
                }
                if (hill.got == 0)
                {
                    hill.side = null;
                    if (hill.open >= timeout)
                    {
                        move(level, arena, state, zone, hill, 0);
                        announce(level, arena, state, "moved", null, zone.def.id());
                    }
                }
            }
            else if (inside.size() > 1)
            {
                if (!hill.contested)
                {
                    hill.contested = true;
                    for (final List<ServerPlayer> list : inside.values())
                    {
                        for (final ServerPlayer player : list)
                        {
                            player.playNotifySound(CONTEST_SOUND, SoundSource.MASTER, 1, 1);
                        }
                    }
                }
            }
            else
            {
                hill.contested = false;
                final Side side = sides.values().iterator().next();
                if (hill.side == null || hill.side.key().equals(side.key()))
                {
                    if (hill.side == null)
                    {
                        hill.side = side;
                    }
                    hill.got = Math.min(captureTicks, hill.got + 1);
                }
                else
                {
                    // An enemy alone drains the bar twice as fast, then takes it over
                    hill.got = Math.max(0, hill.got - 2);
                    if (hill.got == 0)
                    {
                        hill.side = side;
                    }
                }
                if (hill.got >= captureTicks)
                {
                    captureHill(level, arena, state, zone, hill, inside.get(side.key()), side);
                }
            }
            if (!hill.inside.equals(before))
            {
                ArenaEvents.pushAll(level.getServer(), arena.id());
            }
        }
    }

    private static void captureHill(final ServerLevel level, final ArenaDefinition arena, final Open state, final Zone zone, final Hill hill,
      final List<ServerPlayer> winners, final Side side)
    {
        final Vec3 where = center(zone.def, hill.place);
        for (final ServerPlayer winner : winners)
        {
            pay(winner, zone.def);
        }
        announce(level, arena, state, "captured", side, zone.def.id());
        burst(level, arena, where);
        tellListeners(level, arena, zone.def, where, winners);
        move(level, arena, state, zone, hill, Config.ARENA_OBJECTIVE_MOVE_SECONDS.get() * 20);
    }

    /** The hill goes to another place, open after {@code wait} ticks (at once for 0). */
    private static void move(final ServerLevel level, final ArenaDefinition arena, final Open state, final Zone zone, final Hill hill, final int wait)
    {
        hill.place = pickHill(level, arena, state, zone.def, taken(zone, hill), hill.place);
        hill.got = 0;
        hill.side = null;
        hill.contested = false;
        hill.inside = Set.of();
        hill.open = 0;
        hill.wait = wait;
    }

    private static List<Integer> taken(final Zone zone, @Nullable final Hill except)
    {
        final List<Integer> taken = new ArrayList<>();
        for (final Hill hill : zone.hills)
        {
            if (hill != except)
            {
                taken.add(hill.place);
            }
        }
        return taken;
    }

    static boolean inHill(final ArenaLayout.Objective def, final int place, final Vec3 at)
    {
        final BlockPos pos = def.positions().get(place);
        final double dx = at.x - (pos.getX() + 0.5);
        final double dz = at.z - (pos.getZ() + 0.5);
        final double radius = def.radius();
        return dx * dx + dz * dz <= radius * radius && at.y >= pos.getY() - 1 && at.y <= pos.getY() + def.height();
    }

    private static Vec3 center(final ArenaLayout.Objective def, final int place)
    {
        final BlockPos pos = def.positions().get(place);
        return new Vec3(pos.getX() + 0.5, pos.getY(), pos.getZ() + 0.5);
    }

    // Carrier --------------------------------------------------------------------------------------------------------

    private static void tickCarrier(final ServerLevel level, final ArenaDefinition arena, final Open state, final Carrier carrier,
      final List<ServerPlayer> fighters)
    {
        if (!carrier.enabled)
        {
            show(level, carrier, null);
            return;
        }
        if (carrier.carrier == null)
        {
            if (carrier.ground != null && --carrier.dropLeft <= 0)
            {
                backToBase(level, arena, state, carrier, true);
            }
            final Vec3 at = carrier.ground != null ? carrier.ground : base(carrier);
            releaseWinner(level, arena, carrier, at);
            for (final ServerPlayer fighter : fighters)
            {
                if (fighter.getUUID().equals(carrier.winner))
                {
                    continue;
                }
                if (reaches(fighter.position(), at))
                {
                    pickUp(level, arena, state, carrier, fighter);
                    return;
                }
            }
            show(level, carrier, at);
            if (state.ticks % PARTICLE_TICKS == 0)
            {
                column(level, arena, at, carrier.ground != null ? ParticleTypes.SMOKE : ParticleTypes.END_ROD);
            }
            return;
        }
        final ServerPlayer player = level.getServer().getPlayerList().getPlayer(carrier.carrier);
        if (player == null || !ArenaTargets.isFighter(player, arena))
        {
            drop(level, arena, state, carrier, player);
            return;
        }
        if (player.onGround())
        {
            carrier.lastGround = player.position();
        }
        carrier.held++;
        if (carrier.held % 20 == 1)
        {
            player.addEffect(new MobEffectInstance(MobEffects.GLOWING, 40, 0, false, false, false));
        }
        if (state.ticks % 4 == 0)
        {
            send(level, arena, dust(carrier.colony, false), player.getX(), player.getY() + 2.3, player.getZ(), 3, 0.2, 0.1, 0.2, 0);
        }
        if (carrier.held >= Config.ARENA_CARRIER_HOLD_SECONDS.get() * 20)
        {
            final Vec3 where = player.position();
            pay(player, carrier.def);
            announce(level, arena, state, "captured", Side.of(player), carrier.def.id());
            burst(level, arena, where);
            player.removeEffect(MobEffects.GLOWING);
            carrier.carrier = null;
            carrier.held = 0;
            carrier.winner = player.getUUID();
            carrier.winnerLeft = REPICK_SECONDS * 20;
            carrier.place = pickPlace(arena, state, carrier.def, List.of(), carrier.place);
            tellListeners(level, arena, carrier.def, where, List.of(player));
        }
    }

    private static void releaseWinner(final ServerLevel level, final ArenaDefinition arena, final Carrier carrier, final Vec3 at)
    {
        if (carrier.winner == null)
        {
            return;
        }
        if (carrier.winnerLeft > 0)
        {
            carrier.winnerLeft--;
        }
        final ServerPlayer winner = level.getServer().getPlayerList().getPlayer(carrier.winner);
        if (winner == null || !ArenaTargets.isFighter(winner, arena) || carrier.winnerLeft <= 0 && !reaches(winner.position(), at))
        {
            carrier.winner = null;
            carrier.winnerLeft = 0;
        }
    }

    private static boolean reaches(final Vec3 player, final Vec3 item)
    {
        final double dx = player.x - item.x;
        final double dz = player.z - item.z;
        final double dy = item.y - player.y;
        return dx * dx + dz * dz <= PICKUP_RADIUS * PICKUP_RADIUS && dy >= -1.5 && dy <= 2.5;
    }

    private static void pickUp(final ServerLevel level, final ArenaDefinition arena, final Open state, final Carrier carrier, final ServerPlayer player)
    {
        final Side side = Side.of(player);
        carrier.carrier = player.getUUID();
        carrier.carrierName = side.name();
        carrier.colony = side.colony();
        carrier.held = 0;
        carrier.ground = null;
        carrier.droppedBy = null;
        carrier.winner = null;
        carrier.winnerLeft = 0;
        carrier.lastGround = player.position();
        player.addEffect(new MobEffectInstance(MobEffects.GLOWING, 40, 0, false, false, false));
        show(level, carrier, null);
        ArenaPickups.tell(player, ArenaPickups.RELIC_KIND + BuiltInRegistries.ITEM.getKey(carrier.item.getItem()), player.position().add(0, 0.6, 0),
          ArenaPickups.RELIC_COLOR);
        announce(level, arena, state, "carrier", side, carrier.def.id());
    }

    /** The carrier is gone (dead, out of the box): the relic lies where they were, or where they last stood. */
    private static void drop(final ServerLevel level, final ArenaDefinition arena, final Open state, final Carrier carrier,
      @Nullable final ServerPlayer player)
    {
        Vec3 at = player != null && player.level() == level && player.getY() >= arena.deathBelow() ? player.position() : carrier.lastGround;
        if (at == null)
        {
            at = base(carrier);
        }
        if (player != null)
        {
            player.removeEffect(MobEffects.GLOWING);
        }
        carrier.droppedBy = carrier.carrier;
        carrier.carrier = null;
        carrier.held = 0;
        carrier.ground = new Vec3(at.x, at.y + 0.25, at.z);
        carrier.dropLeft = DROP_SECONDS * 20;
        show(level, carrier, carrier.ground);
        announce(level, arena, state, "dropped", null, carrier.def.id());
    }

    private static void backToBase(final ServerLevel level, final ArenaDefinition arena, final Open state, final Carrier carrier, final boolean tell)
    {
        if (carrier.carrier != null)
        {
            final ServerPlayer player = level.getServer().getPlayerList().getPlayer(carrier.carrier);
            if (player != null)
            {
                player.removeEffect(MobEffects.GLOWING);
            }
        }
        carrier.carrier = null;
        carrier.held = 0;
        carrier.ground = null;
        carrier.droppedBy = null;
        carrier.dropLeft = 0;
        show(level, carrier, carrier.enabled ? base(carrier) : null);
        if (tell)
        {
            announce(level, arena, state, "returned", null, carrier.def.id());
        }
    }

    private static Vec3 base(final Carrier carrier)
    {
        final BlockPos pos = carrier.def.positions().get(carrier.place);
        return new Vec3(pos.getX() + 0.5, pos.getY() + 0.25, pos.getZ() + 0.5);
    }

    /** The entity seen at {@code at}, none for null; never loads a chunk. */
    private static void show(final ServerLevel level, final Carrier carrier, @Nullable final Vec3 at)
    {
        final Entity entity = carrier.entity == null ? null : level.getEntity(carrier.entity);
        if (at == null)
        {
            if (entity != null)
            {
                entity.discard();
            }
            carrier.entity = null;
            return;
        }
        if (entity instanceof ArenaCarriedEntity shown && !shown.isRemoved())
        {
            if (shown.position().distanceToSqr(at) > 1.0E-4)
            {
                shown.setPos(at);
            }
            shown.setDropped(carrier.ground != null);
            return;
        }
        if (!level.isLoaded(BlockPos.containing(at)))
        {
            return;
        }
        final ArenaCarriedEntity fresh = ArenaObjectiveParts.CARRIED.get().create(level);
        if (fresh == null)
        {
            return;
        }
        fresh.setPos(at);
        fresh.setItem(carrier.item);
        fresh.setDropped(carrier.ground != null);
        level.addFreshEntity(fresh);
        carrier.entity = fresh.getUUID();
    }

    private static ItemStack item(final ArenaLayout.Objective def)
    {
        if (def.options().has("objet"))
        {
            final ResourceLocation id = ResourceLocation.tryParse(def.options().get("objet").getAsString());
            final Item item = id == null ? null : BuiltInRegistries.ITEM.getOptional(id).orElse(null);
            if (item != null && item != Items.AIR)
            {
                return new ItemStack(item);
            }
            InterregneMod.LOGGER.warn("Objectif {} : objet {} introuvable, étoile du Nether à la place", def.id(), def.options().get("objet"));
        }
        return new ItemStack(Items.NETHER_STAR);
    }

    // Door -----------------------------------------------------------------------------------------------------------

    private static void tickDoor(final ServerLevel level, final ArenaDefinition arena, final Open state, final Door door, final List<ServerPlayer> fighters)
    {
        if (!door.enabled)
        {
            return;
        }
        if (door.place < 0)
        {
            if (--door.left <= 0)
            {
                openDoor(level, arena, state, door);
            }
            else if (door.left <= 200 && state.ticks % PARTICLE_TICKS == 0)
            {
                // The last 10 s: a light where it will open
                column(level, arena, doorCenter(door.def, door.next), ParticleTypes.WAX_ON);
            }
            return;
        }
        for (final ServerPlayer fighter : fighters)
        {
            if (inDoor(door.def, door.place, fighter.position()))
            {
                final Vec3 where = doorCenter(door.def, door.place);
                pay(fighter, door.def);
                announce(level, arena, state, "captured", Side.of(fighter), door.def.id());
                burst(level, arena, where);
                closeDoor(arena, state, door);
                tellListeners(level, arena, door.def, where, List.of(fighter));
                return;
            }
        }
        if (--door.left <= 0)
        {
            closeDoor(arena, state, door);
            return;
        }
        if (state.ticks % 5 == 0)
        {
            doorParticles(level, arena, door);
        }
    }

    private static void openDoor(final ServerLevel level, final ArenaDefinition arena, final Open state, final Door door)
    {
        door.place = door.next;
        door.left = seconds(door.def, "duree", DOOR_OPEN_SECONDS) * 20;
        announce(level, arena, state, "opened", null, door.def.id());
    }

    private static void closeDoor(final ArenaDefinition arena, final Open state, final Door door)
    {
        final int was = door.place;
        door.place = -1;
        door.next = pickPlace(arena, state, door.def, List.of(), was);
        door.left = seconds(door.def, "intervalle", DOOR_INTERVAL_SECONDS) * 20;
    }

    static boolean inDoor(final ArenaLayout.Objective def, final int place, final Vec3 at)
    {
        final BlockPos pos = def.positions().get(place);
        final double radius = def.options().has("rayon") ? def.radius() : DOOR_RADIUS;
        final double height = def.options().has("hauteur") ? def.height() : DOOR_HEIGHT;
        final double dx = at.x - (pos.getX() + 0.5);
        final double dz = at.z - (pos.getZ() + 0.5);
        return dx * dx + dz * dz <= radius * radius && at.y >= pos.getY() - 0.5 && at.y <= pos.getY() + height;
    }

    private static Vec3 doorCenter(final ArenaLayout.Objective def, final int place)
    {
        final BlockPos pos = def.positions().get(place);
        return new Vec3(pos.getX() + 0.5, pos.getY(), pos.getZ() + 0.5);
    }

    private static int seconds(final ArenaLayout.Objective def, final String field, final int fallback)
    {
        return def.options().has(field) ? Math.max(1, (int) Math.round(def.options().get(field).getAsDouble())) : fallback;
    }

    // ---------------------------------------------------------------------------------------------------------------
    // Shared steps

    /**
     * Another place for an objective: among the 2 most central with few players ({@link ArenaPace#centralOnly}), never
     * one taken by another hill, never {@code current} when there is a choice.
     */
    private static int pickPlace(final ArenaDefinition arena, final Open state, final ArenaLayout.Objective def, final List<Integer> taken,
      final int current)
    {
        return pickPlace(arena, state, def, List.of(), taken, current);
    }

    /** {@link #pickPlace} for a hill: the places drowned or that the event makes deadly are set aside, unless none is left. */
    private static int pickHill(final ServerLevel level, final ArenaDefinition arena, final Open state, final ArenaLayout.Objective def,
      final List<Integer> taken, final int current)
    {
        final List<Integer> drowned = new ArrayList<>();
        final List<Integer> unsafe = new ArrayList<>();
        for (int i = 0; i < def.positions().size(); i++)
        {
            final boolean under = submerged(level, state, def.positions().get(i));
            if (under)
            {
                drowned.add(i);
            }
            if (under || menaced(state, def.positions().get(i)))
            {
                unsafe.add(i);
            }
        }
        return pickPlace(arena, state, def, unsafe.size() < def.positions().size() ? unsafe : drowned, taken, current);
    }

    /** Whether the event running, or about to, makes this place deadly. */
    private static boolean menaced(final Open state, final BlockPos pos)
    {
        final Predicate<BlockPos> test = menacedForTest;
        if (test != null)
        {
            return test.test(pos);
        }
        final ArenaGimmick gimmick = Gimmicks.of(state.layout);
        return gimmick != null && gimmick.menaces(state.layout, ArenaEvents.status(), pos);
    }

    private static boolean submerged(final ServerLevel level, final Open state, final BlockPos pos)
    {
        final Predicate<BlockPos> test = submergedForTest;
        if (test != null)
        {
            return test.test(pos);
        }
        final ArenaGimmick gimmick = Gimmicks.of(state.layout);
        return gimmick != null && gimmick.submerged(level, pos);
    }

    private static int pickPlace(final ArenaDefinition arena, final Open state, final ArenaLayout.Objective def, final List<Integer> drowned,
      final List<Integer> taken, final int current)
    {
        final List<BlockPos> positions = def.positions();
        final List<Integer> places = new ArrayList<>();
        for (int i = 0; i < positions.size(); i++)
        {
            places.add(i);
        }
        if (drowned.size() < places.size())
        {
            places.removeAll(drowned);
        }
        if (ArenaPace.centralOnly(state.players) && places.size() > 2)
        {
            final double cx = (arena.box().minX() + arena.box().maxX() + 1) / 2.0;
            final double cz = (arena.box().minZ() + arena.box().maxZ() + 1) / 2.0;
            places.sort(Comparator.comparingDouble(i -> {
                final BlockPos pos = positions.get(i);
                return (pos.getX() + 0.5 - cx) * (pos.getX() + 0.5 - cx) + (pos.getZ() + 0.5 - cz) * (pos.getZ() + 0.5 - cz);
            }));
            places.subList(2, places.size()).clear();
        }
        final List<Integer> free = new ArrayList<>(places);
        free.removeAll(taken);
        free.remove(Integer.valueOf(current));
        if (free.isEmpty())
        {
            free.addAll(places);
            free.removeAll(taken);
        }
        if (free.isEmpty())
        {
            return current >= 0 ? current : 0;
        }
        return free.get(state.random.nextInt(free.size()));
    }

    /** Pays one winner through the arena score (its guards: idle, no opponent); 0 when it paid nothing. */
    private static int pay(final ServerPlayer player, final ArenaLayout.Objective def)
    {
        return ArenaScoring.objective(player, def.id(), def.points());
    }

    private static void tellListeners(final ServerLevel level, final ArenaDefinition arena, final ArenaLayout.Objective def, final Vec3 where,
      final List<ServerPlayer> winners)
    {
        for (final CaptureListener listener : CAPTURE_LISTENERS)
        {
            try
            {
                listener.onCapture(level, arena, def, where, List.copyOf(winners));
            }
            catch (final RuntimeException e)
            {
                InterregneMod.LOGGER.error("Arène {} : écouteur de capture de {} en échec", arena.id(), def.id(), e);
            }
        }
    }

    /**
     * Told to the whole arena: the HUD shows it in big for 3 s ({@link #EXTRA_ANNOUNCE}), a capture also goes in the kill
     * feed, with a sound for everyone.
     *
     * @param key {@code captured}, {@code carrier}, {@code dropped}, {@code returned}, {@code moved} or {@code opened}
     */
    private static void announce(final ServerLevel level, final ArenaDefinition arena, final Open state, final String key, @Nullable final Side side,
      final String objective)
    {
        final MinecraftServer server = level.getServer();
        state.announce = new Announce(SEQ.incrementAndGet(), server.getTickCount(), key, side == null ? "" : side.name(),
          side == null ? ArenaEventPayload.NOBODY : side.first(), side == null ? -1 : side.colony(), objective);
        InterregneMod.LOGGER.info("Arène {} : objectif {} {}{}", arena.id(), objective, key, side == null ? "" : " (" + side.name() + ")");
        if (key.equals("captured") && side != null)
        {
            PacketDistributor.sendToPlayersInDimension(level, ArenaEventPayload.objective(side.first(), side.name(), side.colony(), objective));
        }
        final float pitch = switch (key)
        {
            case "captured" -> 1F;
            case "carrier" -> 1.4F;
            case "opened" -> 0.8F;
            default -> 0.6F;
        };
        final float volume = key.equals("captured") ? 1F : 0.6F;
        for (final ServerPlayer player : ArenaSessions.playersIn(server, arena.id()))
        {
            player.playNotifySound(CAPTURE_SOUND, SoundSource.MASTER, volume, pitch);
            ArenaEvents.push(player);
        }
    }

    // Particles ------------------------------------------------------------------------------------------------------

    private static void send(final ServerLevel level, final ArenaDefinition arena, final ParticleOptions particle, final double x, final double y,
      final double z, final int count, final double dx, final double dy, final double dz, final double speed)
    {
        for (final ServerPlayer player : ArenaSessions.playersIn(level.getServer(), arena.id()))
        {
            if (player.level() == level)
            {
                level.sendParticles(player, particle, true, x, y, z, count, dx, dy, dz, speed);
            }
        }
    }

    private static DustParticleOptions dust(final int colony, final boolean contested)
    {
        if (contested)
        {
            return new DustParticleOptions(new Vector3f(1F, 0.15F, 0.15F), 1.6F);
        }
        final Integer rgb = colony >= 0 ? ColonyColors.ofColony(colony, false) : null;
        if (rgb != null)
        {
            return new DustParticleOptions(new Vector3f((rgb >> 16 & 0xFF) / 255F, (rgb >> 8 & 0xFF) / 255F, (rgb & 0xFF) / 255F), 1.6F);
        }
        return new DustParticleOptions(new Vector3f(1F, 0.8F, 0.25F), 1.6F);
    }

    private static void column(final ServerLevel level, final ArenaDefinition arena, final Vec3 at, final ParticleOptions particle)
    {
        // Count 0: the deltas are the speed, straight up
        for (int i = 0; i < 3; i++)
        {
            send(level, arena, particle, at.x, at.y + 0.5 + i, at.z, 0, 0, 1, 0, 0.25);
        }
    }

    private static void doorParticles(final ServerLevel level, final ArenaDefinition arena, final Door door)
    {
        final Vec3 c = doorCenter(door.def, door.place);
        final double radius = door.def.options().has("rayon") ? door.def.radius() : DOOR_RADIUS;
        final DustParticleOptions gold = new DustParticleOptions(new Vector3f(1F, 0.82F, 0.2F), 1.8F);
        for (int i = 0; i < 12; i++)
        {
            final double angle = Math.PI * 2 * i / 12;
            send(level, arena, gold, c.x + Math.cos(angle) * radius, c.y + 1.5 + Math.sin(angle) * 1.4, c.z, 1, 0, 0, 0, 0);
        }
        send(level, arena, ParticleTypes.WAX_ON, c.x, c.y + 1.5, c.z, 4, radius / 2, 0.8, radius / 2, 0);
    }

    /** A capture, seen from the whole arena. */
    private static void burst(final ServerLevel level, final ArenaDefinition arena, final Vec3 at)
    {
        send(level, arena, ParticleTypes.FIREWORK, at.x, at.y + 1, at.z, 60, 0.6, 0.8, 0.6, 0.25);
        send(level, arena, ParticleTypes.TOTEM_OF_UNDYING, at.x, at.y + 1.5, at.z, 40, 0.4, 1, 0.4, 0.5);
    }

    // ---------------------------------------------------------------------------------------------------------------
    // Deaths and exits

    private static void onDeath(final ServerPlayer player)
    {
        final Open state = open;
        final ArenaDefinition arena = state == null ? null : Arenas.get(state.arena);
        final ServerLevel level = arena == null ? null : ArenaImporter.level(player.server, arena);
        if (level == null)
        {
            return;
        }
        for (final Live live : state.objectives)
        {
            if (live instanceof Carrier carrier && player.getUUID().equals(carrier.carrier))
            {
                drop(level, arena, state, carrier, player);
            }
        }
    }

    /** Out of the arena (logout, command, closing): a relic they carry, or dropped at the death that came with it, is back at once. */
    private static void onExit(final ServerPlayer player)
    {
        final Open state = open;
        final ArenaDefinition arena = state == null ? null : Arenas.get(state.arena);
        final ServerLevel level = arena == null ? null : ArenaImporter.level(player.server, arena);
        if (level == null)
        {
            return;
        }
        for (final Live live : state.objectives)
        {
            if (live instanceof Carrier carrier && (player.getUUID().equals(carrier.carrier) || player.getUUID().equals(carrier.droppedBy)))
            {
                player.removeEffect(MobEffects.GLOWING);
                backToBase(level, arena, state, carrier, true);
            }
        }
    }

    // ---------------------------------------------------------------------------------------------------------------
    // The state each player is sent

    private static void provide(final ServerPlayer player, final ArenaGimmickPayload.Builder builder)
    {
        final Open state = open;
        if (state == null || !state.arena.equals(builder.arena))
        {
            return;
        }
        final boolean unpaid = ArenaScoring.objectiveUnpaid(player) != null;
        final ListTag details = new ListTag();
        final int holdTicks = Config.ARENA_CARRIER_HOLD_SECONDS.get() * 20;
        final int captureTicks = captureTicks(state);
        for (final Live live : state.objectives)
        {
            if (!live.enabled)
            {
                continue;
            }
            final String id = live.def.id();
            if (live instanceof Zone zone)
            {
                for (final Hill hill : zone.hills)
                {
                    final CompoundTag detail = detail(builder.objectives.size());
                    if (hill.wait > 0)
                    {
                        detail.putInt(WAIT, hill.wait);
                    }
                    if (menaced(state, zone.def.positions().get(hill.place)))
                    {
                        detail.putBoolean(MENACE, true);
                    }
                    detail.putFloat("rayon", (float) zone.def.radius());
                    detail.putFloat("hauteur", (float) zone.def.height());
                    details.add(detail);
                    builder.objectives.add(new ArenaGimmickPayload.Objective(id, ZONE, center(zone.def, hill.place),
                      Math.min(1F, (float) hill.got / captureTicks), hill.side == null ? -1 : hill.side.colony(),
                      hill.side == null ? "" : hill.side.name(), hill.contested, unpaid));
                }
            }
            else if (live instanceof Carrier carrier)
            {
                final CompoundTag detail = detail(builder.objectives.size());
                Vec3 pos = carrier.ground != null ? carrier.ground : base(carrier);
                if (carrier.carrier != null)
                {
                    final ServerPlayer holder = player.server.getPlayerList().getPlayer(carrier.carrier);
                    if (holder != null)
                    {
                        pos = holder.position().add(0, 2.2, 0);
                    }
                    detail.putUUID("porteur", carrier.carrier);
                    detail.putInt(LEFT, Math.max(0, holdTicks - carrier.held));
                }
                if (carrier.ground != null)
                {
                    detail.putInt(ON_GROUND, carrier.dropLeft);
                }
                details.add(detail);
                builder.objectives.add(new ArenaGimmickPayload.Objective(id, CARRIER, pos, Math.min(1F, (float) carrier.held / holdTicks),
                  carrier.carrier == null ? -1 : carrier.colony, carrier.carrier == null ? "" : carrier.carrierName, false, unpaid));
            }
            else if (live instanceof Door door)
            {
                final CompoundTag detail = detail(builder.objectives.size());
                final boolean opened = door.place >= 0;
                detail.putInt(opened ? LEFT : WAIT, door.left);
                details.add(detail);
                final int total = seconds(door.def, "duree", DOOR_OPEN_SECONDS) * 20;
                builder.objectives.add(new ArenaGimmickPayload.Objective(id, DOOR, doorCenter(door.def, opened ? door.place : door.next),
                  opened ? Math.min(1F, (float) door.left / total) : 0F, -1, "", false, unpaid));
            }
        }
        if (!details.isEmpty())
        {
            builder.extra.put(EXTRA_LIST, details);
        }
        final Announce announce = state.announce;
        if (announce != null && player.server.getTickCount() - announce.tick() <= ANNOUNCE_TICKS)
        {
            final CompoundTag tag = new CompoundTag();
            tag.putInt("seq", announce.seq());
            tag.putString("cle", announce.key());
            tag.putString("qui", announce.who());
            tag.putUUID("uuid", announce.whoId());
            tag.putInt("camp", announce.colony());
            tag.putString("obj", announce.objective());
            builder.extra.put(EXTRA_ANNOUNCE, tag);
        }
    }

    private static CompoundTag detail(final int index)
    {
        final CompoundTag tag = new CompoundTag();
        tag.putInt("i", index);
        return tag;
    }

    // ---------------------------------------------------------------------------------------------------------------
    // For the gimmicks

    /** Who carries the relic {@code id} of the open arena now, null for nobody. */
    @Nullable
    public static UUID carrier(final String id)
    {
        final Live live = find(id);
        return live instanceof Carrier carrier ? carrier.carrier : null;
    }

    /** The game time the countdowns are counted from, as {@link ArenaEvents#clockTime}. */
    public static long clockTime(final ServerLevel level)
    {
        final Open state = open;
        final long now = level.getGameTime();
        return state != null && state.tickedAt == now ? now : now - 1;
    }

    /**
     * Who stands in an objective with a circle.
     *
     * @param sides how many sides
     * @param mine  the player's own is one of them
     */
    public record Presence(String id, int sides, boolean mine)
    {
    }

    /** One per objective with a circle; with two hills, the one the player stands in, else the nearest. */
    public static List<Presence> presence(final ServerPlayer player)
    {
        final Open state = open;
        final List<Presence> list = new ArrayList<>();
        if (state == null)
        {
            return list;
        }
        final String mine = Side.of(player).key();
        for (final Live live : state.objectives)
        {
            if (live instanceof Zone zone && zone.enabled && !zone.hills.isEmpty())
            {
                final Hill hill = zone.hills.stream().min(Comparator.<Hill>comparingInt(h -> inHill(zone.def, h.place, player.position()) ? 0 : 1)
                  .thenComparingDouble(h -> center(zone.def, h.place).distanceToSqr(player.position()))).orElseThrow();
                list.add(new Presence(zone.def.id(), hill.inside.size(), hill.inside.contains(mine)));
            }
        }
        return list;
    }

    /** Whether this player carries an objective of the open arena. */
    public static boolean carries(final ServerPlayer player)
    {
        final Open state = open;
        if (state == null)
        {
            return false;
        }
        for (final Live live : state.objectives)
        {
            if (live instanceof Carrier carrier && player.getUUID().equals(carrier.carrier))
            {
                return true;
            }
        }
        return false;
    }

    /** Makes the player drop what they carry where they stand (the Jungle's storm). */
    public static void drop(final ServerPlayer player)
    {
        final Open state = open;
        final ArenaDefinition arena = state == null ? null : Arenas.get(state.arena);
        final ServerLevel level = arena == null ? null : ArenaImporter.level(player.server, arena);
        if (level == null)
        {
            return;
        }
        for (final Live live : state.objectives)
        {
            if (live instanceof Carrier carrier && player.getUUID().equals(carrier.carrier))
            {
                drop(level, arena, state, carrier, player);
            }
        }
    }

    /**
     * An objective on or off (an entry with {@code "auDepart": false} starts off, for a gimmick to bring it in: the
     * Flame at each blackout). Off, a relic goes back to its base and disappears.
     */
    public static void setEnabled(final MinecraftServer server, final String id, final boolean enabled)
    {
        final Open state = open;
        final Live live = find(id);
        final ArenaDefinition arena = state == null ? null : Arenas.get(state.arena);
        final ServerLevel level = arena == null ? null : ArenaImporter.level(server, arena);
        if (live == null || level == null || live.enabled == enabled)
        {
            return;
        }
        live.enabled = enabled;
        if (live instanceof Carrier carrier)
        {
            backToBase(level, arena, state, carrier, false);
        }
        if (enabled)
        {
            announce(level, arena, state, "opened", null, id);
        }
    }

    @Nullable
    private static Live find(final String id)
    {
        final Open state = open;
        if (state == null)
        {
            return null;
        }
        for (final Live live : state.objectives)
        {
            if (live.def.id().equals(id))
            {
                return live;
            }
        }
        return null;
    }

    // ---------------------------------------------------------------------------------------------------------------
    // /arene dev objectif <id> [capturer]

    private static int dev(final CommandContext<CommandSourceStack> context, final boolean capture)
    {
        final String id = StringArgumentType.getString(context, "id");
        final String openId = ArenaRuntime.open();
        final ArenaDefinition arena = openId == null ? null : Arenas.get(openId);
        final ServerLevel level = arena == null ? null : ArenaImporter.level(context.getSource().getServer(), arena);
        if (level == null)
        {
            context.getSource().sendFailure(Component.translatable("interregne.arena.dev.no_arena"));
            return 0;
        }
        final ServerPlayer player = capture ? ArenaCommands.devPlayer(context) : null;
        if (capture && player == null)
        {
            return 0;
        }
        ensure(level, arena);
        if (!trigger(level, arena, id, player))
        {
            context.getSource().sendFailure(Component.translatable("interregne.arena.dev.unknown", id));
            return 0;
        }
        ArenaCommands.devLog(context.getSource(), "objectif " + id + (capture ? " capturé" : " apparu"));
        context.getSource().sendSuccess(() -> Component.translatable("interregne.arena.dev.objective", id, capture ? "capturé" : "apparu"), false);
        return 1;
    }

    /**
     * The objective {@code id} brought in now (a hill opened elsewhere, the relic at its base, the door opened), or, with
     * a {@code capturer}, taken by them at once.
     *
     * @return false for an id the open arena does not have
     */
    public static boolean trigger(final ServerLevel level, final ArenaDefinition arena, final String id, @Nullable final ServerPlayer capturer)
    {
        final Open state = ensure(level, arena);
        final Live live = find(id);
        if (live == null)
        {
            return false;
        }
        live.enabled = true;
        if (live instanceof Zone zone)
        {
            if (zone.hills.isEmpty())
            {
                final Hill hill = new Hill();
                hill.place = pickHill(level, arena, state, zone.def, List.of(), -1);
                zone.hills.add(hill);
            }
            final Hill hill = zone.hills.get(0);
            if (capturer == null)
            {
                move(level, arena, state, zone, hill, 0);
                announce(level, arena, state, "opened", null, id);
            }
            else
            {
                hill.wait = 0;
                captureHill(level, arena, state, zone, hill, List.of(capturer), Side.of(capturer));
            }
        }
        else if (live instanceof Carrier carrier)
        {
            backToBase(level, arena, state, carrier, capturer == null);
            if (capturer != null)
            {
                pickUp(level, arena, state, carrier, capturer);
                carrier.held = Config.ARENA_CARRIER_HOLD_SECONDS.get() * 20 - 1;
                tickCarrier(level, arena, state, carrier, List.of(capturer));
            }
        }
        else if (live instanceof Door door)
        {
            if (door.place < 0)
            {
                openDoor(level, arena, state, door);
            }
            if (capturer != null)
            {
                final Vec3 where = doorCenter(door.def, door.place);
                pay(capturer, door.def);
                announce(level, arena, state, "captured", Side.of(capturer), id);
                burst(level, arena, where);
                closeDoor(arena, state, door);
                tellListeners(level, arena, door.def, where, List.of(capturer));
            }
        }
        return true;
    }

    /**
     * {@code /arene dev match moi|ennemi}: the first hill of the open arena half taken, by the player's side or by one that
     * is not there. It lives on from there: the bar goes down with nobody inside.
     *
     * @return false in an arena without a hill
     */
    public static boolean halfTaken(final ServerLevel level, final ArenaDefinition arena, final ServerPlayer player, final boolean byThem)
    {
        final Open state = ensure(level, arena);
        for (final Live live : state.objectives)
        {
            if (live instanceof Zone zone)
            {
                if (zone.hills.isEmpty())
                {
                    trigger(level, arena, zone.def.id(), null);
                }
                final Hill hill = zone.hills.get(0);
                hill.wait = 0;
                hill.side = byThem ? new Side("dev", "Ennemi", ArenaEventPayload.NOBODY, -1) : Side.of(player);
                hill.got = captureTicks(state) / 2;
                ArenaEvents.pushAll(level.getServer(), arena.id());
                return true;
            }
        }
        return false;
    }

    // ---------------------------------------------------------------------------------------------------------------
    // GameTests

    /** The timer of the arena leaves the objectives alone, the test ticks them with {@link #tickForTest}. */
    public static void manualForTest(final boolean byHand)
    {
        manual = byHand;
    }

    /** The hill places {@code drowned} says are under, in place of the gimmick's; null gives the gimmick back. */
    public static void submergedForTest(@Nullable final Predicate<BlockPos> drowned)
    {
        submergedForTest = drowned;
    }

    /** The hill places {@code deadly} says the event threatens, in place of the gimmick's; null gives the gimmick back. */
    public static void menacedForTest(@Nullable final Predicate<BlockPos> deadly)
    {
        menacedForTest = deadly;
    }

    /** Ticks the objectives of the open arena {@code ticks} times, with the players in it now. */
    public static void tickForTest(final ServerLevel level, final ArenaDefinition arena, final int ticks)
    {
        for (int i = 0; i < ticks; i++)
        {
            tick(level, arena, ArenaSessions.playersIn(level.getServer(), arena.id()));
        }
    }

    /** Everything forgotten (the entities taken away), to start from the layout as it is now. */
    public static void resetForTest(final ServerLevel level)
    {
        final Open state = open;
        if (state != null)
        {
            clear(level, state);
        }
        open = null;
    }

    /** The place index of hill {@code index} of {@code id}, -1 without it. */
    public static int hillPlace(final String id, final int index)
    {
        final Live live = find(id);
        return live instanceof Zone zone && index < zone.hills.size() ? zone.hills.get(index).place : -1;
    }

    /** Capture progress of the hill, 0 to 1. */
    public static float hillProgress(final ServerLevel level, final String id, final int index)
    {
        final Live live = find(id);
        final Open state = open;
        if (!(live instanceof Zone zone) || state == null || index >= zone.hills.size())
        {
            return 0;
        }
        return Math.min(1F, (float) zone.hills.get(index).got / captureTicks(state));
    }

    public static boolean hillContested(final String id, final int index)
    {
        final Live live = find(id);
        return live instanceof Zone zone && index < zone.hills.size() && zone.hills.get(index).contested;
    }

    /** Ticks before the hill opens at its new place, 0 when open. */
    public static int hillWait(final String id, final int index)
    {
        final Live live = find(id);
        return live instanceof Zone zone && index < zone.hills.size() ? zone.hills.get(index).wait : -1;
    }

    public static int hillCount(final String id)
    {
        final Live live = find(id);
        return live instanceof Zone zone ? zone.hills.size() : 0;
    }

    /** Where the relic lies after a death, null at its base or carried. */
    @Nullable
    public static Vec3 groundOf(final String id)
    {
        final Live live = find(id);
        return live instanceof Carrier carrier ? carrier.ground : null;
    }

    /** Whether the relic is at its base, nobody carrying it and not on the ground. */
    public static boolean atBase(final String id)
    {
        final Live live = find(id);
        return live instanceof Carrier carrier && carrier.carrier == null && carrier.ground == null;
    }

    /** Ticks the relic has been held. */
    public static int heldTicks(final String id)
    {
        final Live live = find(id);
        return live instanceof Carrier carrier ? carrier.held : 0;
    }

    /** The place the door is open at, -1 while closed. */
    public static int doorPlace(final String id)
    {
        final Live live = find(id);
        return live instanceof Door door ? door.place : -1;
    }

    /** The place the door opens at next. */
    public static int doorNext(final String id)
    {
        final Live live = find(id);
        return live instanceof Door door ? door.next : -1;
    }
}
