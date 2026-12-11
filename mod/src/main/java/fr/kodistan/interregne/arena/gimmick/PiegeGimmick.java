package fr.kodistan.interregne.arena.gimmick;

import com.google.gson.JsonObject;
import fr.kodistan.interregne.Config;
import fr.kodistan.interregne.InterregneMod;
import fr.kodistan.interregne.arena.ArenaCamps;
import fr.kodistan.interregne.arena.ArenaDeath;
import fr.kodistan.interregne.arena.ArenaDefinition;
import fr.kodistan.interregne.arena.ArenaHud;
import fr.kodistan.interregne.arena.ArenaImporter;
import fr.kodistan.interregne.arena.ArenaLayout;
import fr.kodistan.interregne.arena.ArenaLayouts;
import fr.kodistan.interregne.arena.ArenaRuntime;
import fr.kodistan.interregne.arena.ArenaSessions;
import fr.kodistan.interregne.arena.ArenaSounds;
import fr.kodistan.interregne.arena.ArenaTargets;
import fr.kodistan.interregne.arena.ArenaTraps;
import fr.kodistan.interregne.arena.ArenaZoneBonuses;
import fr.kodistan.interregne.arena.Arenas;
import fr.kodistan.interregne.arena.block.ArenaConsoleBlock;
import fr.kodistan.interregne.network.ArenaFxPayload;
import fr.kodistan.interregne.network.ArenaShakePayload;
import fr.kodistan.interregne.network.ArenaStatePayload;
import net.minecraft.ChatFormatting;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.Tag;
import net.minecraft.network.chat.Component;
import net.minecraft.network.protocol.game.ClientboundSetSubtitleTextPacket;
import net.minecraft.network.protocol.game.ClientboundSetTitleTextPacket;
import net.minecraft.network.protocol.game.ClientboundSetTitlesAnimationPacket;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.LightningBolt;
import net.minecraft.world.entity.ai.attributes.AttributeInstance;
import net.minecraft.world.entity.ai.attributes.AttributeModifier;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.minecraft.world.level.levelgen.structure.BoundingBox;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.network.PacketDistributor;
import org.jetbrains.annotations.Nullable;

import java.util.ArrayList;
import java.util.Collections;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Random;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import java.util.function.Consumer;
import java.util.function.Predicate;

/**
 * The gimmick of Le Piège, the scientist's laboratory (type {@code piege}, mod/docs/arenes-gameplay.md, 4.4, and
 * mod/docs/arenes-retours-1/5-6-noyau-surtension.md): pull the lever at the right moment.
 * <ul>
 *   <li><b>The consoles.</b> The traps of {@code gimmick.pieges} are fired from their consoles ({@link ArenaTraps}: signal,
 *   effect, a kill credited to who pulled).</li>
 *   <li><b>The Surge</b> ({@code surtension}): the presses strike twice as often, the belts' motors run at full speed and
 *   push whoever stands on them, the traps fire by themselves one after the other, the lab's and the roof's in turn
 *   ({@link SurgeOrder}), arcs strike the marked slabs ({@code gimmick.dallesArc}), the lamps strobe together, an alarm
 *   rings, every fighter runs faster ({@link #SURGE_SPEED_ID}). The consoles recharge in {@link #SURGE_RECHARGE_TICKS}.</li>
 *   <li><b>The roof's traps</b> are those whose id starts with {@link #ROOF_PREFIX}: the Surge's automatic fire takes
 *   them in turn with the lab's.</li>
 *   <li><b>The Noyau's Overload.</b> Whoever takes the Noyau fires every trap of the lab at once against the other
 *   sides, his side immune to the traps for a while; the trapdoor opens under the Noyau too, but for a platform
 *   under the capture circle ({@link #overload}).</li>
 *   <li><b>The presses</b> of the north and south corridors fall all game long ({@link PiegePresses}).</li>
 * </ul>
 * One instance for the server: one arena is open at a time. The pulls go through {@link #pull}: outside a Surge it is
 * {@link ArenaTraps#pull} itself.
 */
public final class PiegeGimmick implements ArenaGimmick
{
    public static final PiegeGimmick INSTANCE = new PiegeGimmick();

    public static final String SURGE = "surtension";
    /** A trap's recharge during a Surge: 2 s after its last pull. */
    public static final int SURGE_RECHARGE_TICKS = 40;
    /** The channel of this arena's {@link ArenaFxPayload}s ({@code piege} is the traps' own). */
    public static final String FX_CHANNEL = "piege_labo";
    /** A slab about to be struck: its top centre, for {@code ticks}. */
    public static final String FX_ARC_WARN = "arc_preavis";
    /** An arc strikes: the slab's top centre and the ceiling above it (one point for the Overload's bolt). */
    public static final String FX_ARC = "arc";
    public static final int SURGE_COLOR = 0x7FE8FF;
    public static final int OVERLOAD_COLOR = 0x5FB8FF;
    /** The traps on the lab's roof (retours 2, point 5): their id starts with this. */
    public static final String ROOF_PREFIX = "toit_";
    /** The Surge's speed on every fighter: a transient modifier, taken back at the Surge's end, a death, the exit, the closing. */
    public static final ResourceLocation SURGE_SPEED_ID = ResourceLocation.fromNamespaceAndPath(InterregneMod.MODID, "arene_surtension_vitesse");
    /** The HUD's bonus line of the Surge's speed. */
    public static final String HUD_BONUS = "surtension";

    /** An arc's warning: the slab sparks and lights up 1 s before. */
    public static final int ARC_WARN = 20;
    /** How often slabs get marked during the Surge, and how many at a time. */
    public static final int ARC_EVERY = 30;
    public static final int ARCS_PER_WAVE = 2;
    /** An arc hurts whoever's feet are this close (horizontally) to the slab's centre, on it. */
    public static final double ARC_REACH = 1.2;
    /** What the belts give, on top of their own speed, to whoever stands on them during the Surge (block per tick). */
    public static final double BELT_PUSH = 0.12;
    private static final int ALARM_EVERY = 20;
    private static final ResourceLocation BELT = ResourceLocation.fromNamespaceAndPath("create", "belt");

    private static final SoundEvent ALARM = ArenaSounds.of("arene.piege.alarme");
    private static final SoundEvent ARC = ArenaSounds.of("arene.piege.arc");
    private static final SoundEvent OVERLOAD = ArenaSounds.of("arene.noyau.surcharge");

