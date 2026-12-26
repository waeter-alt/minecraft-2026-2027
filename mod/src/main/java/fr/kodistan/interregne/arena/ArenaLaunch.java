package fr.kodistan.interregne.arena;

import com.mojang.brigadier.arguments.IntegerArgumentType;
import com.mojang.brigadier.context.CommandContext;
import fr.kodistan.interregne.Config;
import fr.kodistan.interregne.InterregneMod;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.commands.Commands;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.tags.DamageTypeTags;
import net.minecraft.util.Mth;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.Vec3;
import net.minecraft.world.phys.shapes.VoxelShape;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.event.entity.living.LivingFallEvent;
import org.jetbrains.annotations.Nullable;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;

/**
 * Launchpads and drops (mod/docs/arenes-gameplay.md, 3.3): a player who stands on a pad of the open arena (the pad
 * of a safe zone, or an entry of {@code tremplins}) is thrown along the {@link LaunchArc} that takes them to its
 * landing point; a drop only lets them fall. Either way they are in flight until they first touch the ground or
 * water, or {@code launchFallImmunitySeconds}: no fall damage meanwhile. A hit taken in flight does not end it (one may
 * shoot someone down mid-air, they do not die of the fall after), the void stays deadly.
 * <p>
 * {@code /arene dev tremplin <n>} throws the player from pad {@code n} (the zones' pads first, in the file's order,
 * then the {@code tremplins}) and logs the start, the aim and the first landing, to measure the arc in a real client.
 */
public final class ArenaLaunch
{
    public static final SoundEvent SOUND = ArenaSounds.of("arene.tremplin");
    /** A pad does not throw the same player again before this. */
    public static final int PAD_COOLDOWN_TICKS = 20;
    /** A landing is only taken once the player has been off the ground; this long at least after the start. */
    private static final int LANDING_MIN_TICKS = 3;

    /**
     * A pad of the open arena.
     *
     * @param zone the safe zone it leads out of, null for one of the {@code tremplins}
     */
    public record Pad(BlockPos pos, ArenaLayout.Exit type, BlockPos landing, double apex, @Nullable ArenaLayout.SafeZone zone)
    {
    }

    /** A player in flight from a pad or a drop. */
    private static final class Flight
    {
        final int start;
        final Vec3 from;
        final Vec3 aim;
        /** The pad's number for {@code /arene dev tremplin}, -1 otherwise: only those are logged at the landing. */
        final int devIndex;
        boolean airborne;
        int lastTrail;

        Flight(final int start, final Vec3 from, final Vec3 aim, final int devIndex)
        {
            this.start = start;
            this.from = from;
            this.aim = aim;
            this.devIndex = devIndex;
        }
    }

    private static final Map<UUID, Flight> FLIGHTS = new ConcurrentHashMap<>();
    private static final Map<UUID, Integer> LAST_LAUNCH = new ConcurrentHashMap<>();

    private ArenaLaunch()
    {
    }

    /** From {@link ArenaSafeZoneParts}: the timer, the fall guard, the hooks and {@code /arene dev tremplin}. */
    static void register()
    {
        ArenaRuntime.addTimer(ArenaLaunch::tick);
        ArenaRuntime.addCloseHook((level, arena) -> {
            FLIGHTS.clear();
            LAST_LAUNCH.clear();
        });
        NeoForge.EVENT_BUS.addListener(LivingFallEvent.class, ArenaLaunch::onFall);
        ArenaDamageRules.addCancel((victim, source) -> source.is(DamageTypeTags.IS_FALL) && FLIGHTS.containsKey(victim.getUUID()));
        ArenaSessions.addDeathHook(ArenaLaunch::forget);
        ArenaSessions.addExitHook(ArenaLaunch::forget);
        ArenaCommands.addDev("tremplin", () -> Commands.literal("tremplin")
          .then(Commands.argument("n", IntegerArgumentType.integer(0)).executes(ArenaLaunch::devLaunch)));
    }

    private static void forget(final ServerPlayer player)
    {
        FLIGHTS.remove(player.getUUID());
        LAST_LAUNCH.remove(player.getUUID());
    }

