package fr.kodistan.interregne.arena;

import fr.kodistan.interregne.Config;
import fr.kodistan.interregne.InterregneMod;
import fr.kodistan.interregne.arena.entity.ArenaCrateEntity;
import fr.kodistan.interregne.network.ArenaEventPayload;
import net.minecraft.core.BlockPos;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundSource;
import net.minecraft.util.RandomSource;
import net.minecraft.world.item.ItemStack;
import net.neoforged.neoforge.network.PacketDistributor;
import org.jetbrains.annotations.Nullable;

import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import java.util.function.Function;

/**
 * Airdrops of the open arenas (mod/docs/mode-pvp.md, 5.7; docs/oneshot/mode-pvp-conception.md, 10). Every
 * {@code arena.airdropMinutes} of play (the clock stands still while nobody plays in the arena), the arena is told, a
 * column of light marks one of the file's {@code zonesLargage} for 10 s, then a crate comes down there. Opening it takes
 * 3 s of held right click: the client sends a hold every 5 ticks (vanilla also repeats the interaction while the key is
 * held); the opening stops without one for 10 ticks, at an attack or an item used, beyond 3 blocks, or at a real hit
 * ({@code LivingDamageEvent.Post}: a blow cancelled by the arena, an ally's or one on a protected player, stops nothing).
 * The crate holds a rare item ({@link ArenaRewards}).
 * <p>
 * Everything is in memory: one airdrop at a time; an unopened crate stays until the next one lands (it can still be
 * opened under the next one's light), the closing takes all away, and a crate whose chunk unloaded is forgotten (never
 * loaded back).
 */
public final class ArenaAirdrops
{
    /** The column of light before the crate appears. */
    public static final int BEAM_TICKS = 200;
    /** A held right click this long opens the crate. */
    public static final int OPEN_TICKS = 60;
    /** Without a hold for this long, the key was let go. */
    public static final int HOLD_TIMEOUT_TICKS = 10;
    public static final double REACH = 3;
    /** Where the crate appears, above its zone. */
    static final int FALL_HEIGHT = 28;
    private static final int BEAM_HEIGHT = 40;

    /** An airdrop under way, in one arena. */
    private static final class Drop
    {
        final String arena;
        final BlockPos zone;
        /** Ticks of light left before the crate; 0 once it is there. */
        int beam;
        @Nullable
        ArenaCrateEntity crate;

        Drop(final String arena, final BlockPos zone, final int beam)
        {
            this.arena = arena;
            this.zone = zone;
            this.beam = beam;
        }
    }

    /** A player opening a crate, in game time. */
    public record Opening(ArenaCrateEntity crate, long start, long lastHold)
    {
    }

    @Nullable
    private static Drop drop;
    /** The last airdrop's crate, unopened, waiting for the next one to land. */
    @Nullable
    private static ArenaCrateEntity previous;
    /** Ticks of play left before the next airdrop; negative until the open arena sets it. */
    private static int untilNext = -1;
    @Nullable
    private static String timedArena;
    private static final Map<UUID, Opening> OPENINGS = new ConcurrentHashMap<>();
    private static Function<RandomSource, ItemStack> rewards = ArenaRewards::draw;

    private ArenaAirdrops()
    {
    }

    public static int periodTicks()
    {
        return Config.ARENA_AIRDROP_MINUTES.get() * 60 * 20;
    }

    public static boolean dropsIn(final ArenaDefinition arena)
    {
        return arena.kind() == ArenaDefinition.Kind.OUVERTE && !arena.dropZones().isEmpty();
    }

    // ---------------------------------------------------------------------------------------------------------------
    // The arena's clock

    /** An arena opened: a full period before its first airdrop, nothing left of another one. */
    static void onOpened(final ServerLevel level, final ArenaDefinition arena)
    {
        clear();
        timedArena = arena.id();
        untilNext = periodTicks();
    }

    /** The arena closed: its crate and its openings go. */
    static void onClosed(final ServerLevel level, final ArenaDefinition arena)
    {
        clear();
    }

