package fr.kodistan.interregne.cite.jeux;

import fr.kodistan.interregne.InterregneMod;
import fr.kodistan.interregne.cite.kit.KitBlocks;
import fr.kodistan.interregne.economy.Wallet;
import fr.kodistan.interregne.music.MiniJeuMusique;
import fr.kodistan.interregne.music.MusiqueDurees;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.FloatTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.network.chat.Component;
import net.minecraft.network.protocol.game.ClientboundSetSubtitleTextPacket;
import net.minecraft.network.protocol.game.ClientboundSetTitleTextPacket;
import net.minecraft.resources.ResourceKey;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.entity.Display;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.RelativeMovement;
import net.minecraft.world.entity.projectile.AbstractArrow;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import net.neoforged.bus.api.EventPriority;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.event.entity.EntityJoinLevelEvent;
import net.neoforged.neoforge.event.entity.living.LivingDeathEvent;
import net.neoforged.neoforge.event.entity.player.PlayerEvent;
import net.neoforged.neoforge.event.server.ServerStoppedEvent;
import net.neoforged.neoforge.event.tick.LevelTickEvent;
import net.neoforged.neoforge.items.wrapper.PlayerMainInvWrapper;
import net.neoforged.neoforge.network.PacketDistributor;
import org.jetbrains.annotations.Nullable;
import org.joml.Quaternionf;
import org.joml.Vector3f;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.EnumSet;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;

/**
 * One game at the closed archery range (cite-retouches-1): the player pays the fee, the range lends a bow and 64 arrows
 * ({@link TirKit}), places them on the pas de tir looking down the lane and holds them there, and five targets
 * ({@link ArcheryRange#TARGETS}) stand, slide and fall for 60 seconds. A hit is worth its target's colour (red 5, blue 7,
 * gold 10), plus a point per hit already in the streak (up to 5); an arrow that hits nothing ends the streak. The game ends
 * when the time is up (score entered on the board, record bonus paid), or without a score when the player gives up (holding
 * Shift), dies, leaves or changes dimension. Whatever the end, the kit is taken back and the player set free.
 * <p>
 * The targets have no hitbox: the game follows each arrow loosed from the lent bow itself, tick by tick, and tests every
 * plane of targets the arrow crossed since the last tick, once per plane. An arrow is closed by its first hit, or once past
 * the last plane, planted or gone; an arrow closed without a hit counts as a miss, once. Arrows are never taken out in flight
 * before they are closed.
 */
@EventBusSubscriber(modid = InterregneMod.MODID)
public final class ArcheryGame
{
    public static final long FEE = 25;
    /** Short on purpose: vanilla draws subtitles at scale 2, so it must stay under 320 px (the duration is in the action bar). */
    public static final String SUBTITLE = "Rouge 5 \u00b7 Bleue 7 \u00b7 Or 10";

    /** Ticks the player has to get ready before the clock starts (3 s). */
    public static final int WARMUP = 60;
    /**
     * Length of the game when the track's length is unknown, in ticks (60 seconds); also the span the targets' moves are
     * drawn over in the tests.
     */
    public static final int DURATION = 1200;

    public static final String TAG = "interregne_tir_cible";

    /** Most points added by a streak. */
    public static final int STREAK_CAP = 5;

    /** The shooter is put back on the pas de tir once they drift farther than this (horizontally). */
    public static final double DRIFT = 0.3;
    /** ...or this far up or down. */
    private static final double DRIFT_UP = 0.6;
    /** Height of the pas de tir's plank: the shooter's feet are put on it. */
    private static final double PLANK = 0.13;

    /** The track of the {@code minijeu} music pool played during a game. */
    public static final String MUSIC = "stand_de_tir";
    /** Its key in {@link MusiqueDurees}. */
    public static final String MUSIC_KEY = "minijeu/" + MUSIC;

    private static int duree = Integer.MIN_VALUE;

    private static final float FALL_ANGLE = (float) Math.toRadians(85);

    private static final Map<UUID, ArcheryGame> BY_PLAYER = new HashMap<>();
    private static final Map<Long, ArcheryGame> BY_RANGE  = new HashMap<>();