    /** Every pad of a layout: the safe zones' first, in the file's order, then the {@code tremplins}. */
    public static List<Pad> pads(final ArenaLayout layout)
    {
        final List<Pad> pads = new ArrayList<>();
        for (final ArenaLayout.SafeZone zone : layout.safeZones())
        {
            pads.add(new Pad(zone.pad(), zone.type(), zone.landing(), zone.apex(), zone));
        }
        for (final ArenaLayout.Launchpad pad : layout.launchpads())
        {
            pads.add(new Pad(pad.pos(), pad.type(), pad.landing(), pad.apex(), null));
        }
        return pads;
    }

    /** Where the feet stand on a pad: on top of its block, or at its bottom when it is air (a drop's trapdoor). */
    public static Vec3 standOn(final ServerLevel level, final BlockPos pad)
    {
        final BlockState state = level.getBlockState(pad);
        final VoxelShape shape = state.getCollisionShape(level, pad);
        final double top = shape.isEmpty() ? 0 : shape.max(Direction.Axis.Y);
        return new Vec3(pad.getX() + 0.5, pad.getY() + top, pad.getZ() + 0.5);
    }

    /** The feet's aim at a landing block position: its centre, at its bottom. */
    public static Vec3 aim(final BlockPos landing)
    {
        return Vec3.atBottomCenterOf(landing);
    }

    /**
     * The block whose friction slows the first tick of a jump from {@code from}: as
     * {@code Entity.getBlockPosBelowThatAffectsMyMovement()} has it ({@code getOnPos(0.500001F)}), half a block under
     * the feet. On a pad of 3/16 that is the block beneath the pad, not the pad.
     */
    public static BlockPos movementBlock(final Vec3 from)
    {
        return BlockPos.containing(from.x, from.y - 0.500001, from.z);
    }

    /** The friction of {@link #movementBlock}, read from the level (ice, slime... change the jump's length). */
    public static double friction(final ServerLevel level, final Vec3 from)
    {
        final BlockPos below = movementBlock(from);
        return level.getBlockState(below).getFriction(level, below, null);
    }

    /** The arc from {@code from} to the landing, with the friction of the block under the start. */
    public static LaunchArc.Solution arc(final ServerLevel level, final Vec3 from, final BlockPos landing, final double apex)
    {
        final Vec3 to = aim(landing);
        return LaunchArc.solve(from.x, from.y, from.z, to.x, to.y, to.z, apex, friction(level, from));
    }

    /** Whether the player is in flight from a pad or a drop (no fall damage). */
    public static boolean inFlight(final ServerPlayer player)
    {
        return FLIGHTS.containsKey(player.getUUID());
    }

    /**
     * Throws the player from where they stand towards a landing (an arc), or lets them drop: either way in flight
     * from now on.
     */
    public static void launch(final ServerPlayer player, final ArenaLayout.Exit type, final BlockPos landing, final double apex, final int devIndex)
    {
        final ServerLevel level = player.serverLevel();
        final Vec3 from = player.position();
        final int now = player.server.getTickCount();
        FLIGHTS.put(player.getUUID(), new Flight(now, from, aim(landing), devIndex));
        LAST_LAUNCH.put(player.getUUID(), now);
        player.fallDistance = 0;
        if (type == ArenaLayout.Exit.ARC)
        {
            final LaunchArc.Solution arc = arc(level, from, landing, apex);
            player.setDeltaMovement(arc.vx(), arc.vy(), arc.vz());
            player.hurtMarked = true;
            if (arc.capped())
            {
                InterregneMod.LOGGER.warn("Arène : tremplin {} vers {} trop loin, vitesse plafonnée à {} : l'atterrissage sera court",
                  BlockPos.containing(from).toShortString(), landing.toShortString(), LaunchArc.MAX_SPEED);
            }
            if (devIndex >= 0)
            {
                InterregneMod.LOGGER.info("[Tremplin] n°{} : départ {}, visé {}, vitesse {} {} {}, {} ticks prévus, apogée Y{}", devIndex, format(from),
                  format(aim(landing)), round(arc.vx()), round(arc.vy()), round(arc.vz()), round(arc.ticks()), round(arc.peakY()));
            }
            level.sendParticles(ParticleTypes.CLOUD, from.x, from.y + 0.1, from.z, 14, 0.4, 0.05, 0.4, 0.08);
            level.sendParticles(ParticleTypes.FIREWORK, from.x, from.y + 0.3, from.z, 10, 0.3, 0.2, 0.3, 0.12);
            level.playSound(null, from.x, from.y, from.z, SOUND, SoundSource.PLAYERS, 1, 1);
        }
        else if (devIndex >= 0)
        {
            InterregneMod.LOGGER.info("[Tremplin] n°{} (chute) : départ {}, visé {}", devIndex, format(from), format(aim(landing)));
        }
    }