    private final Random random = new Random();
    /** The tick of each trap's last pull during the Surge, by trap id. */
    private final Map<String, Integer> lastPull = new ConcurrentHashMap<>();
    /** The lamps as the build has them, while the Surge makes them strobe. */
    private final Map<BlockPos, BlockState> lampsAtRest = new LinkedHashMap<>();
    /** The belts' motors as the build has them (their speed), while the Surge runs them at full speed. */
    private final Map<BlockPos, Integer> motorsAtRest = new LinkedHashMap<>();
    /** The slabs marked for an arc, and the server tick it strikes. */
    private final Map<BlockPos, Integer> arcs = new LinkedHashMap<>();
    /** The lab's and the roof's traps in the order the Surge fires them by itself (shuffled at each Surge, a fired one to the end). */
    private final List<String> labOrder = new ArrayList<>();
    private final List<String> roofOrder = new ArrayList<>();
    /** The traps fired during this Surge, by itself or from a console. */
    private final Set<String> firedThisSurge = ConcurrentHashMap.newKeySet();
    /** The group of the last automatic shot taken in its turn: null before the first, true for the roof. */
    @Nullable
    private Boolean lastRoof;
    private int surgeEnd;
    private int nextAutoFire;
    private int surgeStart;
    private boolean strobeLit = true;
    private boolean autoFire = true;
    private boolean warnedMotor;
    private volatile boolean surge;
    /** The server tick last run: the gimmick's clock moves once a tick whoever calls it (the arena's clock, a GameTest). */
    private int lastTick = Integer.MIN_VALUE;

    private PiegeGimmick()
    {
    }

    // ---------------------------------------------------------------------------------------------------------------
    // The arena file

    @Override
    public void validate(final ArenaLayout.Gimmick data)
    {
        if (data.objects("pieges").isEmpty())
        {
            throw new IllegalArgumentException("« gimmick.pieges » : aucun piège (le Piège se joue aux consoles)");
        }
        if (data.has("lampes"))
        {
            data.positions("lampes");
        }
        PiegePresses.parse(data);
        if (data.has("moteurs"))
        {
            data.positions("moteurs");
        }
        if (data.has("dallesArc"))
        {
            data.positions("dallesArc");
        }
        // the roof's traps go by their id's prefix: a bare prefix names no trap
        for (final JsonObject trap : data.objects("pieges"))
        {
            if (trap.has("id") && ROOF_PREFIX.equals(trap.get("id").getAsString()))
            {
                throw new IllegalArgumentException("« gimmick.pieges » : l'id « " + ROOF_PREFIX + " » n'a rien après le préfixe du toit");
            }
        }
    }

    static List<BlockPos> lamps(final ArenaLayout layout)
    {
        return positions(layout, "lampes");
    }

    private static List<BlockPos> positions(final ArenaLayout layout, final String field)
    {
        return layout.gimmick() != null && layout.gimmick().has(field) ? layout.gimmick().positions(field) : List.of();
    }

    // ---------------------------------------------------------------------------------------------------------------
    // Opening, closing, the clock

    @Override
    public void onOpen(final ServerLevel level, final ArenaDefinition arena, final ArenaLayout layout)
    {
        lampsBack(level);
        motorsBack(level);
        surge = false;
        lastPull.clear();
        arcs.clear();
        PiegePresses.INSTANCE.onOpen(level, layout);
    }

    @Override
    public void onClose(final ServerLevel level, final ArenaDefinition arena, final ArenaLayout layout)
    {
        if (surge)
        {
            endSurge(level, arena, layout);
        }
        // never a motor left at full speed in the save (the server's stop closes the arena too, before saving)
        motorsBack(level);
        slowEveryone(level.getServer());
        lampsBack(level);
        surge = false;
        lastPull.clear();
        arcs.clear();
        PiegePresses.INSTANCE.onClose(level);
    }

    @Override
    public List<ArenaEventClock.Spec> events()
    {
        return List.of(ArenaEventClock.Spec.around(SURGE, Config.ARENA_PIEGE_SURGE_PERIOD.get(), Config.ARENA_EVENT_JITTER.get(),
          Config.ARENA_EVENT_WARNING_SECONDS.get(), Config.ARENA_PIEGE_SURGE_DURATION.get()));
    }

    @Override
    public void onEventPhase(final ServerLevel level, final ArenaDefinition arena, final ArenaLayout layout, final String event,
      final ArenaEventClock.Phase phase)
    {
        if (!SURGE.equals(event))
        {
            return;
        }
        switch (phase)
        {
            case WARNING ->
            {
                for (final ServerPlayer player : ArenaSessions.playersIn(level.getServer(), arena.id()))
                {
                    player.playNotifySound(SoundEvents.BEACON_POWER_SELECT, SoundSource.MASTER, 0.9F, 0.6F);
                }
            }
            case ACTIVE -> startSurge(level, arena, layout);
            case END -> endSurge(level, arena, layout);
        }
    }

    /** Whether the Surge runs now. */
    public boolean surging()
    {
        return surge;
    }

    void startSurge(final ServerLevel level, final ArenaDefinition arena, final ArenaLayout layout)
    {
        final int now = level.getServer().getTickCount();
        surge = true;
        surgeStart = now;
        lastPull.clear();
        arcs.clear();
        lampsAtRest.clear();
        for (final BlockPos pos : lamps(layout))
        {
            if (level.isLoaded(pos) && level.getBlockState(pos).hasProperty(BlockStateProperties.LIT))
            {
                lampsAtRest.put(pos.immutable(), level.getBlockState(pos));
            }
        }
        strobeLit = true;
        labOrder.clear();
        roofOrder.clear();
        for (final ArenaTraps.Trap trap : ArenaTraps.traps(layout))
        {
            (trap.id().startsWith(ROOF_PREFIX) ? roofOrder : labOrder).add(trap.id());
        }
        Collections.shuffle(labOrder, random);
        Collections.shuffle(roofOrder, random);
        firedThisSurge.clear();
        lastRoof = null;
        surgeEnd = now + Config.ARENA_PIEGE_SURGE_DURATION.get() * 20;
        nextAutoFire = now + Math.max(1, Config.ARENA_PIEGE_SURGE_AUTO_FIRE_TICKS.get() / 2);
        speedMotors(level, layout);
        for (final ServerPlayer player : ArenaSessions.playersIn(level.getServer(), arena.id()))
        {
            player.playNotifySound(SoundEvents.BEACON_ACTIVATE, SoundSource.MASTER, 1.0F, 1.4F);
            player.playNotifySound(SoundEvents.LIGHTNING_BOLT_THUNDER, SoundSource.MASTER, 0.35F, 1.8F);
        }
        refreshConsoles(level, arena, layout);
        for (final ServerPlayer fighter : ArenaTargets.fighters(level, arena))
        {
            if (!ArenaDeath.isDead(fighter))
            {
                speedUp(fighter);
            }
        }
    }