    /** Every tick while someone plays in the open arena (ArenaRuntime): the clock, the light, the openings. */
    static void tick(final ServerLevel level, final ArenaDefinition arena, final List<ServerPlayer> players)
    {
        if (!arena.id().equals(timedArena))
        {
            // Another arena's crate cannot stay; a crate put before the clock first ran (dev command, tests) can
            if (timedArena != null)
            {
                clear();
            }
            timedArena = arena.id();
            untilNext = periodTicks();
        }
        if (dropsIn(arena) && --untilNext <= 0)
        {
            untilNext = periodTicks();
            launch(level, arena);
        }
        tickDrop(level, players);
        tickOpenings(level.getGameTime());
    }

    // ---------------------------------------------------------------------------------------------------------------
    // The airdrop

    /**
     * Starts an airdrop at one of the arena's zones, drawn at random.
     *
     * @return the zone, null in a closed arena or one without a zone
     */
    @Nullable
    public static BlockPos launch(final ServerLevel level, final ArenaDefinition arena)
    {
        if (!dropsIn(arena))
        {
            return null;
        }
        final BlockPos zone = arena.dropZones().get(level.random.nextInt(arena.dropZones().size()));
        return launch(level, arena, zone) ? zone : null;
    }

    /**
     * Starts an airdrop at this zone: the arena is told, the light rises; the last crate, unopened, stays until this
     * one lands.
     *
     * @return false in a closed arena
     */
    public static boolean launch(final ServerLevel level, final ArenaDefinition arena, final BlockPos zone)
    {
        if (arena.kind() != ArenaDefinition.Kind.OUVERTE)
        {
            return false;
        }
        keepAsPrevious();
        drop = new Drop(arena.id(), zone.immutable(), BEAM_TICKS);
        PacketDistributor.sendToPlayersInDimension(level, ArenaEventPayload.airdrop());
        InterregneMod.LOGGER.info("Arène {} : largage annoncé en {}", arena.id(), zone.toShortString());
        return true;
    }

    private static void tickDrop(final ServerLevel level, final List<ServerPlayer> players)
    {
        if (previous != null && previous.isRemoved())
        {
            forgetCrate(previous);
        }
        final Drop current = drop;
        if (current == null)
        {
            return;
        }
        if (current.beam > 0)
        {
            current.beam--;
            if (current.beam % 5 == 0)
            {
                beam(level, current.zone);
            }
            if (current.beam == 0)
            {
                current.crate = spawn(level, current.zone);
                if (current.crate == null)
                {
                    InterregneMod.LOGGER.info("Arène {} : zone de largage {} non chargée, coffre perdu", current.arena, current.zone.toShortString());
                    drop = null;
                }
            }
            return;
        }
        if (current.crate == null || current.crate.isRemoved())
        {
            // Opened, or gone with its chunk: either way there is nothing left to watch
            forgetCrate(current.crate);
            drop = null;
        }
    }

    /** The column of light, seen from the whole arena (a forced particle reaches far). */
    private static void beam(final ServerLevel level, final BlockPos zone)
    {
        for (final ServerPlayer player : level.players())
        {
            for (int y = 0; y < BEAM_HEIGHT; y += 2)
            {
                level.sendParticles(player, ParticleTypes.END_ROD, true, zone.getX() + 0.5, zone.getY() + y, zone.getZ() + 0.5, 1, 0.05, 0.5, 0.05, 0);
            }
        }
    }

    /** The crate, high above its zone; null when the zone's entities are not loaded (never loaded for it). */
    @Nullable
    private static ArenaCrateEntity spawn(final ServerLevel level, final BlockPos zone)
    {
        if (!level.areEntitiesLoaded(net.minecraft.world.level.ChunkPos.asLong(zone)))
        {
            return null;
        }
        final ArenaCrateEntity crate = new ArenaCrateEntity(ArenaAirdropParts.CRATE.get(), level);
        final int y = Math.min(zone.getY() + FALL_HEIGHT, level.getMaxBuildHeight() - 2);
        crate.moveTo(zone.getX() + 0.5, y, zone.getZ() + 0.5, level.random.nextFloat() * 360, 0);
        if (!level.addFreshEntity(crate))
        {
            return null;
        }
        level.playSound(null, crate.getX(), crate.getY(), crate.getZ(), ArenaSounds.AIRDROP_FALL, SoundSource.NEUTRAL, 4.0F, 1.0F);
        return crate;
    }

