package fr.kodistan.interregne.arena.gimmick;

import fr.kodistan.interregne.Config;
import fr.kodistan.interregne.arena.ArenaCamps;
import fr.kodistan.interregne.arena.ArenaDeath;
import fr.kodistan.interregne.arena.ArenaDefinition;
import fr.kodistan.interregne.arena.ArenaLayout;
import fr.kodistan.interregne.arena.ArenaLayouts;
import fr.kodistan.interregne.arena.ArenaSessions;
import fr.kodistan.interregne.arena.ArenaSounds;
import fr.kodistan.interregne.arena.ArenaTargets;
import fr.kodistan.interregne.arena.ArenaZoneBonuses;
import fr.kodistan.interregne.arena.objective.ArenaObjectives;
import fr.kodistan.interregne.network.ArenaFxPayload;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.network.PacketDistributor;
import org.jetbrains.annotations.Nullable;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import java.util.function.BiConsumer;

/**
 * The gimmick of Les Ténèbres (type {@code tenebres}, mod/docs/arenes-gameplay.md, 4.6): one sees a little, one hears
 * everything, then nothing at all.
 * <ul>
 *   <li><b>The noise.</b> The sculk sensors of the build are listening points ({@code gimmick.capteurs}). Sprinting,
 *   jumping, landing from a height, striking or shooting within {@code noiseRadius} of one sends a <i>wave</i> to the
 *   enemies within {@link #WAVE_RANGE} (an {@link ArenaFxPayload} {@code tenebres / onde}, drawn through the walls by
 *   the client) and a heartbeat heard at {@link #HEARTBEAT_RANGE}. Crouching, or on a black carpet or black wool, the
 *   moves are silent; a blow never is.</li>
 *   <li><b>The blackout</b> ({@code panne}). Its warning is the flicker itself (3 s, drawn by the client); then, for its
 *   whole length, Darkness on every living player of the arena, put again every second (a death clears it), the waves
 *   twice as big. The Flame turns up at the sanctuary at the first one and stays.</li>
 *   <li><b>The Flame</b> (objective {@code flamme}, a relic). Its carrier glows (the objectives do it) and lights
 *   {@link #FLAME_RADIUS} blocks around them, with no light block: during a blackout, no Darkness within that reach, and
 *   the client opens its black fog around them.</li>
 * </ul>
 * One instance for the server: one arena is open at a time.
 */
public final class TenebresGimmick implements ArenaGimmick
{
    public static final TenebresGimmick INSTANCE = new TenebresGimmick();
    /** After the Flame is taken, its carrier sees in the dark this long (Night Vision, no Darkness): the capture is felt. */
    public static final int CAPTURE_SIGHT_TICKS = 20 * 20;

    static
    {
        ArenaObjectives.addCaptureListener(INSTANCE::onCapture);
    }

    public static final String BLACKOUT = "panne";
    public static final String FLAME = "flamme";
    /** The channel of the {@link ArenaFxPayload}s (the arena's id) and the kind of a noise's wave. */
    public static final String FX_CHANNEL = "tenebres";
    public static final String FX_WAVE = "onde";
    /** Key of the state's {@code extra}: who carries the Flame now (absent for nobody). */
    public static final String EXTRA_CARRIER = "tenebres_porteur";

    /** The flicker before the dark: short, it is the warning. */
    public static final int FLICKER_SECONDS = 3;
    public static final double FLAME_RADIUS = 6;
    public static final double WAVE_RANGE = 24;
    public static final double HEARTBEAT_RANGE = 28;
    public static final int WAVE_TICKS = 30;
    /** A player sends at most one wave this often: sprinting along is one beat a second. */
    public static final int NOISE_COOLDOWN_TICKS = 20;
    /** A fall of this many ticks in the air lands loud. */
    public static final int LOUD_LANDING_TICKS = 10;
    /** The shriekers cry at a noise this close to the sanctuary, not more often than this. */
    public static final double SHRIEK_RANGE = 14;
    public static final int SHRIEK_COOLDOWN_TICKS = 60;
    /** Darkness is put for this long and again before it ends: it never flickers out during a blackout. */
    static final int DARKNESS_TICKS = 50;
    static final int DARKNESS_REFRESH_TICKS = 20;
    /** How long {@code /arene dev gimmick onde} keeps sending waves. */
    static final int DEV_WAVES_TICKS = 600;
    public static final int WAVE_COLOR = 0x3FE0E8;
    public static final int WAVE_COLOR_DARK = 0xC9F7FF;