    void endSurge(final ServerLevel level, final ArenaDefinition arena, final ArenaLayout layout)
    {
        surge = false;
        lampsBack(level);
        motorsBack(level);
        arcs.clear();
        // A trap still in its normal recharge goes back to red: the Surge's 2 s are over
        for (final ArenaTraps.Trap trap : ArenaTraps.traps(layout))
        {
            if (ArenaTraps.running(arena, trap) || ArenaTraps.recharging(level, arena, trap))
            {
                setConsoles(level, trap, false);
            }
        }
        for (final ServerPlayer player : ArenaSessions.playersIn(level.getServer(), arena.id()))
        {
            player.playNotifySound(SoundEvents.BEACON_DEACTIVATE, SoundSource.MASTER, 0.9F, 1.2F);
        }
        slowEveryone(level.getServer());
        lastPull.clear();
        firedThisSurge.clear();
        SPARK_LAST_POS.clear();
    }

    @Override
    public void tick(final ServerLevel level, final ArenaDefinition arena, final ArenaLayout layout, final List<ServerPlayer> fighters)
    {
        if (surge)
        {
            refreshConsoles(level, arena, layout);
        }
        final int now = level.getServer().getTickCount();
        if (now == lastTick)
        {
            return;
        }
        lastTick = now;
        PiegePresses.INSTANCE.tick(level, layout, fighters, surge);
        speedSweep(level.getServer(), fighters);
        if (!surge)
        {
            return;
        }
        final int t = now - surgeStart;
        if (t % 10 == 0)
        {
            runningSparks(level, fighters);
        }
        if (t > 0 && t % Math.max(1, Config.ARENA_PIEGE_STROBE_TICKS.get()) == 0)
        {
            strobe(level);
        }
        if (t % 5 == 0)
        {
            for (final ArenaTraps.Trap trap : ArenaTraps.traps(layout))
            {
                for (final BlockPos console : trap.consoles())
                {
                    final Vec3 at = Vec3.atCenterOf(console);
                    level.sendParticles(ParticleTypes.ELECTRIC_SPARK, at.x, at.y + 0.5, at.z, 4, 0.3, 0.25, 0.3, 0.05);
                }
            }
        }
        if (t % ALARM_EVERY == 0)
        {
            for (final ServerPlayer player : ArenaSessions.playersIn(level.getServer(), arena.id()))
            {
                player.playNotifySound(ALARM, SoundSource.MASTER, 0.7F, 1.0F);
            }
        }
        if (autoFire && now >= nextAutoFire)
        {
            nextAutoFire = now + Math.max(1, Config.ARENA_PIEGE_SURGE_AUTO_FIRE_TICKS.get());
            autoFire(level, arena, layout, now);
        }
        if (t > 0 && t % ARC_EVERY == 0)
        {
            markArcs(level, layout, now);
        }
        arcs(level, arena, now);
        pushOnBelts(level, layout, fighters);
    }

    // ---------------------------------------------------------------------------------------------------------------
    // The pulls

    /**
     * A pull on a console of the open arena: {@link ArenaTraps#pull} outside a Surge; during one, the trap fires again
     * {@link #SURGE_RECHARGE_TICKS} after its last pull.
     */
    public ArenaTraps.Pull pull(final ServerPlayer player, final BlockPos console)
    {
        if (!surge)
        {
            return ArenaTraps.pull(player, console);
        }
        final String open = ArenaRuntime.open();
        final ArenaDefinition arena = open == null ? null : Arenas.get(open);
        if (arena == null || !ArenaTargets.isFighter(player, arena))
        {
            return ArenaTraps.Pull.NOT_PLAYING;
        }
        final ArenaLayout layout = ArenaLayouts.get(arena);
        final ArenaTraps.Trap trap = ArenaTraps.trapAt(layout, console);
        if (trap == null)
        {
            return ArenaTraps.Pull.NO_TRAP;
        }
        final int now = player.server.getTickCount();
        final Integer last = lastPull.get(trap.id());
        final boolean ready = last == null || now - last >= SURGE_RECHARGE_TICKS;
        final ArenaTraps.Pull result = ArenaTraps.fire(player.serverLevel(), arena, trap, player, ready);
        switch (result)
        {
            case FIRED ->
            {
                lastPull.put(trap.id(), now);
                firedThisSurge.add(trap.id());
                player.displayClientMessage(Component.translatable("interregne.arena.trap.fired").append(" : ")
                  .append(Component.translatable("interregne.arena.trap." + trap.type().id)).withStyle(ChatFormatting.RED), true);
            }
            case COOLDOWN, BUSY ->
            {
                final int seconds = last == null ? 1 : Math.max(1, (last + SURGE_RECHARGE_TICKS - now + 19) / 20);
                player.displayClientMessage(Component.translatable("interregne.arena.trap.cooldown", seconds).withStyle(ChatFormatting.GRAY), true);
            }
            default ->
            {
            }
        }
        return result;
    }

    /** Whether a pull on this trap now would pass the Surge's short recharge (true outside a Surge: the normal rule then). */
    public boolean surgeReady(final ServerLevel level, final ArenaTraps.Trap trap)
    {
        final Integer last = lastPull.get(trap.id());
        return !surge || last == null || level.getServer().getTickCount() - last >= SURGE_RECHARGE_TICKS;
    }

    /** During the Surge, a console turns green as soon as its trap may fire again. */
    private void refreshConsoles(final ServerLevel level, final ArenaDefinition arena, final ArenaLayout layout)
    {
        for (final ArenaTraps.Trap trap : ArenaTraps.traps(layout))
        {
            if (!ArenaTraps.running(arena, trap) && surgeReady(level, trap))
            {
                setConsoles(level, trap, true);
            }
        }
    }

    private static void setConsoles(final ServerLevel level, final ArenaTraps.Trap trap, final boolean ready)
    {
        for (final BlockPos pos : trap.consoles())
        {
            if (!level.isLoaded(pos))
            {
                continue;
            }
            final BlockState state = level.getBlockState(pos);
            if (state.getBlock() instanceof ArenaConsoleBlock && state.getValue(ArenaConsoleBlock.READY) != ready)
            {
                level.setBlock(pos, state.setValue(ArenaConsoleBlock.READY, ready), Block.UPDATE_CLIENTS);
            }
        }
    }

    // ---------------------------------------------------------------------------------------------------------------
    // The Surge: traps that fire by themselves

