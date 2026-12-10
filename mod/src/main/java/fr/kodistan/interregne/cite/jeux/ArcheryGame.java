package fr.kodistan.interregne.cite.jeux;

import fr.kodistan.interregne.InterregneMod;
import fr.kodistan.interregne.economy.Wallet;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.FloatTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.network.chat.Component;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.entity.Display;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.projectile.AbstractArrow;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.event.entity.EntityJoinLevelEvent;
import net.neoforged.neoforge.event.entity.player.PlayerEvent;
import net.neoforged.neoforge.event.tick.LevelTickEvent;
import net.neoforged.neoforge.items.wrapper.PlayerMainInvWrapper;
import org.jetbrains.annotations.Nullable;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;

/**
 * One game at the archery range: the player pays the fee, four targets (block displays showing the kit's
 * {@code cible_tir}) slide across the lane 30 blocks away for 60 seconds, and every arrow the player looses that crosses
 * a target's plane inside its disc scores by how close to the centre it landed. A hit does not remove the next miss: a
 * streak of hits adds a point per hit already in the streak (up to 5), a miss ends it. The game ends when the time is up
 * (score entered on the board, record bonus paid), or without a score when the player walks off the pas de tir, leaves
 * or dies.
 * <p>
 * The targets have no hitbox, so the game follows each arrow's path itself every tick: a segment from where it was to
 * where it is, tested against the plane of every target.
 */
@EventBusSubscriber(modid = InterregneMod.MODID)
public final class ArcheryGame
{
    public static final long FEE = 25;

    /** Seconds the player has to get ready before the clock starts. */
    public static final int WARMUP = 60;
    /** Length of the game, in ticks (60 seconds). */
    public static final int DURATION = 1200;

    public static final String TAG = "interregne_tir_cible";

    /** Most points added by a streak. */
    public static final int STREAK_CAP = 5;

    private static final Map<UUID, ArcheryGame> BY_PLAYER = new HashMap<>();
    private static final Map<Long, ArcheryGame> BY_RANGE  = new HashMap<>();

    private final UUID         player;
    private final ArcheryRange range;
    private final long         startTick;
    private final List<UUID>   targets = new ArrayList<>();
    private final Set<UUID>    judged  = new HashSet<>();
    private final long[]       legEnd  = new long[ArcheryRange.TARGETS];

    private int score;
    private int hits;
    private int shots;
    private int streak;
    private int bullseyes;

    private ArcheryGame(final UUID player, final ArcheryRange range, final long startTick)
    {
        this.player = player;
        this.range = range;
        this.startTick = startTick;
    }

    public record Start(boolean ok, String notice)
    {
    }

    /**
     * Pays the fee and starts a game for this player at the pas de tir nearest to them.
     */
    public static Start start(final ServerPlayer player)
    {
        if (BY_PLAYER.containsKey(player.getUUID()))
        {
            return new Start(false, "Vous avez déjà une partie en cours.");
        }
        final ArcheryRange range = ArcheryRange.find(player.serverLevel(), player.blockPosition());
        if (range == null)
        {
            return new Start(false, "Le pas de tir est introuvable.");
        }
        if (Math.hypot(player.getX() - range.base().x, player.getZ() - range.base().z) > ArcheryRange.STAY)
        {
            return new Start(false, "Placez-vous sur le pas de tir.");
        }
        if (BY_RANGE.containsKey(range.anchor().asLong()))
        {
            return new Start(false, "Un tireur est déjà en piste : patientez.");
        }
        final PlayerMainInvWrapper purse = new PlayerMainInvWrapper(player.getInventory());
        final long have = Wallet.value(purse);
        if (!Wallet.pay(purse, FEE, change -> player.drop(change, false)))
        {
            return new Start(false, "Il vous manque " + Wallet.format(FEE - have) + " Couronnes.");
        }
        final ArcheryGame game = new ArcheryGame(player.getUUID(), range, player.serverLevel().getGameTime());
        BY_PLAYER.put(player.getUUID(), game);
        BY_RANGE.put(range.anchor().asLong(), game);
        game.spawnTargets(player.serverLevel());
        if (player.connection != null)
        {
            player.connection.send(new net.minecraft.network.protocol.game.ClientboundSetTitleTextPacket(Component.literal("Prêt ?")));
            player.connection.send(new net.minecraft.network.protocol.game.ClientboundSetSubtitleTextPacket(Component.literal("60 secondes, 4 cibles")));
        }
        return new Start(true, "Partie lancée : " + Wallet.couronnes(FEE, "payée") + ".");
    }

    public static boolean busy(final ServerLevel level, final ArcheryRange range)
    {
        return BY_RANGE.containsKey(range.anchor().asLong());
    }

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

    public List<UUID> targets()
    {
        return targets;
    }

    private long clock(final ServerLevel level)
    {
        return level.getGameTime() - startTick - WARMUP;
    }

    // --- targets -----------------------------------------------------------------------------------------------