    /**
     * A crate put directly, without the light (the dev command « ici », the GameTests). The last one goes.
     *
     * @param landed already on the ground, openable at once
     */
    @Nullable
    public static ArenaCrateEntity place(final ServerLevel level, final ArenaDefinition arena, final BlockPos at, final boolean landed)
    {
        removeCrate();
        final ArenaCrateEntity crate = new ArenaCrateEntity(ArenaAirdropParts.CRATE.get(), level);
        crate.moveTo(at.getX() + 0.5, at.getY(), at.getZ() + 0.5, 0, 0);
        crate.setLanded(landed);
        if (!level.addFreshEntity(crate))
        {
            return null;
        }
        final Drop placed = new Drop(arena.id(), at.immutable(), 0);
        placed.crate = crate;
        drop = placed;
        return crate;
    }

    /** The crate reached the ground: the last one, still unopened, goes now. */
    public static void onLanded(final ArenaCrateEntity crate)
    {
        crate.level().playSound(null, crate.getX(), crate.getY(), crate.getZ(), ArenaSounds.AIRDROP_FALL, SoundSource.NEUTRAL, 2.0F, 0.6F);
        final Drop current = drop;
        if (current != null && current.crate == crate)
        {
            removePrevious();
        }
    }

    // ---------------------------------------------------------------------------------------------------------------
    // Opening

    /** A right click on a crate: the opening starts, or goes on when it is already this crate's. */
    public static void startOpening(final ServerPlayer player, final ArenaCrateEntity crate)
    {
        final long now = player.serverLevel().getGameTime();
        final Opening current = OPENINGS.get(player.getUUID());
        if (current != null && current.crate() == crate)
        {
            OPENINGS.put(player.getUUID(), new Opening(crate, current.start(), now));
            return;
        }
        if (!crate.landed() || crate.isRemoved() || !ArenaSessions.inGame(player) || ArenaDeath.isDead(player) || !inReach(player, crate))
        {
            return;
        }
        OPENINGS.put(player.getUUID(), new Opening(crate, now, now));
        player.displayClientMessage(Component.translatable("interregne.arena.airdrop.opening"), true);
    }

    /** A hold packet: the use key is still down on this crate. Nothing when the player opens no such crate. */
    public static void hold(final ServerPlayer player, final int crateId)
    {
        final Opening current = OPENINGS.get(player.getUUID());
        if (current != null && current.crate().getId() == crateId)
        {
            OPENINGS.put(player.getUUID(), new Opening(current.crate(), current.start(), player.serverLevel().getGameTime()));
        }
    }

    @Nullable
    public static Opening opening(final ServerPlayer player)
    {
        return OPENINGS.get(player.getUUID());
    }

    /**
     * Stops a player's opening, said on their screen.
     *
     * @param why for the log of the tests and of a test with two accounts
     */
    public static void interrupt(final ServerPlayer player, final String why)
    {
        if (OPENINGS.remove(player.getUUID()) != null)
        {
            InterregneMod.LOGGER.debug("Arène : ouverture du coffre interrompue pour {} ({})", player.getGameProfile().getName(), why);
            player.displayClientMessage(Component.translatable("interregne.arena.airdrop.interrupted"), true);
        }
    }

    /** A death or an exit: the opening is dropped without a word. */
    static void forget(final ServerPlayer player)
    {
        OPENINGS.remove(player.getUUID());
    }