    /**
     * The next trap as {@link SurgeOrder#next} picks it (the lab and the roof in turn, the traps not yet fired first) fires,
     * its usual 1 s signal first, nobody behind it; it goes to the end of its group's order.
     */
    private void autoFire(final ServerLevel level, final ArenaDefinition arena, final ArenaLayout layout, final int now)
    {
        final Set<String> skip = new HashSet<>();
        for (final ArenaTraps.Trap trap : ArenaTraps.traps(layout))
        {
            if (ArenaTraps.running(arena, trap))
            {
                skip.add(trap.id());
            }
        }
        for (int tries = 0; tries < labOrder.size() + roofOrder.size(); tries++)
        {
            final SurgeOrder.Pick pick = SurgeOrder.next(labOrder, roofOrder, firedThisSurge, skip, lastRoof);
            if (pick == null)
            {
                return;
            }
            final ArenaTraps.Trap trap = ArenaTraps.trap(layout, pick.id());
            if (trap != null && ArenaTraps.fire(level, arena, trap, null, true) == ArenaTraps.Pull.FIRED)
            {
                lastPull.put(pick.id(), now);
                firedThisSurge.add(pick.id());
                if (pick.inTurn())
                {
                    lastRoof = pick.roof();
                }
                final List<String> order = pick.roof() ? roofOrder : labOrder;
                order.remove(pick.id());
                order.add(pick.id());
                return;
            }
            skip.add(pick.id());
        }
    }

    /**
     * Which trap the Surge fires by itself next. Pure, for the JUnit tests (a nested class: the tests never load the
     * gimmick and its sounds).
     */
    public static final class SurgeOrder
    {
        /**
         * @param id     the trap
         * @param roof   whether it is one of the roof's
         * @param inTurn whether it comes from the expected group (the alternation moves on only then)
         */
        public record Pick(String id, boolean roof, boolean inTurn)
        {
        }

        private SurgeOrder()
        {
        }

        /**
         * <ol>
         *   <li>the expected group alternates: the lab first, then the roof, the lab…;</li>
         *   <li>in that group, a trap not yet fired during this Surge (by itself or from a console) comes first, then the
         *   others, in the group's order;</li>
         *   <li>the running traps (and those in {@code skip}) are passed over; when the whole expected group is, the other
         *   group gives the shot, and the alternation does not move.</li>
         * </ol>
         *
         * @param lastRoof the group of the last shot taken in its turn, null before the first
         * @return null when every trap is passed over
         */
        @Nullable
        public static Pick next(final List<String> lab, final List<String> roof, final Set<String> fired, final Set<String> skip,
          @Nullable final Boolean lastRoof)
        {
            final boolean wantRoof = lastRoof != null && !lastRoof;
            final String expected = pick(wantRoof ? roof : lab, fired, skip);
            if (expected != null)
            {
                return new Pick(expected, wantRoof, true);
            }
            final String other = pick(wantRoof ? lab : roof, fired, skip);
            return other == null ? null : new Pick(other, !wantRoof, false);
        }

        @Nullable
        private static String pick(final List<String> group, final Set<String> fired, final Set<String> skip)
        {
            String fallback = null;
            for (final String id : group)
            {
                if (skip.contains(id))
                {
                    continue;
                }
                if (!fired.contains(id))
                {
                    return id;
                }
                if (fallback == null)
                {
                    fallback = id;
                }
            }
            return fallback;
        }
    }

    // ---------------------------------------------------------------------------------------------------------------
    // The Surge: everyone runs faster

    /** Every fighter of the Surge has the speed, nobody else keeps it (a death, the exit, a safe zone, a logout). */
    private void speedSweep(final MinecraftServer server, final List<ServerPlayer> fighters)
    {
        final Set<UUID> fast = new HashSet<>();
        if (surge)
        {
            for (final ServerPlayer fighter : fighters)
            {
                if (!ArenaDeath.isDead(fighter))
                {
                    fast.add(fighter.getUUID());
                    speedUp(fighter);
                }
            }
        }
        for (final ServerPlayer player : server.getPlayerList().getPlayers())
        {
            if (!fast.contains(player.getUUID()))
            {
                slowDown(player);
            }
        }
    }

    private void slowEveryone(final MinecraftServer server)
    {
        for (final ServerPlayer player : server.getPlayerList().getPlayers())
        {
            slowDown(player);
        }
    }

    private static void speedUp(final ServerPlayer player)
    {
        final AttributeInstance speed = player.getAttribute(Attributes.MOVEMENT_SPEED);
        if (speed == null)
        {
            return;
        }
        final double amount = Config.ARENA_PIEGE_SURGE_SPEED.get();
        final AttributeModifier current = speed.getModifier(SURGE_SPEED_ID);
        if (current == null || current.amount() != amount)
        {
            speed.addOrUpdateTransientModifier(new AttributeModifier(SURGE_SPEED_ID, amount, AttributeModifier.Operation.ADD_MULTIPLIED_BASE));
            if (current == null)
            {
                ArenaHud.push(player);
            }
        }
    }

    /** The Surge's speed taken back from this player (nothing when he has none): also the parts' death and exit hook. */
    static void slowDown(final ServerPlayer player)
    {
        final AttributeInstance speed = player.getAttribute(Attributes.MOVEMENT_SPEED);
        if (speed != null && speed.getModifier(SURGE_SPEED_ID) != null)
        {
            speed.removeModifier(SURGE_SPEED_ID);
            ArenaHud.push(player);
        }
    }

    /** Whether this player runs with the Surge's speed now. */
    public static boolean hasSurgeSpeed(final ServerPlayer player)
    {
        final AttributeInstance speed = player.getAttribute(Attributes.MOVEMENT_SPEED);
        return speed != null && speed.getModifier(SURGE_SPEED_ID) != null;
    }

    /** Where each fighter stood at the previous spark pass, every 10 ticks. */
    private static final Map<UUID, Vec3> SPARK_LAST_POS = new ConcurrentHashMap<>();

    /**
     * Sparks at the feet of the fighters who run during the Surge. A player's
     * getDeltaMovement stays near zero on the server (the client moves him), so
     * the run is read from the distance covered since the previous pass.
     */
    private static void runningSparks(final ServerLevel level, final List<ServerPlayer> fighters)
    {
        for (final ServerPlayer player : fighters)
        {
            final Vec3 now = player.position();
            final Vec3 before = SPARK_LAST_POS.put(player.getUUID(), now);
            if (before == null || player.level() != level || !hasSurgeSpeed(player))
            {
                continue;
            }
            final double dx = now.x - before.x;
            final double dz = now.z - before.z;
            if (dx * dx + dz * dz > 0.25)
            {
                level.sendParticles(ParticleTypes.ELECTRIC_SPARK, now.x, now.y + 0.1, now.z, 3, 0.2, 0.05, 0.2, 0.02);
            }
        }
    }