    private final UUID                  player;
    private final ArcheryRange          range;
    private final ResourceKey<Level>    dimension;
    private final long                  startTick;
    private final long                  seed;
    private final Vec3                  spot;
    private final TirKit.Slots          slots;
    private final List<UUID>            targets = new ArrayList<>();
    private final long[]                lastHit = new long[ArcheryRange.count()];
    private final ArcheryRange.State[]  shown   = new ArcheryRange.State[ArcheryRange.count()];
    /** Arrows followed and not closed yet, with the planes they crossed (bit k = ArcheryRange.PLANES[k]). */
    private final Map<UUID, Integer>    open    = new HashMap<>();
    private final Set<UUID>             closed  = new HashSet<>();

    private int score;
    private int hits;
    private int shots;
    private int streak;
    private int golds;

    private ArcheryGame(final ServerPlayer player, final ArcheryRange range, final long startTick, final long seed, final Vec3 spot, final TirKit.Slots slots)
    {
        this.player = player.getUUID();
        this.range = range;
        this.dimension = player.serverLevel().dimension();
        this.startTick = startTick;
        this.seed = seed;
        this.spot = spot;
        this.slots = slots;
        Arrays.fill(lastHit, Long.MIN_VALUE);
    }

    public record Start(boolean ok, String notice)
    {
    }

    /**
     * Starts a game at the pas de tir nearest to the player (the tests).
     */
    public static Start start(final ServerPlayer player)
    {
        return start(player, ArcheryRange.find(player.serverLevel(), player.blockPosition()));
    }

    /**
     * Checks everything before taking a Couronne (no game already on, a free lane, two free slots, the fee), then pays, lends
     * the kit, places and holds the player on the pas de tir and starts the music.
     */
    public static Start start(final ServerPlayer player, @Nullable final ArcheryRange range)
    {
        if (fr.kodistan.interregne.admin.Pause.active())
        {
            return new Start(false, fr.kodistan.interregne.admin.Pause.REFUS);
        }
        if (BY_PLAYER.containsKey(player.getUUID()))
        {
            return new Start(false, "Vous avez déjà une partie en cours.");
        }
        if (range == null)
        {
            return new Start(false, "Le pas de tir est introuvable.");
        }
        if (BY_RANGE.containsKey(range.anchor().asLong()))
        {
            return new Start(false, "Un tireur est déjà en piste : patientez.");
        }
        if (TirKit.freeSlots(player) < 2)
        {
            return new Start(false, "Libérez deux cases de votre inventaire : le stand y prête un arc et des flèches.");
        }
        final PlayerMainInvWrapper purse = new PlayerMainInvWrapper(player.getInventory());
        final long have = Wallet.value(purse);
        if (have < FEE)
        {
            return new Start(false, "Il vous manque " + Wallet.format(FEE - have) + " Couronnes.");
        }
        final TirKit.Slots slots = TirKit.lend(player);
        if (slots == null)
        {
            return new Start(false, "Libérez deux cases de votre inventaire : le stand y prête un arc et des flèches.");
        }
        if (!Wallet.pay(purse, FEE, change -> player.drop(change, false)))
        {
            TirKit.takeBack(player, slots);
            return new Start(false, "Il vous manque " + Wallet.format(FEE) + " Couronnes.");
        }
        final ServerLevel level = player.serverLevel();
        final Vec3 base = range.base();
        final Vec3 spot = new Vec3(base.x, base.y + PLANK, base.z);
        final ArcheryGame game = new ArcheryGame(player, range, level.getGameTime(), level.getRandom().nextLong(), spot, slots);
        BY_PLAYER.put(player.getUUID(), game);
        BY_RANGE.put(range.anchor().asLong(), game);
        game.spawnTargets(level);
        player.stopRiding();
        player.setDeltaMovement(Vec3.ZERO);
        player.fallDistance = 0;
        player.teleportTo(level, spot.x, spot.y, spot.z, Set.of(), range.yaw(), 0f);
        send(player, new ArcheryLockPayload(true, spot.x, spot.y, spot.z, range.yaw()));
        MiniJeuMusique.start(player, MUSIC);
        if (player.connection != null)
        {
            player.connection.send(new ClientboundSetTitleTextPacket(Component.literal("Prêt ?")));
            player.connection.send(new ClientboundSetSubtitleTextPacket(Component.literal(SUBTITLE)));
        }
        return new Start(true, "Partie lancée : " + Wallet.couronnes(FEE, "payée") + ".");
    }