    private static void tickOpenings(final long now)
    {
        for (final Map.Entry<UUID, Opening> entry : OPENINGS.entrySet())
        {
            final Opening opening = entry.getValue();
            final ServerPlayer player = opening.crate().level().getServer() == null ? null
              : opening.crate().level().getServer().getPlayerList().getPlayer(entry.getKey());
            if (player == null || opening.crate().isRemoved() || !ArenaSessions.inGame(player) || ArenaDeath.isDead(player))
            {
                OPENINGS.remove(entry.getKey());
                continue;
            }
            if (now - opening.lastHold() > HOLD_TIMEOUT_TICKS)
            {
                interrupt(player, "touche relâchée");
                continue;
            }
            if (!inReach(player, opening.crate()))
            {
                interrupt(player, "trop loin");
                continue;
            }
            final long held = now - opening.start();
            if (held >= OPEN_TICKS)
            {
                open(player, opening.crate());
            }
            else if (held > 0 && held % 20 == 0)
            {
                player.displayClientMessage(Component.translatable("interregne.arena.airdrop.opening")
                  .append(" " + (OPEN_TICKS - held + 19) / 20 + " s"), true);
            }
        }
    }

    private static boolean inReach(final ServerPlayer player, final ArenaCrateEntity crate)
    {
        return player.level() == crate.level() && crate.getBoundingBox().distanceToSqr(player.position()) <= REACH * REACH;
    }

    /** Held long enough: the rare item, the crate gone, everyone else's opening of it stopped. */
    private static void open(final ServerPlayer player, final ArenaCrateEntity crate)
    {
        OPENINGS.values().removeIf(opening -> opening.crate() == crate);
        final ItemStack reward = rewards.apply(player.getRandom());
        crate.level().playSound(null, crate.getX(), crate.getY(), crate.getZ(), ArenaSounds.AIRDROP_OPEN, SoundSource.NEUTRAL, 1.5F, 1.0F);
        forgetCrate(crate);
        crate.discard();
        if (reward.isEmpty())
        {
            InterregneMod.LOGGER.warn("Arène : coffre de largage ouvert par {} sans objet rare enregistré", player.getGameProfile().getName());
            return;
        }
        final Component name = reward.getHoverName();
        if (!player.getInventory().add(reward))
        {
            player.drop(reward, false);
        }
        player.displayClientMessage(Component.translatable("interregne.arena.airdrop.found", name), true);
        InterregneMod.LOGGER.info("Arène : {} ouvre un coffre de largage : {}", player.getGameProfile().getName(), name.getString());
    }

    // ---------------------------------------------------------------------------------------------------------------
    // State

    @Nullable
    public static ArenaCrateEntity crate()
    {
        final Drop current = drop;
        return current == null ? null : current.crate;
    }

    /** The last airdrop's crate still waiting for the next one to land, null without one. */
    @Nullable
    public static ArenaCrateEntity previousCrate()
    {
        return previous;
    }

    /** The zone of the airdrop under way, null without one. */
    @Nullable
    public static BlockPos zone()
    {
        final Drop current = drop;
        return current == null ? null : current.zone;
    }

    private static void forgetCrate(@Nullable final ArenaCrateEntity crate)
    {
        if (crate != null)
        {
            OPENINGS.values().removeIf(opening -> opening.crate() == crate);
        }
        final Drop current = drop;
        if (current != null && current.crate == crate)
        {
            drop = null;
        }
        if (crate != null && previous == crate)
        {
            previous = null;
        }
    }

    /** A new airdrop starts: the crate under way, if any, becomes the one waiting; an older one waiting goes. */
    private static void keepAsPrevious()
    {
        final Drop current = drop;
        drop = null;
        if (current == null || current.crate == null || current.crate.isRemoved())
        {
            return;
        }
        removePrevious();
        previous = current.crate;
    }

    private static void removePrevious()
    {
        final ArenaCrateEntity old = previous;
        previous = null;
        if (old != null)
        {
            OPENINGS.values().removeIf(opening -> opening.crate() == old);
            old.discard();
        }
    }

    private static void removeCrate()
    {
        final Drop current = drop;
        drop = null;
        OPENINGS.clear();
        if (current != null && current.crate != null)
        {
            current.crate.discard();
        }
        removePrevious();
    }

    /** No airdrop, no opening, no clock (closing, server stop, the GameTests). */
    public static void clear()
    {
        removeCrate();
        untilNext = -1;
        timedArena = null;
    }

    /** For the GameTests: what a crate holds, null for the real rare items. */
    public static void overrideRewardsForTest(@Nullable final Function<RandomSource, ItemStack> draw)
    {
        rewards = draw == null ? ArenaRewards::draw : draw;
    }
}