    /** The HUD's « Surtension » line for whoever runs with its speed, with the Surge's time left. */
    static void fillHud(final ServerPlayer player, final ArenaHud.State hud)
    {
        if (!INSTANCE.surge || !hasSurgeSpeed(player))
        {
            return;
        }
        final int total = Math.max(1, INSTANCE.surgeEnd - INSTANCE.surgeStart);
        final int left = Math.max(1, Math.min(total, INSTANCE.surgeEnd - player.server.getTickCount()));
        hud.bonuses.add(new ArenaStatePayload.Bonus(HUD_BONUS, left, total));
    }

    // ---------------------------------------------------------------------------------------------------------------
    // The Surge: arcs on the marked slabs

    /** {@link #ARCS_PER_WAVE} slabs not already marked, at random, strike {@link #ARC_WARN} ticks from now. */
    private void markArcs(final ServerLevel level, final ArenaLayout layout, final int now)
    {
        final List<BlockPos> free = new ArrayList<>();
        for (final BlockPos slab : positions(layout, "dallesArc"))
        {
            if (!arcs.containsKey(slab) && level.isLoaded(slab))
            {
                free.add(slab);
            }
        }
        Collections.shuffle(free, random);
        for (int i = 0; i < Math.min(ARCS_PER_WAVE, free.size()); i++)
        {
            markArc(level, free.get(i), now);
        }
    }

    private void markArc(final ServerLevel level, final BlockPos slab, final int now)
    {
        arcs.put(slab.immutable(), now + ARC_WARN);
        final Vec3 top = Vec3.atBottomCenterOf(slab.above());
        level.playSound(null, top.x, top.y, top.z, SoundEvents.REDSTONE_TORCH_BURNOUT, SoundSource.BLOCKS, 0.8F, 1.9F);
        PacketDistributor.sendToPlayersInDimension(level, ArenaFxPayload.at(FX_CHANNEL, FX_ARC_WARN, top, SURGE_COLOR, ARC_WARN, 1F));
    }

    /** The marked slabs spark until their arc, which strikes once. */
    private void arcs(final ServerLevel level, final ArenaDefinition arena, final int now)
    {
        if (arcs.isEmpty())
        {
            return;
        }
        final List<BlockPos> strike = new ArrayList<>();
        for (final Map.Entry<BlockPos, Integer> arc : arcs.entrySet())
        {
            if (now >= arc.getValue())
            {
                strike.add(arc.getKey());
            }
            else if ((arc.getValue() - now) % 4 == 0)
            {
                final Vec3 top = Vec3.atBottomCenterOf(arc.getKey().above());
                level.sendParticles(ParticleTypes.ELECTRIC_SPARK, top.x, top.y + 0.1, top.z, 6, 0.35, 0.05, 0.35, 0.08);
            }
        }
        for (final BlockPos slab : strike)
        {
            arcs.remove(slab);
            strikeArc(level, arena, slab);
        }
    }

    /** The arc: a line of sparks from the rod above down to the slab, a flash, and the damage on whoever stands on it. */
    private static void strikeArc(final ServerLevel level, final ArenaDefinition arena, final BlockPos slab)
    {
        final Vec3 top = Vec3.atBottomCenterOf(slab.above());
        double ceiling = top.y + 6;
        for (int dy = 1; dy <= 12; dy++)
        {
            if (!level.getBlockState(slab.above(dy)).isAir())
            {
                ceiling = slab.getY() + dy;
                break;
            }
        }
        for (double y = top.y; y <= ceiling; y += 0.25)
        {
            level.sendParticles(ParticleTypes.ELECTRIC_SPARK, top.x + (level.random.nextDouble() - 0.5) * 0.12, y,
              top.z + (level.random.nextDouble() - 0.5) * 0.12, 1, 0, 0, 0, 0);
            if (((int) (y * 4)) % 2 == 0)
            {
                level.sendParticles(ParticleTypes.END_ROD, top.x, y, top.z, 1, 0.04, 0, 0.04, 0);
            }
        }
        level.sendParticles(ParticleTypes.FLASH, top.x, top.y + 0.3, top.z, 1, 0, 0, 0, 0);
        level.sendParticles(ParticleTypes.ELECTRIC_SPARK, top.x, top.y + 0.1, top.z, 30, 0.5, 0.1, 0.5, 0.25);
        level.playSound(null, top.x, top.y, top.z, ARC, SoundSource.BLOCKS, 1.6F, 1.0F);
        PacketDistributor.sendToPlayersInDimension(level, new ArenaFxPayload(FX_CHANNEL, FX_ARC, List.of(top, new Vec3(top.x, ceiling, top.z)),
          SURGE_COLOR, 6, 1F));
        final float damage = Config.ARENA_PIEGE_ARC_DAMAGE.get();
        for (final ServerPlayer player : ArenaTargets.fighters(level, arena))
        {
            if (player.level() != level || ArenaTraps.trapImmune(player))
            {
                continue;
            }
            final double dx = player.getX() - top.x;
            final double dz = player.getZ() - top.z;
            final double above = player.getY() - top.y;
            if (dx * dx + dz * dz < ARC_REACH * ARC_REACH && above >= -0.5 && above < 2.5)
            {
                player.invulnerableTime = 0;
                player.hurt(level.damageSources().generic(), damage);
            }
        }
    }

    // ---------------------------------------------------------------------------------------------------------------
    // The Surge: lamps, belts, motors

    /** Every lamp of the lab goes off or on together (2 flashes a second at most, see the settings). */
    private void strobe(final ServerLevel level)
    {
        strobeLit = !strobeLit;
        for (final BlockPos pos : lampsAtRest.keySet())
        {
            if (!level.isLoaded(pos))
            {
                continue;
            }
            final BlockState now = level.getBlockState(pos);
            if (now.hasProperty(BlockStateProperties.LIT) && now.getValue(BlockStateProperties.LIT) != strobeLit)
            {
                level.setBlock(pos, now.setValue(BlockStateProperties.LIT, strobeLit), Block.UPDATE_CLIENTS);
            }
            if (strobeLit && random.nextInt(4) == 0)
            {
                final Vec3 at = Vec3.atCenterOf(pos);
                level.sendParticles(ParticleTypes.ELECTRIC_SPARK, at.x, at.y, at.z, 4, 0.45, 0.45, 0.45, 0.08);
            }
        }
    }