    /**
     * Length of the shooting, in ticks: the track starts when the game is paid for, with the warm-up, and must end with the
     * game, so the shooting lasts the track minus the warm-up (1 192 ticks, 59.6 s, for a 62.6 s track). The game counts
     * server ticks while the track plays in real time: on a server under 20 TPS the game outlasts its track and ends in
     * silence (known limit, mod/docs/cite-imperiale-stand-de-tir.md).
     */
    public static int duree()
    {
        if (duree == Integer.MIN_VALUE)
        {
            final int track = MusiqueDurees.ticks(MUSIC_KEY);
            if (track > WARMUP)
            {
                duree = track - WARMUP;
            }
            else
            {
                duree = DURATION;
                InterregneMod.LOGGER.warn("Stand de tir : pas de durée pour « {} » dans {}, partie de {} ticks (./gradlew musiqueDurees)", MUSIC_KEY,
                  MusiqueDurees.RESOURCE, DURATION);
            }
        }
        return duree;
    }

    private static void send(final ServerPlayer player, final ArcheryLockPayload payload)
    {
        if (player.connection != null)
        {
            PacketDistributor.sendToPlayer(player, payload);
        }
    }

    public static boolean busy(final ServerLevel level, final ArcheryRange range)
    {
        return BY_RANGE.containsKey(range.anchor().asLong());
    }

    @Nullable
    public static ArcheryGame of(final UUID player)
    {
        return BY_PLAYER.get(player);
    }

    public int score()
    {
        return score;
    }

    public int hits()
    {
        return hits;
    }

    public int shots()
    {
        return shots;
    }

    public int streak()
    {
        return streak;
    }

    public long seed()
    {
        return seed;
    }

    /** Where the shooter is held: the middle of the pas de tir, on its plank. */
    public Vec3 spot()
    {
        return spot;
    }

    public TirKit.Slots slots()
    {
        return slots;
    }

    public ArcheryRange range()
    {
        return range;
    }

    public List<UUID> targets()
    {
        return targets;
    }

    /** Target {@code i} at {@code clock}, as the game sees it (its hits included). */
    public ArcheryRange.State state(final int i, final long clock)
    {
        return ArcheryRange.state(i, clock, seed, lastHit[i]);
    }

    /** The game's clock: ticks since the end of the warm-up (negative during it). */
    public long clock(final ServerLevel level)
    {
        return level.getGameTime() - startTick - WARMUP;
    }

    // --- targets -----------------------------------------------------------------------------------------------

    private void spawnTargets(final ServerLevel level)
    {
        for (int i = 0; i < ArcheryRange.count(); i++)
        {
            final Display.BlockDisplay display = EntityType.BLOCK_DISPLAY.create(level);
            if (display == null)
            {
                continue;
            }
            final ArcheryRange.Target t = ArcheryRange.TARGETS[i];
            final CompoundTag tag = new CompoundTag();
            final CompoundTag state = new CompoundTag();
            state.putString("Name", "interregne:" + (KitBlocks.get(t.block()) != null ? t.block() : "cible_tir"));
            final CompoundTag properties = new CompoundTag();
            properties.putString("facing", range.dir().getOpposite().getName());
            state.put("Properties", properties);
            tag.put("block_state", state);
            tag.putFloat("width", 2 * (float) ArcheryRange.RUN + 3);
            tag.putFloat("height", 3);
            tag.putFloat("view_range", 1.5f);
            final ArcheryRange.State s = state(i, 0);
            tag.put("transformation", transformation(s));
            tag.putInt("interpolation_duration", 0);
            display.load(tag);
            shown[i] = s;
            final Vec3 at = range.point(t.depth(), 0, 0);
            display.moveTo(at.x, at.y, at.z, 0, 0);
            display.getPersistentData().putBoolean(TAG, true);
            targets.add(display.getUUID());
            level.addFreshEntity(display);
        }
    }