    public static final SoundEvent BLACKOUT_SOUND = ArenaSounds.of("arene.tenebres.panne");
    public static final SoundEvent NOISE_SOUND = ArenaSounds.of("arene.tenebres.bruit");

    /** What made the noise. */
    public enum Noise
    {
        SPRINT,
        JUMP,
        LANDING,
        BLOW,
        SHOT
    }

    /** One player's last tick, to tell a jump and a landing. */
    private static final class Track
    {
        boolean onGround;
        double y;
        int air;
        int lastNoise = Integer.MIN_VALUE / 2;
    }

    private final Map<UUID, Track> tracks = new ConcurrentHashMap<>();
    /** Where the waves go: each enemy's client, or a GameTest's list. */
    private volatile BiConsumer<ServerPlayer, ArenaFxPayload> sink = PacketDistributor::sendToPlayer;
    private volatile boolean blackout;
    private int ticks;
    private int lastShriek = Integer.MIN_VALUE / 2;
    private int devWavesUntil;
    @Nullable
    private List<Vec3> points;
    @Nullable
    private ArenaLayout pointsOf;

    private TenebresGimmick()
    {
    }

    // ---------------------------------------------------------------------------------------------------------------
    // The arena file

    @Override
    public void validate(final ArenaLayout.Gimmick data)
    {
        if (data.positions("capteurs").isEmpty())
        {
            throw new IllegalArgumentException("« gimmick.capteurs » : aucun point d'écoute");
        }
        if (data.has("sanctuaire"))
        {
            data.pos("sanctuaire");
        }
    }

    /** The listening points of a layout, the centre of each sensor block. */
    List<Vec3> points(final ArenaLayout layout)
    {
        if (pointsOf != layout || points == null)
        {
            final List<Vec3> list = new ArrayList<>();
            if (layout.gimmick() != null && layout.gimmick().has("capteurs"))
            {
                for (final BlockPos pos : layout.gimmick().positions("capteurs"))
                {
                    list.add(Vec3.atCenterOf(pos));
                }
            }
            points = List.copyOf(list);
            pointsOf = layout;
        }
        return points;
    }

    @Nullable
    static Vec3 sanctuary(final ArenaLayout layout)
    {
        return layout.gimmick() != null && layout.gimmick().has("sanctuaire") ? Vec3.atCenterOf(layout.gimmick().pos("sanctuaire")) : null;
    }

    // ---------------------------------------------------------------------------------------------------------------
    // Opening, closing, the clock

    @Override
    public void onOpen(final ServerLevel level, final ArenaDefinition arena, final ArenaLayout layout)
    {
        blackout = false;
        tracks.clear();
        ticks = 0;
        devWavesUntil = 0;
    }

    @Override
    public void onClose(final ServerLevel level, final ArenaDefinition arena, final ArenaLayout layout)
    {
        if (blackout)
        {
            lightsBack(level, arena);
        }
        blackout = false;
        tracks.clear();
    }

    @Override
    public List<ArenaEventClock.Spec> events()
    {
        return List.of(ArenaEventClock.Spec.between(BLACKOUT, Config.ARENA_TENEBRES_BLACKOUT_MIN.get(), Config.ARENA_TENEBRES_BLACKOUT_MAX.get(),
          FLICKER_SECONDS, Config.ARENA_TENEBRES_BLACKOUT_DURATION.get()));
    }