    /** The lamps as the build has them (the Surge is over, the arena closes or opens). */
    private void lampsBack(final ServerLevel level)
    {
        for (final Map.Entry<BlockPos, BlockState> lamp : lampsAtRest.entrySet())
        {
            if (level.isLoaded(lamp.getKey()) && level.getBlockState(lamp.getKey()).getBlock() == lamp.getValue().getBlock())
            {
                level.setBlock(lamp.getKey(), lamp.getValue(), Block.UPDATE_CLIENTS);
            }
        }
        lampsAtRest.clear();
    }

    /**
     * Whoever stands on a Create belt during the Surge is carried at least {@link #BELT_PUSH} a tick along it, towards
     * the nearest motor (the corridors' belts run outwards, their motors at the outer ends).
     */
    public void pushOnBelts(final ServerLevel level, final ArenaLayout layout, final List<ServerPlayer> fighters)
    {
        final List<BlockPos> motors = positions(layout, "moteurs");
        for (final ServerPlayer player : fighters)
        {
            if (player.level() != level)
            {
                continue;
            }
            BlockState belt = level.getBlockState(player.blockPosition());
            if (!isBelt(belt))
            {
                belt = level.getBlockState(BlockPos.containing(player.getX(), player.getY() - 0.3, player.getZ()));
                if (!isBelt(belt))
                {
                    continue;
                }
            }
            final Direction.Axis axis = belt.getOptionalValue(BlockStateProperties.HORIZONTAL_FACING).map(Direction::getAxis).orElse(Direction.Axis.Z);
            BlockPos motor = null;
            for (final BlockPos candidate : motors)
            {
                if (motor == null || candidate.distToCenterSqr(player.position()) < motor.distToCenterSqr(player.position()))
                {
                    motor = candidate;
                }
            }
            final double sign;
            if (motor != null)
            {
                sign = Math.signum(axis == Direction.Axis.X ? motor.getX() + 0.5 - player.getX() : motor.getZ() + 0.5 - player.getZ());
            }
            else
            {
                sign = belt.getOptionalValue(BlockStateProperties.HORIZONTAL_FACING).map(f -> (double) f.getAxisDirection().getStep()).orElse(1.0);
            }
            if (sign == 0)
            {
                continue;
            }
            final Vec3 motion = player.getDeltaMovement();
            final double along = axis == Direction.Axis.X ? motion.x : motion.z;
            if (along * sign >= BELT_PUSH)
            {
                continue;
            }
            final double set = sign * BELT_PUSH;
            player.setDeltaMovement(axis == Direction.Axis.X ? set : motion.x, motion.y, axis == Direction.Axis.Z ? set : motion.z);
            player.hurtMarked = true;
        }
    }

    private static boolean isBelt(final BlockState state)
    {
        return !state.isAir() && BELT.equals(BuiltInRegistries.BLOCK.getKey(state.getBlock()));
    }

    /** The belts' motors at {@code piege.surgeMotorRpm}, their speed as built kept to put back (its sign too). */
    private void speedMotors(final ServerLevel level, final ArenaLayout layout)
    {
        final int rpm = Config.ARENA_PIEGE_SURGE_MOTOR_RPM.get();
        for (final BlockPos pos : positions(layout, "moteurs"))
        {
            if (!level.isLoaded(pos))
            {
                continue;
            }
            final Integer speed = motorsAtRest.containsKey(pos) ? motorsAtRest.get(pos) : motorSpeed(level, pos);
            if (speed == null)
            {
                if (!warnedMotor)
                {
                    warnedMotor = true;
                    InterregneMod.LOGGER.error("Piège : le moteur en {} n'a pas de ScrollValue (Create absent ou changé), les tapis ne s'accélèrent pas", pos);
                }
                continue;
            }
            motorsAtRest.put(pos.immutable(), speed);
            setMotorSpeed(level, pos, speed < 0 ? -rpm : rpm);
        }
    }

    /** The motors at the speed the build gave them. */
    private void motorsBack(final ServerLevel level)
    {
        for (final Map.Entry<BlockPos, Integer> motor : motorsAtRest.entrySet())
        {
            if (level.isLoaded(motor.getKey()))
            {
                setMotorSpeed(level, motor.getKey(), motor.getValue());
            }
        }
        motorsAtRest.clear();
    }

    /** A Create motor's set speed (its {@code ScrollValue}), null when there is none here. */
    @Nullable
    public static Integer motorSpeed(final ServerLevel level, final BlockPos pos)
    {
        final BlockEntity entity = level.getBlockEntity(pos);
        if (entity == null)
        {
            return null;
        }
        final CompoundTag tag = entity.saveWithFullMetadata(level.registryAccess());
        return tag.contains("ScrollValue", Tag.TAG_ANY_NUMERIC) ? tag.getInt("ScrollValue") : null;
    }

    /**
     * Sets a Create motor's speed without Create's API (not a compile dependency): its scroll behaviour's
     * {@code setValue}, which tells the kinetic network; failing that, the block is put back with the new
     * {@code ScrollValue} in its saved data, and Create works the network out again.
     */
    private static void setMotorSpeed(final ServerLevel level, final BlockPos pos, final int speed)
    {
        final BlockEntity entity = level.getBlockEntity(pos);
        if (entity == null)
        {
            return;
        }
        try
        {
            final Object behaviour = entity.getClass().getField("generatedSpeed").get(entity);
            behaviour.getClass().getMethod("setValue", int.class).invoke(behaviour, speed);
            return;
        }
        catch (final ReflectiveOperationException | RuntimeException e)
        {
            InterregneMod.LOGGER.debug("Piège : moteur en {} réglé par sa sauvegarde ({})", pos, e.toString());
        }
        final CompoundTag tag = entity.saveWithFullMetadata(level.registryAccess());
        if (!tag.contains("ScrollValue", Tag.TAG_ANY_NUMERIC))
        {
            return;
        }
        tag.putInt("ScrollValue", speed);
        tag.remove("Speed");
        tag.remove("Network");
        tag.remove("Source");
        final BlockState state = level.getBlockState(pos);
        level.setBlock(pos, Blocks.AIR.defaultBlockState(), Block.UPDATE_CLIENTS | Block.UPDATE_KNOWN_SHAPE);
        level.setBlock(pos, state, Block.UPDATE_ALL);
        final BlockEntity fresh = level.getBlockEntity(pos);
        if (fresh != null)
        {
            fresh.loadWithComponents(tag, level.registryAccess());
            fresh.setChanged();
            level.sendBlockUpdated(pos, state, state, Block.UPDATE_CLIENTS);
        }
    }

    // ---------------------------------------------------------------------------------------------------------------
    // The Noyau's Overload