    /**
     * Every other tick, each display is sent where its target will be two ticks later, eased over those two ticks; a display
     * whose target does not change is left alone.
     */
    private void keepTargets(final ServerLevel level, final long clock)
    {
        if (clock % 2 != 0)
        {
            return;
        }
        for (int i = 0; i < targets.size(); i++)
        {
            final ArcheryRange.State next = state(i, clock + 2);
            final ArcheryRange.State was = shown[i];
            if (was != null && Math.abs(was.across() - next.across()) < 1e-4 && Math.abs(was.tilt() - next.tilt()) < 1e-4)
            {
                continue;
            }
            if (level.getEntity(targets.get(i)) instanceof Display display)
            {
                final CompoundTag tag = new CompoundTag();
                display.saveWithoutId(tag);
                tag.put("transformation", transformation(next));
                tag.putInt("interpolation_duration", 2);
                tag.putInt("start_interpolation", 0);
                display.load(tag);
                shown[i] = next;
            }
        }
    }

    /**
     * The display's transformation for a target's state: its block (drawn at scale 1, the disc 1.25 above the ground) moved
     * across the lane, and tipped backwards about the hinge at the bottom of its post.
     */
    private CompoundTag transformation(final ArcheryRange.State s)
    {
        final Vec3 side = range.point(0, 1, 0).subtract(range.base());
        final Quaternionf q = new Quaternionf().rotateAxis((float) s.tilt() * FALL_ANGLE, range.dir().getStepZ(), 0f, -range.dir().getStepX());
        final Vector3f pivot = new Vector3f(0.5f, 0.1f, 0.5f);
        final Vector3f turned = q.transform(new Vector3f(pivot));
        final CompoundTag t = new CompoundTag();
        t.put("translation", floats(side.x * s.across() - 0.5 + pivot.x - turned.x, pivot.y - turned.y, side.z * s.across() - 0.5 + pivot.z - turned.z));
        t.put("left_rotation", floats(q.x, q.y, q.z, q.w));
        t.put("scale", floats(1, 1, 1));
        t.put("right_rotation", floats(0, 0, 0, 1));
        return t;
    }

    private static ListTag floats(final double... values)
    {
        final ListTag list = new ListTag();
        for (final double v : values)
        {
            list.add(FloatTag.valueOf((float) v));
        }
        return list;
    }

    private void removeTargets(final ServerLevel level)
    {
        for (final UUID id : targets)
        {
            final Entity e = level.getEntity(id);
            if (e != null)
            {
                e.discard();
            }
        }
        targets.clear();
    }

    // --- ticking -----------------------------------------------------------------------------------------------

    @SubscribeEvent
    public static void onLevelTick(final LevelTickEvent.Post event)
    {
        if (!(event.getLevel() instanceof ServerLevel level) || BY_PLAYER.isEmpty())
        {
            return;
        }
        for (final ArcheryGame game : List.copyOf(BY_PLAYER.values()))
        {
            if (game.dimension != level.dimension())
            {
                continue;
            }
            final ServerPlayer shooter = level.getServer().getPlayerList().getPlayer(game.player);
            if (shooter == null || shooter.serverLevel() != level)
            {
                game.end(level, shooter, false);
            }
            else
            {
                game.tick(level, shooter);
            }
        }
    }

    /**
     * One tick of the game at the level's clock.
     */
    public void tick(final ServerLevel level, final ServerPlayer shooter)
    {
        tick(level, shooter, clock(level));
    }

    /**
     * One tick of the game at a given clock (public for the tests): the shooter is held on the pas de tir, the targets move,
     * the arrows are judged, the time runs out.
     */
    public void tick(final ServerLevel level, final ServerPlayer shooter, final long clock)
    {
        if (!shooter.isAlive())
        {
            end(level, shooter, false);
            return;
        }
        hold(level, shooter);
        if (clock < 0)
        {
            if (clock == -WARMUP + 1 || clock % 20 == 0)
            {
                say(shooter, Component.literal("Prêt ? " + (-clock / 20 + 1) + " …"), true);
            }
            return;
        }
        if (clock >= duree())
        {
            end(level, shooter, true);
            return;
        }
        keepTargets(level, clock);
        judge(level, shooter, clock);
        if (clock % 10 == 0)
        {
            say(shooter, Component.literal("Temps " + (duree() - clock + 19) / 20 + " s   Score " + score + (streak > 1 ? "   Série x" + streak : "")
                                             + "   (Maj maintenue : abandonner)"), true);
        }
    }

