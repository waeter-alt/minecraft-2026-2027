package fr.kodistan.interregne.arena;

import fr.kodistan.interregne.Config;
import fr.kodistan.interregne.InterregneMod;
import fr.kodistan.interregne.arena.entity.ArenaCrateEntity;
import fr.kodistan.interregne.arena.gimmick.ArenaEvents;
import fr.kodistan.interregne.network.ArenaCrateOpenedPayload;
import fr.kodistan.interregne.network.ArenaEventPayload;
import fr.kodistan.interregne.network.ArenaFxPayload;
import net.minecraft.core.BlockPos;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundSource;
import net.minecraft.util.RandomSource;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.network.PacketDistributor;
import org.jetbrains.annotations.Nullable;

import java.util.ArrayList;
import java.util.List;
import java.util.function.Function;

/**
 * Airdrops of the arenas (mod/docs/mode-pvp.md, 5.7; docs/oneshot/mode-pvp-conception.md, 10). Every
 * {@code arena.airdropMinutes} of play (the clock stands still while nobody plays in the arena), the arena is told and
 * one of the file's {@code zonesLargage} is marked for 10 s: in an open arena by a column of light and a magenta plume,
 * then a crate comes down there; in a closed one (retours 3) the chest is there at once, under the floor that cracks,
 * and rises out of it when the 10 s are over. A right click within 3 blocks opens it and gives its rare item ({@link ArenaRewards}) at once; the player's screen then plays a
 * one-second reveal (Duncan, 2026-12-12; it was 3 s of held right click before).
 * <p>
 * Everything is in memory: one airdrop at a time; an unopened crate stays until the next one lands (it can still be
 * opened under the next one's light), the closing takes all away, and a crate whose chunk unloaded is forgotten (never
 * loaded back).
 */
public final class ArenaAirdrops
{
    /** The column of light before the crate appears, or the time a chest stays under the floor. */
    public static final int BEAM_TICKS = 200;
    /** The {@link ArenaFxPayload} that marks the zone of a crate to come: the client raises the plume there. */
    public static final String FX_CHANNEL = "largage";
    public static final String FX_ANNOUNCE = "annonce";
    public static final double REACH = 3;
    /** Where the crate appears, above its zone. */
    static final int FALL_HEIGHT = 28;
    private static final int BEAM_HEIGHT = 40;

    /** An opened crate is still told this long, for the screens to say it. */
    public static final int OPENED_TICKS = 60;

    /** Where a crate stands. */
    public enum Stage
    {
        ANNOUNCED,
        LANDED,
        OPENED
    }

    /**
     * A crate as the players are told of it.
     *
     * @param at the game time it entered its stage, or lands at while it is announced
     */
    public record Crate(BlockPos pos, long at, Stage stage)
    {
    }

    /** An airdrop under way, in one arena. */
    private static final class Drop
    {
        final String arena;
        final BlockPos zone;
        /** Ticks of light left before the crate; 0 once it is there. */
        int beam;
        @Nullable
        ArenaCrateEntity crate;
        /** The game time it can be opened at: what is expected until it lands, then when it did. */
        long at;

        Drop(final String arena, final BlockPos zone, final int beam)
        {
            this.arena = arena;
            this.zone = zone;
            this.beam = beam;
        }
    }

    @Nullable
    private static Drop drop;
    /** The last airdrop's crate, unopened, waiting for the next one to land. */
    @Nullable
    private static ArenaCrateEntity previous;
    private static long previousAt;
    /** The last crate opened, told for {@link #OPENED_TICKS}. */
    @Nullable
    private static Crate opened;
    /** Something the players' screens show has changed since the last tick. */
    private static boolean changed;
    /** Ticks of play left before the next airdrop; negative until the open arena sets it. */
    private static int untilNext = -1;
    @Nullable
    private static String timedArena;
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
        return !arena.dropZones().isEmpty();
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