    /** An objective of this arena is taken: the Overload. */
    static void onCapture(final ServerLevel level, final ArenaDefinition arena, final ArenaLayout.Objective objective, final Vec3 where,
      final List<ServerPlayer> winners)
    {
        final ArenaLayout layout = ArenaLayouts.get(arena);
        if (Gimmicks.of(layout) != INSTANCE)
        {
            return;
        }
        overload(level, arena, layout, objective, where, winners);
    }

    /**
     * The Noyau's Overload: every trap of the lab fires at once against the other sides ({@link ArenaTraps.FireOptions#force}:
     * a trap already running starts again), each credited to the winner nearest to it; the winners' whole side is immune
     * to the traps for {@code piege.overloadImmunitySeconds}. When the Noyau stands on the trapdoor, its floor under the
     * capture circle stays (a platform); a fallen ally is put back on it, or on the room's edge when the Noyau is
     * elsewhere.
     */
    public static void overload(final ServerLevel level, final ArenaDefinition arena, final ArenaLayout layout, final ArenaLayout.Objective objective,
      final Vec3 where, final List<ServerPlayer> winners)
    {
        final List<ServerPlayer> inArena = new ArrayList<>(ArenaSessions.playersIn(level.getServer(), arena.id()));
        for (final ServerPlayer winner : winners)
        {
            if (!inArena.contains(winner))
            {
                inArena.add(winner);
            }
        }
        final Set<Integer> colonies = new HashSet<>();
        final Set<UUID> side = new HashSet<>();
        for (final ServerPlayer winner : winners)
        {
            side.add(winner.getUUID());
            final Integer colony = ArenaCamps.colonyOf(winner);
            if (colony != null)
            {
                colonies.add(colony);
            }
        }
        for (final ServerPlayer player : inArena)
        {
            final Integer colony = ArenaCamps.colonyOf(player);
            if (colony != null && colonies.contains(colony))
            {
                side.add(player.getUUID());
            }
        }
        final int immunity = Config.ARENA_PIEGE_OVERLOAD_IMMUNITY_SECONDS.get() * 20;
        for (final ServerPlayer player : inArena)
        {
            if (side.contains(player.getUUID()))
            {
                ArenaTraps.grantTrapImmunity(player, immunity);
                ArenaZoneBonuses.grant(player, ArenaZoneBonuses.OVERLOAD, immunity);
            }
        }

        final BlockPos under = BlockPos.containing(where).below();
        final List<ArenaTraps.Trap> traps = ArenaTraps.traps(layout);
        BoundingBox platformFloor = null;
        for (final ArenaTraps.Trap trap : traps)
        {
            if (trap.type() == ArenaTraps.Type.TRAPPE && trap.floor() != null && trap.floor().isInside(under))
            {
                platformFloor = trap.floor();
            }
        }
        final double keep = objective.radius() + 0.5;
        final Predicate<BlockPos> platform = platformFloor == null ? null : pos -> {
            final double dx = pos.getX() + 0.5 - where.x;
            final double dz = pos.getZ() + 0.5 - where.z;
            return dx * dx + dz * dz < keep * keep;
        };
        final Consumer<ServerPlayer> rescue = rescue(level, traps, platformFloor, where);
        final ArenaTraps.FireOptions options = new ArenaTraps.FireOptions(side, platform, rescue, true);
        int fired = 0;
        for (final ArenaTraps.Trap trap : traps)
        {
            if (ArenaTraps.fire(level, arena, trap, nearest(winners, trap.centre()), true, options) == ArenaTraps.Pull.FIRED)
            {
                fired++;
            }
        }
        announce(level, inArena, side, where);
        InterregneMod.LOGGER.info("Arène {} : surcharge du Noyau par {} ({} piège(s), camp de {} joueur(s), plateforme {})", arena.id(),
          winners.isEmpty() ? "personne" : winners.get(0).getGameProfile().getName(), fired, side.size(), platform != null);
    }

    @Nullable
    private static ServerPlayer nearest(final List<ServerPlayer> winners, final Vec3 to)
    {
        ServerPlayer best = null;
        for (final ServerPlayer winner : winners)
        {
            if (ArenaDeath.isDead(winner))
            {
                continue;
            }
            if (best == null || winner.position().distanceToSqr(to) < best.position().distanceToSqr(to))
            {
                best = winner;
            }
        }
        return best;
    }

    /**
     * Where an ally who fell through the opened floor goes: onto the platform under the Noyau, or, the Noyau elsewhere,
     * onto the nearest standing place just off the trapdoors' floors (worked out once, here).
     */
    private static Consumer<ServerPlayer> rescue(final ServerLevel level, final List<ArenaTraps.Trap> traps, @Nullable final BoundingBox platformFloor,
      final Vec3 where)
    {
        if (platformFloor != null)
        {
            final Vec3 on = new Vec3(where.x, platformFloor.maxY() + 1, where.z);
            return player -> putBack(level, player, on);
        }
        final List<Vec3> edges = new ArrayList<>();
        for (final ArenaTraps.Trap trap : traps)
        {
            final BoundingBox floor = trap.floor();
            if (trap.type() != ArenaTraps.Type.TRAPPE || floor == null)
            {
                continue;
            }
            final int y = floor.maxY() + 1;
            for (int x = floor.minX() - 1; x <= floor.maxX() + 1; x++)
            {
                for (int z = floor.minZ() - 1; z <= floor.maxZ() + 1; z++)
                {
                    final boolean ring = x == floor.minX() - 1 || x == floor.maxX() + 1 || z == floor.minZ() - 1 || z == floor.maxZ() + 1;
                    final BlockPos feet = new BlockPos(x, y, z);
                    if (ring && level.isLoaded(feet) && standable(level, feet))
                    {
                        edges.add(Vec3.atBottomCenterOf(feet));
                    }
                }
            }
        }
        return player -> {
            Vec3 best = where;
            double bestDistance = Double.MAX_VALUE;
            for (final Vec3 edge : edges)
            {
                final double d = edge.distanceToSqr(player.getX(), edge.y, player.getZ());
                if (d < bestDistance)
                {
                    bestDistance = d;
                    best = edge;
                }
            }
            putBack(level, player, best);
        };
    }

    private static boolean standable(final ServerLevel level, final BlockPos feet)
    {
        return !level.getBlockState(feet.below()).getCollisionShape(level, feet.below()).isEmpty()
          && level.getBlockState(feet).getCollisionShape(level, feet).isEmpty()
          && level.getBlockState(feet.above()).getCollisionShape(level, feet.above()).isEmpty();
    }