    /** Puts the player on the pad, facing its landing, then throws them (a safe zone's throw-out, the dev command). */
    public static void launchFrom(final ServerPlayer player, final Pad pad, final int devIndex)
    {
        final ServerLevel level = player.serverLevel();
        final Vec3 at = standOn(level, pad.pos());
        final Vec3 aim = aim(pad.landing());
        final float yaw = (float) (Mth.atan2(aim.z - at.z, aim.x - at.x) * Mth.RAD_TO_DEG) - 90;
        player.teleportTo(level, at.x, at.y, at.z, yaw, 0);
        launch(player, pad.type(), pad.landing(), pad.apex(), devIndex);
    }

    /** The way out of a safe zone taken without its pad (a drop, a step off the edge): no fall damage until the landing. */
    public static void cushion(final ServerPlayer player)
    {
        if (!FLIGHTS.containsKey(player.getUUID()))
        {
            FLIGHTS.put(player.getUUID(), new Flight(player.server.getTickCount(), player.position(), player.position(), -1));
            player.fallDistance = 0;
        }
    }

    private static void onFall(final LivingFallEvent event)
    {
        if (event.getEntity() instanceof ServerPlayer player && FLIGHTS.containsKey(player.getUUID()))
        {
            event.setCanceled(true);
        }
    }

    private static void tick(final ServerLevel level, final ArenaDefinition arena, final List<ServerPlayer> players)
    {
        final int now = level.getServer().getTickCount();
        final List<Pad> pads = pads(ArenaLayouts.get(arena));
        final int immunity = Config.ARENA_LAUNCH_FALL_IMMUNITY_SECONDS.get() * 20;
        for (final ServerPlayer player : players)
        {
            if (ArenaDeath.isDead(player) || player.level() != level)
            {
                continue;
            }
            final Flight flight = FLIGHTS.get(player.getUUID());
            if (flight != null)
            {
                ArenaIncognito.quietly(player, () -> follow(level, player, flight, now, immunity));
            }
            final Integer last = LAST_LAUNCH.get(player.getUUID());
            if (last != null && now - last < PAD_COOLDOWN_TICKS)
            {
                continue;
            }
            for (final Pad pad : pads)
            {
                if (onPad(level, player, pad))
                {
                    ArenaIncognito.quietly(player, () -> launch(player, pad.type(), pad.landing(), pad.apex(), -1));
                    break;
                }
            }
        }
    }