    /**
     * Puts the shooter back on the pas de tir once they have drifted from it, their look kept. The client already cancels
     * their steps: this only catches a client that does not.
     */
    private void hold(final ServerLevel level, final ServerPlayer shooter)
    {
        final double drift = Math.hypot(shooter.getX() - spot.x, shooter.getZ() - spot.z);
        if (drift > DRIFT || Math.abs(shooter.getY() - spot.y) > DRIFT_UP)
        {
            shooter.teleportTo(level, spot.x, spot.y, spot.z, EnumSet.of(RelativeMovement.X_ROT, RelativeMovement.Y_ROT), 0f, 0f);
            shooter.setDeltaMovement(Vec3.ZERO);
        }
    }

    /**
     * Follows the arrows the shooter loosed from the lent bow (public for the tests, which give the clock); the arrows
     * followed that are gone count as misses.
     */
    public void judge(final ServerLevel level, final ServerPlayer shooter, final long clock)
    {
        final AABB lane = new AABB(range.point(-3, -7, -2), range.point(ArcheryRange.LAST_PLANE + 8, 7, 10));
        for (final AbstractArrow arrow : level.getEntitiesOfClass(AbstractArrow.class, lane, a -> isShooters(a, shooter)))
        {
            judge(level, shooter, arrow, clock);
        }
        for (final UUID id : List.copyOf(open.keySet()))
        {
            final Entity e = level.getEntity(id);
            if (e == null || e.isRemoved())
            {
                miss(id);
            }
        }
    }

    private boolean isShooters(final AbstractArrow arrow, final ServerPlayer shooter)
    {
        final Entity owner = arrow.getOwner();
        return owner != null && owner.getUUID().equals(shooter.getUUID()) && TirKit.fromLentBow(arrow);
    }

    /**
     * One arrow's path since the last tick: every plane it crossed and had not crossed yet is tested once, nearest first, at
     * the targets' places at this clock.
     */
    private void judge(final ServerLevel level, final ServerPlayer shooter, final AbstractArrow arrow, final long clock)
    {
        final UUID id = arrow.getUUID();
        if (closed.contains(id))
        {
            return;
        }
        int mask = open.getOrDefault(id, 0);
        final Vec3 from = new Vec3(arrow.xo, arrow.yo, arrow.zo);
        final Vec3 to = arrow.position();
        final double s0 = range.alongOf(from);
        final double s1 = range.alongOf(to);
        if (s1 > s0)
        {
            for (int k = 0; k < ArcheryRange.PLANES.length; k++)
            {
                final int plane = ArcheryRange.PLANES[k];
                if ((mask & 1 << k) != 0 || s0 >= plane || s1 < plane)
                {
                    continue;
                }
                mask |= 1 << k;
                final Vec3 p = from.add(to.subtract(from).scale((plane - s0) / (s1 - s0)));
                for (int i = 0; i < ArcheryRange.count(); i++)
                {
                    final ArcheryRange.Target t = ArcheryRange.TARGETS[i];
                    if (t.depth() != plane)
                    {
                        continue;
                    }
                    final ArcheryRange.State s = state(i, clock);
                    if (!s.up())
                    {
                        continue;
                    }
                    final double miss = Math.hypot(range.acrossOf(p) - s.across(), p.y - (range.base().y + ArcheryRange.CENTRE_HEIGHT));
                    if (miss <= t.radius())
                    {
                        hit(level, shooter, arrow, i, p, clock);
                        return;
                    }
                }
            }
        }
        open.put(id, mask);
        final boolean planted = arrow.tickCount > 1 && to.distanceToSqr(from) < 1e-8;
        if (s1 > ArcheryRange.LAST_PLANE + 1 || planted)
        {
            miss(id);
            arrow.discard();
        }
    }