    @Override
    public void onEventPhase(final ServerLevel level, final ArenaDefinition arena, final ArenaLayout layout, final String event,
      final ArenaEventClock.Phase phase)
    {
        if (!BLACKOUT.equals(event))
        {
            return;
        }
        switch (phase)
        {
            case WARNING ->
            {
                for (final ServerPlayer player : ArenaSessions.playersIn(level.getServer(), arena.id()))
                {
                    player.playNotifySound(SoundEvents.REDSTONE_TORCH_BURNOUT, SoundSource.MASTER, 0.8F, 0.6F);
                }
            }
            case ACTIVE ->
            {
                blackout = true;
                ArenaObjectives.setEnabled(level.getServer(), FLAME, true);
                for (final ServerPlayer player : ArenaSessions.playersIn(level.getServer(), arena.id()))
                {
                    player.playNotifySound(BLACKOUT_SOUND, SoundSource.MASTER, 1, 0.8F);
                }
                darkness(level, arena);
            }
            case END ->
            {
                blackout = false;
                lightsBack(level, arena);
            }
        }
    }

    @Override
    public void tick(final ServerLevel level, final ArenaDefinition arena, final ArenaLayout layout, final List<ServerPlayer> fighters)
    {
        ticks++;
        for (final ServerPlayer player : fighters)
        {
            final Noise noise = moveNoise(level, player);
            if (noise != null)
            {
                noise(level, arena, layout, player, noise);
            }
        }
        if (ticks < devWavesUntil && ticks % 10 == 0)
        {
            devWaves(level, arena);
        }
        if (blackout && ticks % DARKNESS_REFRESH_TICKS == 0)
        {
            darkness(level, arena);
        }
        else if (blackout)
        {
            lightAroundTheFlame(level, arena);
        }
    }

    @Override
    public boolean devTrigger(final ServerLevel level, final ArenaDefinition arena, final ArenaLayout layout, final String what)
    {
        switch (what)
        {
            case "flamme" ->
            {
                ArenaObjectives.setEnabled(level.getServer(), FLAME, true);
                return true;
            }
            case "onde" ->
            {
                // A wave every half-second for a while, in front of each player wherever they go: long enough for a
                // capture taken without anyone at the keyboard
                devWavesUntil = ticks + DEV_WAVES_TICKS;
                devWaves(level, arena);
                return true;
            }
            default ->
            {
                return false;
            }
        }
    }

    private void devWaves(final ServerLevel level, final ArenaDefinition arena)
    {
        for (final ServerPlayer player : ArenaSessions.playersIn(level.getServer(), arena.id()))
        {
            final Vec3 look = player.getLookAngle().multiply(1, 0, 1).normalize();
            final Vec3 at = player.position().add(look.scale(8)).add(look.yRot((float) Math.PI / 2).scale(level.random.nextInt(9) - 4));
            sink.accept(player, new ArenaFxPayload(FX_CHANNEL, FX_WAVE, List.of(at, at), blackout ? WAVE_COLOR_DARK : WAVE_COLOR, WAVE_TICKS,
              blackout ? 2F : 1F));
        }
    }

    // ---------------------------------------------------------------------------------------------------------------
    // The noise

    /** Whether the blackout is on now (between its start and its end). */
    public boolean blackout()
    {
        return blackout;
    }

    /** The noise this player's moves made since their last tick, null for a silent tick. */
    @Nullable
    Noise moveNoise(final ServerLevel level, final ServerPlayer player)
    {
        Track track = tracks.get(player.getUUID());
        final boolean onGround = player.onGround();
        if (track == null)
        {
            track = new Track();
            track.onGround = onGround;
            track.y = player.getY();
            tracks.put(player.getUUID(), track);
            return player.isSprinting() && !silent(level, player) ? Noise.SPRINT : null;
        }
        final boolean wasOnGround = track.onGround;
        final double lastY = track.y;
        final int air = track.air;
        track.onGround = onGround;
        track.y = player.getY();
        track.air = onGround ? 0 : air + 1;
        if (silent(level, player))
        {
            return null;
        }
        if (player.isSprinting())
        {
            return Noise.SPRINT;
        }
        if (wasOnGround && !onGround && player.getY() > lastY + 0.05)
        {
            return Noise.JUMP;
        }
        if (!wasOnGround && onGround && air >= LOUD_LANDING_TICKS)
        {
            return Noise.LANDING;
        }
        return null;
    }