    private void spawnTargets(final ServerLevel level)
    {
        for (int i = 0; i < ArcheryRange.TARGETS; i++)
        {
            final Display.BlockDisplay display = EntityType.BLOCK_DISPLAY.create(level);
            if (display == null)
            {
                continue;
            }
            final CompoundTag tag = new CompoundTag();
            final CompoundTag state = new CompoundTag();
            state.putString("Name", "interregne:cible_tir");
            final CompoundTag properties = new CompoundTag();
            properties.putString("facing", range.dir().getOpposite().getName());
            state.put("Properties", properties);
            tag.put("block_state", state);
            tag.putFloat("width", 2 * (float) ArcheryRange.HALF_WIDTH + 4);
            tag.putFloat("height", 4);
            tag.putFloat("view_range", 1.5f);
            tag.put("transformation", transformation(translation(ArcheryRange.across(i, 0))));
            tag.putInt("interpolation_duration", 0);
            display.load(tag);
            final Vec3 at = range.point(ArcheryRange.depth(i), 0, 0);
            display.moveTo(at.x, at.y, at.z, 0, 0);
            display.getPersistentData().putBoolean(TAG, true);
            targets.add(display.getUUID());
            level.addFreshEntity(display);
        }
    }

    /**
     * Sets the target's next leg: it glides from where it is to the end of its run in the time that run takes (the client
     * interpolates the transformation), and the game follows the same arithmetic on its clock.
     */
    private void slide(final Display display, final int i, final long now)
    {
        final int ticks = ArcheryRange.untilTurn(i, now);
        final CompoundTag tag = new CompoundTag();
        display.saveWithoutId(tag);
        tag.put("transformation", transformation(translation(ArcheryRange.across(i, now + ticks))));
        tag.putInt("interpolation_duration", ticks);
        tag.putInt("start_interpolation", 0);
        display.load(tag);
        legEnd[i] = now + ticks;
    }

    /**
     * Where the display's origin goes so that its (scaled by 2) block is centred on the lane at {@code across}.
     */
    private Vec3 translation(final double across)
    {
        final Vec3 side = range.point(0, 1, 0).subtract(range.base());
        return new Vec3(side.x * across - 1, 0, side.z * across - 1);
    }