    /** A flight going on: its trail, then its landing (logged for the dev command) or its end of time. */
    private static void follow(final ServerLevel level, final ServerPlayer player, final Flight flight, final int now, final int immunity)
    {
        final boolean grounded = grounded(level, player);
        if (!grounded)
        {
            flight.airborne = true;
            if (now - flight.lastTrail >= 2)
            {
                flight.lastTrail = now;
                level.sendParticles(ParticleTypes.FIREWORK, player.getX(), player.getY() + 0.4, player.getZ(), 1, 0.1, 0.1, 0.1, 0.01);
            }
        }
        if (flight.airborne && grounded && now - flight.start >= LANDING_MIN_TICKS)
        {
            FLIGHTS.remove(player.getUUID());
            player.fallDistance = 0;
            level.sendParticles(ParticleTypes.POOF, player.getX(), player.getY() + 0.1, player.getZ(), 10, 0.4, 0.05, 0.4, 0.03);
            level.playSound(null, player.getX(), player.getY(), player.getZ(), SoundEvents.SLIME_BLOCK_FALL, SoundSource.PLAYERS, 0.7F, 1.2F);
            if (flight.devIndex >= 0)
            {
                final Vec3 at = player.position();
                final double miss = Math.sqrt(Math.pow(at.x - flight.aim.x, 2) + Math.pow(at.z - flight.aim.z, 2));
                InterregneMod.LOGGER.info("[Tremplin] n°{} : atterri {} après {} ticks, visé {}, écart horizontal {} bloc(s), vertical {}", flight.devIndex,
                  format(at), now - flight.start, format(flight.aim), round(miss), round(at.y - flight.aim.y));
            }
        }
        else if (now - flight.start > immunity)
        {
            FLIGHTS.remove(player.getUUID());
            if (flight.devIndex >= 0)
            {
                InterregneMod.LOGGER.info("[Tremplin] n°{} : pas d'atterrissage vu en {} ticks, dernier point {}", flight.devIndex, immunity,
                  format(player.position()));
            }
        }
    }

    /** On the ground or in water, from the block under the feet: the server only knows onGround() from the client. */
    private static boolean grounded(final ServerLevel level, final ServerPlayer player)
    {
        if (player.isInWater())
        {
            return true;
        }
        final BlockPos under = BlockPos.containing(player.getX(), player.getY() - 0.05, player.getZ());
        return !level.getBlockState(under).getCollisionShape(level, under).isEmpty();
    }

    /** Standing on an arc's pad (a block is there), or falling through a drop's opening. */
    private static boolean onPad(final ServerLevel level, final ServerPlayer player, final Pad pad)
    {
        final BlockPos feet = player.blockPosition();
        if (pad.type() == ArenaLayout.Exit.DROP)
        {
            return feet.equals(pad.pos());
        }
        if (level.getBlockState(pad.pos()).getCollisionShape(level, pad.pos()).isEmpty())
        {
            return false;
        }
        final Vec3 top = standOn(level, pad.pos());
        return Math.abs(player.getX() - top.x) <= 0.8 && Math.abs(player.getZ() - top.z) <= 0.8 && player.getY() >= top.y - 0.01
          && player.getY() <= top.y + 0.3;
    }

    private static int devLaunch(final CommandContext<CommandSourceStack> context)
    {
        final ServerPlayer player = ArenaCommands.devPlayer(context);
        if (player == null)
        {
            return 0;
        }
        final String arenaId = ArenaSessions.arenaOf(player);
        final ArenaDefinition arena = arenaId == null ? null : Arenas.get(arenaId);
        if (arena == null || !arena.id().equals(ArenaRuntime.open()))
        {
            context.getSource().sendFailure(Component.translatable("interregne.arena.dev.no_arena"));
            return 0;
        }
        final List<Pad> pads = pads(ArenaLayouts.get(arena));
        final int n = IntegerArgumentType.getInteger(context, "n");
        if (n >= pads.size())
        {
            context.getSource().sendFailure(Component.translatable("interregne.arena.dev.unknown", "0-" + (pads.size() - 1)));
            return 0;
        }
        final Pad pad = pads.get(n);
        ArenaCommands.devLog(context.getSource(), "tremplin " + n + " (" + pad.pos().toShortString() + " vers " + pad.landing().toShortString() + ")");
        if (pad.zone() != null)
        {
            // As if they had appeared there: otherwise the zone would take them for an intruder before they leave
            ArenaSafeZones.allow(player, pad.zone());
        }
        launchFrom(player, pad, n);
        context.getSource().sendSuccess(() -> Component.translatable("interregne.arena.dev.launch", n), false);
        return 1;
    }

    private static String format(final Vec3 at)
    {
        return String.format(Locale.ROOT, "%.2f %.2f %.2f", at.x, at.y, at.z);
    }

    private static String round(final double value)
    {
        return String.format(Locale.ROOT, "%.3f", value);
    }
}