    /** Crouching, or standing on black carpet or black wool: the moves make no sound. */
    static boolean silent(final ServerLevel level, final ServerPlayer player)
    {
        if (player.isShiftKeyDown() || player.isCrouching())
        {
            return true;
        }
        final BlockPos feet = player.blockPosition();
        return muffles(level.getBlockState(feet)) || muffles(level.getBlockState(feet.below()));
    }

    private static boolean muffles(final BlockState state)
    {
        return state.is(Blocks.BLACK_CARPET) || state.is(Blocks.BLACK_WOOL);
    }

    /**
     * A noise of this player: within {@code noiseRadius} of a listening point, a wave to each enemy in range and a
     * heartbeat; at most one every {@link #NOISE_COOLDOWN_TICKS}.
     *
     * @return the players the wave was sent to, empty when nothing was heard
     */
    public List<ServerPlayer> noise(final ServerLevel level, final ArenaDefinition arena, final ArenaLayout layout, final ServerPlayer player,
      final Noise noise)
    {
        if (!ArenaTargets.isFighter(player, arena))
        {
            return List.of();
        }
        final Track track = tracks.computeIfAbsent(player.getUUID(), id -> {
            final Track fresh = new Track();
            fresh.onGround = player.onGround();
            fresh.y = player.getY();
            return fresh;
        });
        if (ticks - track.lastNoise < NOISE_COOLDOWN_TICKS)
        {
            return List.of();
        }
        final Vec3 at = player.position();
        final Vec3 heard = nearestPoint(layout, at);
        if (heard == null)
        {
            return List.of();
        }
        track.lastNoise = ticks;
        final boolean dark = blackout;
        final ArenaFxPayload wave = new ArenaFxPayload(FX_CHANNEL, FX_WAVE, List.of(at, heard), dark ? WAVE_COLOR_DARK : WAVE_COLOR, WAVE_TICKS,
          dark ? 2F : 1F);
        final List<ServerPlayer> told = new ArrayList<>();
        for (final ServerPlayer other : ArenaSessions.playersIn(level.getServer(), arena.id()))
        {
            if (other == player || other.level() != level || ArenaDeath.isDead(other) || ArenaCamps.sameColony(player, other))
            {
                continue;
            }
            if (other.position().distanceToSqr(at) <= WAVE_RANGE * WAVE_RANGE)
            {
                sink.accept(other, wave);
                told.add(other);
            }
        }
        level.playSound(null, at.x, at.y, at.z, NOISE_SOUND, SoundSource.PLAYERS, (float) (HEARTBEAT_RANGE / 16), noise == Noise.BLOW ? 1.2F : 1F);
        final Vec3 sanctuary = sanctuary(layout);
        if (sanctuary != null && sanctuary.distanceToSqr(at) <= SHRIEK_RANGE * SHRIEK_RANGE && ticks - lastShriek >= SHRIEK_COOLDOWN_TICKS)
        {
            lastShriek = ticks;
            level.playSound(null, sanctuary.x, sanctuary.y, sanctuary.z, SoundEvents.SCULK_SHRIEKER_SHRIEK, SoundSource.BLOCKS, 2, 1);
        }
        return told;
    }

    /** The listening point within {@code noiseRadius} of {@code at}, the nearest one; null when none hears it. */
    @Nullable
    Vec3 nearestPoint(final ArenaLayout layout, final Vec3 at)
    {
        final double radius = Config.ARENA_TENEBRES_NOISE_RADIUS.get();
        Vec3 best = null;
        double bestDistance = radius * radius;
        for (final Vec3 point : points(layout))
        {
            final double distance = point.distanceToSqr(at);
            if (distance <= bestDistance)
            {
                best = point;
                bestDistance = distance;
            }
        }
        return best;
    }

    // ---------------------------------------------------------------------------------------------------------------
    // The blackout and the Flame

    /** Who carries the Flame now, null for nobody (or another arena open). */
    @Nullable
    public static ServerPlayer flameCarrier(final ServerLevel level)
    {
        final UUID carrier = ArenaObjectives.carrier(FLAME);
        final ServerPlayer player = carrier == null ? null : level.getServer().getPlayerList().getPlayer(carrier);
        return player != null && player.level() == level ? player : null;
    }