    /** An arrow closed without a hit: one shot, the streak ends. */
    private void miss(final UUID id)
    {
        if (closed.add(id))
        {
            open.remove(id);
            shots++;
            streak = 0;
        }
    }

    private void hit(final ServerLevel level, final ServerPlayer shooter, final AbstractArrow arrow, final int i, final Vec3 at, final long clock)
    {
        final ArcheryRange.TargetKind kind = ArcheryRange.TARGETS[i].kind();
        final int bonus = Math.min(streak, STREAK_CAP);
        final int gained = kind.value() + bonus;
        score += gained;
        hits++;
        shots++;
        streak++;
        lastHit[i] = clock;
        final boolean gold = kind == ArcheryRange.TargetKind.GLISSE_BASCULE;
        if (gold)
        {
            golds++;
        }
        closed.add(arrow.getUUID());
        open.remove(arrow.getUUID());
        arrow.discard();
        level.sendParticles(gold ? ParticleTypes.FIREWORK : ParticleTypes.CRIT, at.x, at.y, at.z, gold ? 14 : 6, 0.2, 0.2, 0.2, 0.05);
        level.playSound(null, at.x, at.y, at.z, gold ? SoundEvents.PLAYER_LEVELUP : SoundEvents.ARROW_HIT_PLAYER, SoundSource.PLAYERS, 1.0f, gold ? 1.4f : 1.0f);
        final String what = switch (kind)
        {
            case BASCULE -> "Rouge";
            case GLISSE -> "Bleue";
            case GLISSE_BASCULE -> "OR";
        };
        say(shooter, Component.literal(what + " ! +" + gained + (bonus > 0 ? " (série)" : "")), true);
    }

    private static void say(final ServerPlayer player, final Component text, final boolean overlay)
    {
        if (player.connection != null)
        {
            player.displayClientMessage(text, overlay);
        }
    }

    // --- the end -----------------------------------------------------------------------------------------------

    /**
     * What a finished game gave: the score, and what the board did with it.
     */
    public record Report(int score, int hits, int shots, int golds, ArcheryScores.Result board)
    {
    }

    /**
     * Ends the game now (also called by the tests with a clock already run out): the targets and the arrows followed go, the
     * kit is taken back, the player is set free and the music stops. With {@code counted}, the score goes on the board and a
     * record pays its bonus.
     */
    public Report end(final ServerLevel level, @Nullable final ServerPlayer shooter, final boolean counted)
    {
        BY_PLAYER.remove(player);
        BY_RANGE.remove(range.anchor().asLong(), this);
        removeTargets(level);
        for (final UUID id : open.keySet())
        {
            final Entity e = level.getEntity(id);
            if (e != null)
            {
                e.discard();
            }
        }
        open.clear();
        if (shooter != null)
        {
            release(shooter);
        }
        if (!counted || shooter == null)
        {
            if (shooter != null)
            {
                say(shooter, Component.literal("Partie abandonnée : pas de score."), true);
            }
            return new Report(0, hits, shots, golds, new ArcheryScores.Result(0, false, 0, 0));
        }
        final MinecraftServer server = level.getServer();
        final ArcheryScores.Result result = ArcheryScores.get(server).submit(player, shooter.getGameProfile().getName(), score);
        if (result.prime() > 0)
        {
            Wallet.give(new PlayerMainInvWrapper(shooter.getInventory()), result.prime(), coins -> shooter.drop(coins, false));
        }
        final String line = "Partie finie : " + score + " points (" + hits + " touchés sur " + shots + " flèches).";
        say(shooter, Component.literal(line), false);
        if (result.record())
        {
            say(shooter, Component.literal("Nouveau record du stand ! Prime : " + Wallet.couronnes(result.prime(), null) + "."), false);
            level.playSound(null, shooter.blockPosition(), SoundEvents.UI_TOAST_CHALLENGE_COMPLETE, SoundSource.PLAYERS, 1.0f, 1.0f);
            if (shooter.connection != null)
            {
                shooter.connection.send(new ClientboundSetTitleTextPacket(Component.literal("Nouveau record !")));
                shooter.connection.send(new ClientboundSetSubtitleTextPacket(Component.literal("Score : " + score)));
            }
        }
        else
        {
            if (shooter.connection != null)
            {
                shooter.connection.send(new ClientboundSetTitleTextPacket(Component.literal("Score : " + score)));
                shooter.connection.send(new ClientboundSetSubtitleTextPacket(Component.literal("")));
            }
            if (result.rank() > 0 && result.rank() <= ArcheryScores.BOARD)
            {
                say(shooter, Component.literal("Vous entrez au tableau, à la place " + result.rank() + "."), false);
            }
        }
        say(shooter, Component.literal(line), true);
        ArcheryBoard.refresh(server);
        return new Report(score, hits, shots, golds, result);
    }