    /** Every tick while someone plays in the open arena (ArenaRuntime): the clock and the light. */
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
        if (changed)
        {
            changed = false;
            ArenaEvents.pushAll(level.getServer(), arena.id());
        }
    }

    // ---------------------------------------------------------------------------------------------------------------
    // The airdrop

    /**
     * Starts an airdrop at one of the arena's zones, drawn at random.
     *
     * @return the zone, null in an arena without a zone or when the chest could not be put there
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
     * Starts an airdrop at this zone: the arena is told; the light and the smoke rise (open arena) or the floor cracks
     * over the chest (closed one). The last crate, unopened, stays until this one lands.
     *
     * @return false when a closed arena's zone is not loaded: nothing started
     */
    public static boolean launch(final ServerLevel level, final ArenaDefinition arena, final BlockPos zone)
    {
        final boolean sky = arena.kind() == ArenaDefinition.Kind.OUVERTE;
        ArenaCrateEntity chest = null;
        if (!sky)
        {
            chest = bury(level, zone);
            if (chest == null)
            {
                InterregneMod.LOGGER.info("Arène {} : zone de largage {} non chargée, pas de coffre", arena.id(), zone.toShortString());
                return false;
            }
        }
        keepAsPrevious();
        drop = new Drop(arena.id(), zone.immutable(), sky ? BEAM_TICKS : 0);
        drop.crate = chest;
        drop.at = expected(level, drop);
        changed = true;
        if (sky)
        {
            PacketDistributor.sendToPlayersInDimension(level,
              ArenaFxPayload.at(FX_CHANNEL, FX_ANNOUNCE, Vec3.atBottomCenterOf(zone), ArenaCrateEntity.PLUME_COLOR, BEAM_TICKS, 1F));
        }
        else
        {
            level.playSound(null, chest.getX(), chest.getY(), chest.getZ(), ArenaSounds.CHEST_CRACK, SoundSource.NEUTRAL, 4.0F, 1.0F);
        }
        PacketDistributor.sendToPlayersInDimension(level, ArenaEventPayload.airdrop(!sky));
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
            current.at = expected(level, current);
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
            changed = true;
        }
        else if (!current.crate.landed())
        {
            current.at = expected(level, current);
        }
    }

    /**
     * When the crate of this airdrop lands. Counted again each tick: the light stands still while nobody plays, and a
     * crate whose chunk does not tick does not move.
     */
    private static long expected(final ServerLevel level, final Drop of)
    {
        final long now = level.getGameTime();
        if (of.crate == null)
        {
            return now + of.beam + fallTicks(fallFrom(level, of.zone) - of.zone.getY());
        }
        return of.crate.fromGround() ? now + BEAM_TICKS + ArenaCrateEntity.RISE_TICKS - of.crate.tickCount
          : now + fallTicks(of.crate.getY() - of.zone.getY());
    }

    /** Ticks to come down from this height; the crate touches the ground in the tick that would take it under. */
    static int fallTicks(final double height)
    {
        return (int) Math.floor(Math.max(0, height) / ArenaCrateEntity.FALL_SPEED) + 1;
    }

    private static int fallFrom(final ServerLevel level, final BlockPos zone)
    {
        return Math.min(zone.getY() + FALL_HEIGHT, level.getMaxBuildHeight() - 2);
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
        if (!level.areEntitiesLoaded(ChunkPos.asLong(zone)))
        {
            return null;
        }
        final ArenaCrateEntity crate = new ArenaCrateEntity(ArenaAirdropParts.CRATE.get(), level);
        crate.moveTo(zone.getX() + 0.5, fallFrom(level, zone), zone.getZ() + 0.5, level.random.nextFloat() * 360, 0);
        if (!level.addFreshEntity(crate))
        {
            return null;
        }
        level.playSound(null, crate.getX(), crate.getY(), crate.getZ(), ArenaSounds.AIRDROP_FALL, SoundSource.NEUTRAL, 4.0F, 1.0F);
        return crate;
    }

    /** The chest of a closed arena, under the floor of its zone; null when the zone's entities are not loaded. */
    @Nullable
    private static ArenaCrateEntity bury(final ServerLevel level, final BlockPos zone)
    {
        if (!level.areEntitiesLoaded(ChunkPos.asLong(zone)))
        {
            return null;
        }
        final ArenaCrateEntity chest = new ArenaCrateEntity(ArenaAirdropParts.CRATE.get(), level);
        chest.moveTo(zone.getX() + 0.5, zone.getY(), zone.getZ() + 0.5, level.random.nextFloat() * 360, 0);
        chest.bury();
        return level.addFreshEntity(chest) ? chest : null;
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
        placed.at = landed ? level.getGameTime() : expected(level, placed);
        drop = placed;
        changed = true;
        return crate;
    }

    /** The crate reached the ground, or the chest is out of it: the last one, still unopened, goes now. */
    public static void onLanded(final ArenaCrateEntity crate)
    {
        // A chest of the ground had its own sound on the way up
        if (!crate.fromGround())
        {
            crate.level().playSound(null, crate.getX(), crate.getY(), crate.getZ(), ArenaSounds.AIRDROP_FALL, SoundSource.NEUTRAL, 2.0F, 0.6F);
        }
        final Drop current = drop;
        if (current != null && current.crate == crate)
        {
            current.at = crate.level().getGameTime();
            removePrevious();
        }
        changed = true;
    }

    // ---------------------------------------------------------------------------------------------------------------
    // Opening

    /**
     * A right click on a crate: it opens at once. The item is the player's from this click; the one-second reveal then
     * played on their screen ({@link AirdropReveal}) is only for the look, a blow during it changes nothing.
     *
     * @return whether it opened (landed, still there, the player in game, alive and in reach)
     */
    public static boolean open(final ServerPlayer player, final ArenaCrateEntity crate)
    {
        if (!crate.landed() || crate.isRemoved() || !ArenaSessions.inGame(player) || ArenaDeath.isDead(player) || !inReach(player, crate))
        {
            return false;
        }
        final ItemStack reward = rewards.apply(player.getRandom());
        crate.level().playSound(null, crate.getX(), crate.getY(), crate.getZ(), ArenaSounds.AIRDROP_OPEN, SoundSource.NEUTRAL, 1.5F, 1.0F);
        forgetCrate(crate);
        crate.discard();
        opened = new Crate(crate.blockPosition(), crate.level().getGameTime(), Stage.OPENED);
        changed = true;
        if (reward.isEmpty())
        {
            InterregneMod.LOGGER.warn("Arène : coffre de largage ouvert par {} sans objet rare enregistré", player.getGameProfile().getName());
            return true;
        }
        final List<ItemStack> decoys = new ArrayList<>();
        for (int i = 0; i < AirdropReveal.SPIN_ITEMS; i++)
        {
            decoys.add(rewards.apply(player.getRandom()));
        }
        // Sent before the inventory takes the stack: adding it empties it
        PacketDistributor.sendToPlayer(player, new ArenaCrateOpenedPayload(reward.copy(), decoys));
        final Component name = reward.getHoverName();
        if (!player.getInventory().add(reward))
        {
            player.drop(reward, false);
        }
        player.displayClientMessage(Component.translatable("interregne.arena.airdrop.found", name), true);
        InterregneMod.LOGGER.info("Arène : {} ouvre un coffre de largage : {}", player.getGameProfile().getName(), name.getString());
        return true;
    }

    private static boolean inReach(final ServerPlayer player, final ArenaCrateEntity crate)
    {
        return player.level() == crate.level() && crate.getBoundingBox().distanceToSqr(player.position()) <= REACH * REACH;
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

    /** The crates the players are told of at {@code now}, two at most: the one under way, the one before, one just opened. */
    public static List<Crate> crates(final long now)
    {
        final List<Crate> crates = new ArrayList<>();
        final Drop current = drop;
        if (current != null && (current.crate == null || !current.crate.isRemoved()))
        {
            crates.add(new Crate(current.zone, current.at, current.crate != null && current.crate.landed() ? Stage.LANDED : Stage.ANNOUNCED));
        }
        if (previous != null && !previous.isRemoved())
        {
            crates.add(new Crate(previous.blockPosition(), previousAt, previous.landed() ? Stage.LANDED : Stage.ANNOUNCED));
        }
        if (opened != null && now - opened.at() < OPENED_TICKS && crates.size() < 2)
        {
            crates.add(opened);
        }
        return crates;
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
        previousAt = current.at;
    }

    private static void removePrevious()
    {
        final ArenaCrateEntity old = previous;
        previous = null;
        if (old != null)
        {
            old.discard();
        }
    }

    private static void removeCrate()
    {
        final Drop current = drop;
        drop = null;
        if (current != null && current.crate != null)
        {
            current.crate.discard();
        }
        removePrevious();
    }

    /** No airdrop, no clock (closing, server stop, the GameTests). */
    public static void clear()
    {
        removeCrate();
        opened = null;
        untilNext = -1;
        timedArena = null;
    }

    /** For the GameTests: what a crate holds, null for the real rare items. */
    public static void overrideRewardsForTest(@Nullable final Function<RandomSource, ItemStack> draw)
    {
        rewards = draw == null ? ArenaRewards::draw : draw;
    }
}