    /** Whether the Flame's light reaches this player (the carrier included). */
    static boolean lit(@Nullable final ServerPlayer carrier, final ServerPlayer player)
    {
        return carrier != null && carrier.level() == player.level() && carrier.position().distanceToSqr(player.position()) <= FLAME_RADIUS * FLAME_RADIUS;
    }

    /** Darkness on every living player of the arena, save those the Flame lights, whom it leaves at once. */
    void darkness(final ServerLevel level, final ArenaDefinition arena)
    {
        final ServerPlayer carrier = flameCarrier(level);
        for (final ServerPlayer player : ArenaSessions.playersIn(level.getServer(), arena.id()))
        {
            if (player.level() != level || ArenaDeath.isDead(player))
            {
                continue;
            }
            if (lit(carrier, player) || ArenaZoneBonuses.has(player, ArenaZoneBonuses.FLAME))
            {
                player.removeEffect(MobEffects.DARKNESS);
                continue;
            }
            final MobEffectInstance current = player.getEffect(MobEffects.DARKNESS);
            if (current == null || current.getDuration() <= DARKNESS_TICKS - DARKNESS_REFRESH_TICKS + 5)
            {
                player.addEffect(new MobEffectInstance(MobEffects.DARKNESS, DARKNESS_TICKS, 0, false, false, true));
            }
        }
    }

    /** From {@link ArenaObjectives}: the Flame taken, its carrier sees in the dark {@link #CAPTURE_SIGHT_TICKS}. */
    void onCapture(final ServerLevel level, final ArenaDefinition arena, final ArenaLayout.Objective objective, final Vec3 where,
      final List<ServerPlayer> winners)
    {
        if (Gimmicks.of(ArenaLayouts.get(arena)) != INSTANCE || !FLAME.equals(objective.id()))
        {
            return;
        }
        for (final ServerPlayer winner : winners)
        {
            winner.removeEffect(MobEffects.DARKNESS);
            winner.addEffect(new MobEffectInstance(MobEffects.NIGHT_VISION, CAPTURE_SIGHT_TICKS, 0, false, false, true));
            ArenaZoneBonuses.grant(winner, ArenaZoneBonuses.FLAME, CAPTURE_SIGHT_TICKS);
            winner.playNotifySound(SoundEvents.BEACON_POWER_SELECT, SoundSource.PLAYERS, 0.8F, 1.3F);
        }
    }

    /** Between two refreshes: one who walks into the Flame's light sees at once. */
    private void lightAroundTheFlame(final ServerLevel level, final ArenaDefinition arena)
    {
        final ServerPlayer carrier = flameCarrier(level);
        if (carrier == null)
        {
            return;
        }
        for (final ServerPlayer player : ArenaSessions.playersIn(level.getServer(), arena.id()))
        {
            if (lit(carrier, player) && player.hasEffect(MobEffects.DARKNESS))
            {
                player.removeEffect(MobEffects.DARKNESS);
            }
        }
    }

    private void lightsBack(final ServerLevel level, final ArenaDefinition arena)
    {
        for (final ServerPlayer player : ArenaSessions.playersIn(level.getServer(), arena.id()))
        {
            player.removeEffect(MobEffects.DARKNESS);
            player.playNotifySound(SoundEvents.BEACON_ACTIVATE, SoundSource.MASTER, 0.7F, 1.4F);
        }
    }

    // ---------------------------------------------------------------------------------------------------------------
    // For the GameTests

    /** The waves go to {@code sink} instead of the clients; null puts the clients back. */
    public void sinkForTest(@Nullable final BiConsumer<ServerPlayer, ArenaFxPayload> sink)
    {
        this.sink = sink == null ? PacketDistributor::sendToPlayer : sink;
    }

    /** The state at rest, as at an opening. */
    public void resetForTest()
    {
        blackout = false;
        tracks.clear();
        ticks = 0;
        lastShriek = Integer.MIN_VALUE / 2;
        devWavesUntil = 0;
        points = null;
        pointsOf = null;
    }
}