    /** The kit taken back, the player set free, the music stopped. */
    private void release(final ServerPlayer shooter)
    {
        TirKit.takeBack(shooter, slots);
        send(shooter, ArcheryLockPayload.FREE);
        MiniJeuMusique.stop(shooter);
    }

    /**
     * The player gave up (held Shift): the game ends without a score.
     */
    public static void quit(final ServerPlayer player)
    {
        final ArcheryGame game = BY_PLAYER.get(player.getUUID());
        if (game != null)
        {
            final ServerLevel level = player.server.getLevel(game.dimension);
            game.end(level == null ? player.serverLevel() : level, player, false);
        }
    }

    /**
     * Ends every game without a score (tests; the server stopping), setting free the players still there.
     */
    public static void clearAll(final ServerLevel level)
    {
        for (final ArcheryGame game : List.copyOf(BY_PLAYER.values()))
        {
            final ServerLevel own = level.getServer().getLevel(game.dimension);
            game.end(own == null ? level : own, level.getServer().getPlayerList().getPlayer(game.player), false);
        }
        BY_PLAYER.clear();
        BY_RANGE.clear();
    }

    /**
     * Low priority: after whatever may still cancel the death (a totem), before the mod's death rule (lowest), which keeps
     * the inventory: the kit must be gone by then.
     */
    @SubscribeEvent(priority = EventPriority.LOW)
    public static void onDeath(final LivingDeathEvent event)
    {
        if (event.getEntity() instanceof ServerPlayer sp && BY_PLAYER.containsKey(sp.getUUID()))
        {
            quit(sp);
        }
    }

    @SubscribeEvent
    public static void onLogout(final PlayerEvent.PlayerLoggedOutEvent event)
    {
        if (event.getEntity() instanceof ServerPlayer sp && BY_PLAYER.containsKey(sp.getUUID()))
        {
            quit(sp);
        }
    }

    /**
     * Leaving the dimension ends the game without a score: the targets would otherwise stay up and keep the lane busy.
     */
    @SubscribeEvent
    public static void onChangedDimension(final PlayerEvent.PlayerChangedDimensionEvent event)
    {
        if (event.getEntity() instanceof ServerPlayer sp && BY_PLAYER.containsKey(sp.getUUID()))
        {
            quit(sp);
        }
    }

    @SubscribeEvent
    public static void onServerStopped(final ServerStoppedEvent event)
    {
        BY_PLAYER.clear();
        BY_RANGE.clear();
    }

    /**
     * Arrows of the lent bow cannot be picked up; targets left behind by a game that did not finish (the server stopped) are
     * removed when they load again.
     */
    @SubscribeEvent
    public static void onJoin(final EntityJoinLevelEvent event)
    {
        if (event.getLevel().isClientSide())
        {
            return;
        }
        if (event.getEntity() instanceof AbstractArrow arrow && TirKit.fromLentBow(arrow))
        {
            arrow.pickup = AbstractArrow.Pickup.DISALLOWED;
            return;
        }
        if (!event.getEntity().getPersistentData().getBoolean(TAG))
        {
            return;
        }
        final UUID id = event.getEntity().getUUID();
        for (final ArcheryGame game : BY_PLAYER.values())
        {
            if (game.targets.contains(id))
            {
                return;
            }
        }
        event.setCanceled(true);
    }
}
