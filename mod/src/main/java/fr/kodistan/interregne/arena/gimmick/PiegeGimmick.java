package fr.kodistan.interregne.arena.gimmick;

import fr.kodistan.interregne.Config;
import fr.kodistan.interregne.arena.ArenaDefinition;
import fr.kodistan.interregne.arena.ArenaImporter;
import fr.kodistan.interregne.arena.ArenaLayout;
import fr.kodistan.interregne.arena.ArenaLayouts;
import fr.kodistan.interregne.arena.ArenaRuntime;
import fr.kodistan.interregne.arena.ArenaSessions;
import fr.kodistan.interregne.arena.ArenaTargets;
import fr.kodistan.interregne.arena.ArenaTraps;
import fr.kodistan.interregne.arena.Arenas;
import fr.kodistan.interregne.arena.block.ArenaConsoleBlock;
import fr.kodistan.interregne.network.ArenaFxPayload;
import net.minecraft.ChatFormatting;
import net.minecraft.core.BlockPos;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.network.PacketDistributor;
import org.jetbrains.annotations.Nullable;

import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Random;
import java.util.concurrent.ConcurrentHashMap;

/**
 * The gimmick of Le Piège, the scientist's laboratory (type {@code piege}, mod/docs/arenes-gameplay.md, 4.4): pull the
 * lever at the right moment.
 * <ul>
 *   <li><b>The consoles.</b> The traps of {@code gimmick.pieges} are fired from their consoles ({@link ArenaTraps}: signal,
 *   effect, a kill credited to who pulled).</li>
 *   <li><b>The Surge</b> ({@code surtension}): for its length every trap fires again {@link #SURGE_RECHARGE_TICKS} after
 *   its last pull (instead of {@code trapCooldownSeconds}), the consoles turn green as soon as they may, the lab's lamps
 *   ({@code gimmick.lampes}) flicker and spark. Chaos on purpose.</li>
 *   <li><b>The scientist's key.</b> Whoever takes an objective of this arena (the Noyau) gets {@link #KEY_TICKS} of
 *   levers with no recharge at all ({@link ArenaTraps#grantKey}).</li>
 *   <li><b>The presses</b> of the north and south corridors fall all game long, twice as often during the Surge
 *   ({@link PiegePresses}).</li>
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
    /** The scientist's key: 30 s of levers with no recharge. */
    public static final int KEY_TICKS = 30 * 20;
    /** The channel of this arena's {@link ArenaFxPayload}s ({@code piege} is the traps' own). */
    public static final String FX_CHANNEL = "piege_labo";
    public static final String FX_KEY = "cle";
    public static final int KEY_COLOR = 0xFFC93C;
    public static final int SURGE_COLOR = 0x7FE8FF;

    private final Random random = new Random();
    /** The tick of each trap's last pull during the Surge, by trap id. */
    private final Map<String, Integer> lastPull = new ConcurrentHashMap<>();
    /** The lamps as the build has them, while the Surge makes them flicker. */
    private final Map<BlockPos, BlockState> lampsAtRest = new LinkedHashMap<>();
    private volatile boolean surge;
    private int ticks;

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
    }

    static List<BlockPos> lamps(final ArenaLayout layout)
    {
        return layout.gimmick() != null && layout.gimmick().has("lampes") ? layout.gimmick().positions("lampes") : List.of();
    }

    // ---------------------------------------------------------------------------------------------------------------
    // Opening, closing, the clock

    @Override
    public void onOpen(final ServerLevel level, final ArenaDefinition arena, final ArenaLayout layout)
    {
        lampsBack(level);
        surge = false;
        lastPull.clear();
        ticks = 0;
        PiegePresses.INSTANCE.onOpen(level, layout);
    }

    @Override
    public void onClose(final ServerLevel level, final ArenaDefinition arena, final ArenaLayout layout)
    {
        if (surge)
        {
            endSurge(level, arena, layout);
        }
        lampsBack(level);
        surge = false;
        lastPull.clear();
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
        surge = true;
        lastPull.clear();
        lampsAtRest.clear();
        for (final BlockPos pos : lamps(layout))
        {
            if (level.isLoaded(pos) && level.getBlockState(pos).hasProperty(BlockStateProperties.LIT))
            {
                lampsAtRest.put(pos.immutable(), level.getBlockState(pos));
            }
        }
        for (final ServerPlayer player : ArenaSessions.playersIn(level.getServer(), arena.id()))
        {
            player.playNotifySound(SoundEvents.BEACON_ACTIVATE, SoundSource.MASTER, 1.0F, 1.4F);
            player.playNotifySound(SoundEvents.LIGHTNING_BOLT_THUNDER, SoundSource.MASTER, 0.35F, 1.8F);
        }
        refreshConsoles(level, arena, layout);
    }

    void endSurge(final ServerLevel level, final ArenaDefinition arena, final ArenaLayout layout)
    {
        surge = false;
        lampsBack(level);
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
        lastPull.clear();
    }

    @Override
    public void tick(final ServerLevel level, final ArenaDefinition arena, final ArenaLayout layout, final List<ServerPlayer> fighters)
    {
        ticks++;
        PiegePresses.INSTANCE.tick(level, layout, fighters, surge);
        if (!surge)
        {
            return;
        }
        refreshConsoles(level, arena, layout);
        if (ticks % 3 == 0)
        {
            flicker(level);
        }
        if (ticks % 5 == 0)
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
    }

    // ---------------------------------------------------------------------------------------------------------------
    // The pulls

    /**
     * A pull on a console of the open arena: {@link ArenaTraps#pull} outside a Surge; during one, the trap fires again
     * {@link #SURGE_RECHARGE_TICKS} after its last pull, the scientist's key still skipping any wait.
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
    // The lamps

    private void flicker(final ServerLevel level)
    {
        for (final Map.Entry<BlockPos, BlockState> lamp : lampsAtRest.entrySet())
        {
            if (random.nextInt(3) != 0 || !level.isLoaded(lamp.getKey()))
            {
                continue;
            }
            final BlockState now = level.getBlockState(lamp.getKey());
            if (!now.hasProperty(BlockStateProperties.LIT))
            {
                continue;
            }
            final boolean lit = !now.getValue(BlockStateProperties.LIT);
            level.setBlock(lamp.getKey(), now.setValue(BlockStateProperties.LIT, lit), Block.UPDATE_CLIENTS);
            final Vec3 at = Vec3.atCenterOf(lamp.getKey());
            if (lit)
            {
                level.sendParticles(ParticleTypes.ELECTRIC_SPARK, at.x, at.y, at.z, 6, 0.45, 0.45, 0.45, 0.08);
                if (random.nextInt(4) == 0)
                {
                    level.playSound(null, at.x, at.y, at.z, SoundEvents.COPPER_BULB_TURN_ON, SoundSource.BLOCKS, 0.6F, 1.4F + random.nextFloat() * 0.4F);
                }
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

    // ---------------------------------------------------------------------------------------------------------------
    // The scientist's key

    /** An objective of this arena is taken: every winner gets the key, with a golden burst and a chime. */
    static void onCapture(final ServerLevel level, final ArenaDefinition arena, final ArenaLayout.Objective objective, final Vec3 where,
      final List<ServerPlayer> winners)
    {
        if (Gimmicks.of(ArenaLayouts.get(arena)) != INSTANCE)
        {
            return;
        }
        for (final ServerPlayer winner : winners)
        {
            giveKey(winner);
        }
    }

    /** The scientist's key for {@link #KEY_TICKS}: its message, a chime, a golden burst around the player. */
    public static void giveKey(final ServerPlayer player)
    {
        ArenaTraps.grantKey(player, KEY_TICKS);
        final ServerLevel level = player.serverLevel();
        player.playNotifySound(SoundEvents.TRIAL_SPAWNER_OPEN_SHUTTER, SoundSource.MASTER, 1.0F, 1.3F);
        level.sendParticles(ParticleTypes.WAX_ON, player.getX(), player.getY() + 1, player.getZ(), 30, 0.5, 0.8, 0.5, 0.4);
        PacketDistributor.sendToPlayer(player, new ArenaFxPayload(FX_CHANNEL, FX_KEY, List.of(player.position()), KEY_COLOR, KEY_TICKS, 1.0F));
    }

    // ---------------------------------------------------------------------------------------------------------------
    // Dev

    @Override
    public boolean devTrigger(final ServerLevel level, final ArenaDefinition arena, final ArenaLayout layout, final String what)
    {
        switch (what)
        {
            case "cle" ->
            {
                for (final ServerPlayer player : ArenaSessions.playersIn(level.getServer(), arena.id()))
                {
                    giveKey(player);
                }
                return true;
            }
            case "lampes" ->
            {
                if (!surge)
                {
                    startSurge(level, arena, layout);
                }
                flicker(level);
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

    /** For the GameTests: back to rest, nothing remembered. */
    public void resetForTest(@Nullable final ServerLevel level)
    {
        if (level != null)
        {
            lampsBack(level);
        }
        PiegePresses.INSTANCE.resetForTest(level);
        lampsAtRest.clear();
        surge = false;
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