    private static CompoundTag transformation(final Vec3 shift)
    {
        final CompoundTag t = new CompoundTag();
        t.put("translation", floats(shift.x, shift.y, shift.z));
        t.put("left_rotation", floats(0, 0, 0, 1));
        t.put("scale", floats(2, 2, 2));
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
            final ServerPlayer shooter = level.getServer().getPlayerList().getPlayer(game.player);
            if (shooter == null)
            {
                game.end(level, null, false);
            }
            else if (shooter.serverLevel() == level)
            {
                game.tick(level, shooter);
            }
        }
    }

    private void tick(final ServerLevel level, final ServerPlayer shooter)
    {
        if (!shooter.isAlive() || Math.hypot(shooter.getX() - range.base().x, shooter.getZ() - range.base().z) > ArcheryRange.STAY + 1)
        {
            say(shooter, Component.literal("Partie abandonnée : pas de score."), true);
            end(level, shooter, false);
            return;
        }
        final long clock = clock(level);
        if (clock < 0)
        {
            if (clock == -WARMUP + 1 || clock % 20 == 0)
            {
                say(shooter, Component.literal("Prêt ? " + (-clock / 20 + 1) + " …"), true);
            }
            return;
        }
        if (clock >= DURATION)
        {
            end(level, shooter, true);
            return;
        }
        keepTargets(level, clock);
        judge(level, shooter, clock);
        if (clock % 10 == 0)
        {
            say(shooter, Component.literal("Temps " + (DURATION - clock + 19) / 20 + " s   Score " + score + (streak > 1 ? "   Série x" + streak : "")), true);
        }
    }

    /**
     * Starts the next leg of every target that has come to the end of its run.
     */
    private void keepTargets(final ServerLevel level, final long clock)
    {
        for (int i = 0; i < targets.size(); i++)
        {
            if (clock >= legEnd[i])
            {
                final Entity e = level.getEntity(targets.get(i));
                if (e instanceof Display display)
                {
                    slide(display, i, clock);
                }
            }
        }
    }

    /**
     * Follows the arrows the player has loosed (public for the tests, which give the clock): each one's path since the last
     * tick is tested against the plane of every target, at the place the target is at that clock.
     */
    public void judge(final ServerLevel level, final ServerPlayer shooter, final long clock)
    {
        final Vec3 base = range.base();
        final Vec3 far = range.point(ArcheryRange.DISTANCE + 6, 0, 0);
        final AABB lane = new AABB(base, far).inflate(ArcheryRange.HALF_WIDTH + 4, 8, ArcheryRange.HALF_WIDTH + 4);
        for (final AbstractArrow arrow : level.getEntitiesOfClass(AbstractArrow.class, lane, a -> a.getOwner() == shooter))
        {
            if (judged.contains(arrow.getUUID()))
            {
                continue;
            }
            final Vec3 from = new Vec3(arrow.xo, arrow.yo, arrow.zo);
            final Vec3 to = arrow.position();
            final double s0 = range.alongOf(from);
            final double s1 = range.alongOf(to);
            if (s1 <= s0)
            {
                continue;
            }
            boolean crossed = false;
            for (int i = 0; i < ArcheryRange.TARGETS; i++)
            {
                final double plane = ArcheryRange.depth(i);
                if (s0 > plane || s1 < plane)
                {
                    continue;
                }
                crossed = true;
                final double t = (plane - s0) / (s1 - s0);
                final Vec3 p = from.add(to.subtract(from).scale(t));
                final double dx = range.acrossOf(p) - ArcheryRange.across(i, clock);
                final double dy = p.y - (range.base().y + ArcheryRange.CENTRE_HEIGHT);
                final double miss = Math.hypot(dx, dy);
                if (ArcheryRange.points(miss) > 0)
                {
                    hit(level, shooter, arrow, p, miss);
                    judged.add(arrow.getUUID());
                    break;
                }
            }
            if (crossed && !judged.contains(arrow.getUUID()))
            {
                judged.add(arrow.getUUID());
                shots++;
                streak = 0;
            }
        }
    }

    private void hit(final ServerLevel level, final ServerPlayer shooter, final AbstractArrow arrow, final Vec3 at, final double miss)
    {
        final int ring = ArcheryRange.points(miss);
        final int bonus = Math.min(streak, STREAK_CAP);
        score += ring + bonus;
        hits++;
        shots++;
        streak++;
        final boolean bull = ring == 10;
        if (bull)
        {
            bullseyes++;
        }
        arrow.discard();
        level.sendParticles(bull ? ParticleTypes.FIREWORK : ParticleTypes.CRIT, at.x, at.y, at.z, bull ? 14 : 6, 0.2, 0.2, 0.2, 0.05);
        level.playSound(null, at.x, at.y, at.z, bull ? SoundEvents.PLAYER_LEVELUP : SoundEvents.ARROW_HIT_PLAYER, SoundSource.PLAYERS, 1.0f, bull ? 1.4f : 1.0f);
        say(shooter, Component.literal((bull ? "MOUCHE ! +" : "Touché +") + (ring + bonus) + (bonus > 0 ? " (série)" : "")), true);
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
    public record Report(int score, int hits, int shots, int bullseyes, ArcheryScores.Result board)
    {
    }

    /**
     * Ends the game now (also called by the tests with a clock already run out). With {@code counted}, the score goes on
     * the board and a record pays its bonus.
     */
    public Report end(final ServerLevel level, @Nullable final ServerPlayer shooter, final boolean counted)
    {
        BY_PLAYER.remove(player);
        BY_RANGE.remove(range.anchor().asLong(), this);
        removeTargets(level);
        if (!counted || shooter == null)
        {
            return new Report(0, hits, shots, bullseyes, new ArcheryScores.Result(0, false, 0, 0));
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
        }
        else if (result.rank() > 0 && result.rank() <= ArcheryScores.BOARD)
        {
            say(shooter, Component.literal("Vous entrez au tableau, à la place " + result.rank() + "."), false);
        }
        say(shooter, Component.literal(line), true);
        ArcheryBoard.refresh(server);
        return new Report(score, hits, shots, bullseyes, result);
    }

    /**
     * Forgets every game and target (tests; the server stopping).
     */
    public static void clearAll(final ServerLevel level)
    {
        for (final ArcheryGame game : List.copyOf(BY_PLAYER.values()))
        {
            game.removeTargets(level);
        }
        BY_PLAYER.clear();
        BY_RANGE.clear();
    }

    @SubscribeEvent
    public static void onLogout(final PlayerEvent.PlayerLoggedOutEvent event)
    {
        final ArcheryGame game = BY_PLAYER.get(event.getEntity().getUUID());
        if (game != null && event.getEntity() instanceof ServerPlayer sp)
        {
            game.end(sp.serverLevel(), sp, false);
        }
    }

    /**
     * Leaving the dimension ends the game without a score: the targets would otherwise stay up and keep the lane busy.
     */
    @SubscribeEvent
    public static void onChangedDimension(final PlayerEvent.PlayerChangedDimensionEvent event)
    {
        final ArcheryGame game = BY_PLAYER.get(event.getEntity().getUUID());
        final ServerLevel from = event.getEntity().getServer() == null ? null : event.getEntity().getServer().getLevel(event.getFrom());
        if (game != null && from != null)
        {
            game.end(from, event.getEntity() instanceof ServerPlayer sp ? sp : null, false);
        }
    }

    /**
     * Targets left behind by a game that did not finish (the server stopped) are removed when they load again.
     */
    @SubscribeEvent
    public static void onJoin(final EntityJoinLevelEvent event)
    {
        if (event.getLevel().isClientSide() || !event.getEntity().getPersistentData().getBoolean(TAG))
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