    private static void putBack(final ServerLevel level, final ServerPlayer player, final Vec3 at)
    {
        player.teleportTo(level, at.x, at.y, at.z, player.getYRot(), player.getXRot());
        player.setDeltaMovement(Vec3.ZERO);
        player.resetFallDistance();
        player.hurtMarked = true;
        level.sendParticles(ParticleTypes.REVERSE_PORTAL, at.x, at.y + 1, at.z, 30, 0.3, 0.6, 0.3, 0.05);
        level.playSound(null, at.x, at.y, at.z, SoundEvents.ENDERMAN_TELEPORT, SoundSource.PLAYERS, 0.8F, 1.3F);
    }

    /**
     * « SURCHARGE » to the whole arena: title, sound, a bolt over the Noyau, the camera shaking. The vanilla title is
     * drawn bold at 4x the GUI scale: one short word (about 63 px, 252 once scaled) is what fits the narrowest GUI
     * (320 px wide) without reaching the bonus plates in the top left; « SURCHARGE DU NOYAU » ran off the screen.
     */
    private static void announce(final ServerLevel level, final List<ServerPlayer> inArena, final Set<UUID> side, final Vec3 where)
    {
        final LightningBolt bolt = EntityType.LIGHTNING_BOLT.create(level);
        if (bolt != null)
        {
            bolt.moveTo(where.x, where.y, where.z);
            bolt.setVisualOnly(true);
            level.addFreshEntity(bolt);
        }
        level.sendParticles(ParticleTypes.ELECTRIC_SPARK, where.x, where.y + 1, where.z, 80, 1.5, 1.2, 1.5, 0.4);
        level.sendParticles(ParticleTypes.FLASH, where.x, where.y + 1.5, where.z, 1, 0, 0, 0, 0);
        PacketDistributor.sendToPlayersInDimension(level, ArenaFxPayload.at(FX_CHANNEL, FX_ARC, where, OVERLOAD_COLOR, 10, 1F));
        final Component title = Component.translatableWithFallback("interregne.arena.piege.overload", "SURCHARGE")
          .withStyle(ChatFormatting.AQUA, ChatFormatting.BOLD);
        final Component ours = Component.translatableWithFallback("interregne.arena.piege.overload_ours", "Les pièges frappent l'ennemi")
          .withStyle(ChatFormatting.GREEN);
        final Component theirs = Component.translatableWithFallback("interregne.arena.piege.overload_theirs", "Tous les pièges contre vous !")
          .withStyle(ChatFormatting.RED);
        for (final ServerPlayer player : inArena)
        {
            player.connection.send(new ClientboundSetTitlesAnimationPacket(4, 40, 12));
            player.connection.send(new ClientboundSetSubtitleTextPacket(side.contains(player.getUUID()) ? ours : theirs));
            player.connection.send(new ClientboundSetTitleTextPacket(title));
            player.playNotifySound(OVERLOAD, SoundSource.MASTER, 1.0F, 1.0F);
            PacketDistributor.sendToPlayer(player, new ArenaShakePayload(1.4F, 20));
        }
    }

    // ---------------------------------------------------------------------------------------------------------------
    // Dev

    @Override
    public boolean devTrigger(final ServerLevel level, final ArenaDefinition arena, final ArenaLayout layout, final String what)
    {
        switch (what)
        {
            case "surcharge" ->
            {
                // the Overload as if the players of the arena had taken the Noyau at its first place
                final ArenaLayout.Objective core = layout.objectives().isEmpty() ? null : layout.objectives().get(0);
                if (core == null || core.positions().isEmpty())
                {
                    return false;
                }
                final BlockPos at = core.positions().get(0);
                overload(level, arena, layout, core, new Vec3(at.getX() + 0.5, at.getY(), at.getZ() + 0.5),
                  ArenaSessions.playersIn(level.getServer(), arena.id()));
                return true;
            }
            case "lampes" ->
            {
                if (!surge)
                {
                    startSurge(level, arena, layout);
                }
                strobe(level);
                return true;
            }
            case "trappe" ->
            {
                // the trapdoor of the Noyau held open 2 min instead of 3 s, long enough for a capture to see the pit
                final ArenaTraps.Trap trap = ArenaTraps.trap(layout, "trappe_noyau");
                if (trap == null)
                {
                    return false;
                }
                final ArenaTraps.Trap held = new ArenaTraps.Trap(trap.id(), trap.type(), trap.consoles(), trap.volume(), trap.floor(),
                  120 * 20, trap.damage(), trap.force());
                return ArenaTraps.fire(level, arena, held, null, true) == ArenaTraps.Pull.FIRED;
            }
            default ->
            {
                return false;
            }
        }
    }

    /** For the GameTests: the Surge on or off at once, without the clock. */
    public void setSurgeForTest(final ServerLevel level, final ArenaDefinition arena, final ArenaLayout layout, final boolean on)
    {
        if (on)
        {
            startSurge(level, arena, layout);
        }
        else if (surge)
        {
            endSurge(level, arena, layout);
        }
    }

    /** For the GameTests: whether the Surge fires the traps by itself (on, unless a test about the consoles turns it off). */
    public void setAutoFireForTest(final boolean on)
    {
        autoFire = on;
    }

    /** For the GameTests: the traps fired during this Surge, by themselves or from a console. */
    public Set<String> firedThisSurgeForTest()
    {
        return Set.copyOf(firedThisSurge);
    }

    /** For the GameTests: this slab marked now, its arc {@link #ARC_WARN} ticks later. */
    public void markArcForTest(final ServerLevel level, final BlockPos slab)
    {
        markArc(level, slab, level.getServer().getTickCount());
    }

    /** For the GameTests: back to rest, nothing remembered. */
    public void resetForTest(@Nullable final ServerLevel level)
    {
        if (level != null)
        {
            lampsBack(level);
            motorsBack(level);
            slowEveryone(level.getServer());
        }
        PiegePresses.INSTANCE.resetForTest(level);
        lampsAtRest.clear();
        motorsAtRest.clear();
        arcs.clear();
        labOrder.clear();
        roofOrder.clear();
        firedThisSurge.clear();
        lastRoof = null;
        autoFire = true;
        surge = false;
        lastTick = Integer.MIN_VALUE;
        lastPull.clear();
    }

    /** The open arena's level, null without one: for the parts' listeners. */
    @Nullable
    static ServerLevel openLevel(final net.minecraft.server.MinecraftServer server)
    {
        final String open = ArenaRuntime.open();
        final ArenaDefinition arena = open == null ? null : Arenas.get(open);
        return arena == null ? null : ArenaImporter.level(server, arena);
    }
}
