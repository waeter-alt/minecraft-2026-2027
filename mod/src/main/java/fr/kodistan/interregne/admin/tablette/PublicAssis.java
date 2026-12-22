package fr.kodistan.interregne.admin.tablette;

import fr.kodistan.interregne.admin.Admin;
import net.minecraft.core.BlockPos;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.Entity;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.event.entity.EntityMountEvent;
import net.neoforged.neoforge.event.entity.EntityTeleportEvent;
import net.neoforged.neoforge.event.entity.player.PlayerEvent;
import net.neoforged.neoforge.event.server.ServerStoppedEvent;
import net.neoforged.neoforge.event.tick.ServerTickEvent;

import java.util.ArrayList;
import java.util.Collection;
import java.util.HashSet;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;
import java.util.UUID;

/**
 * « Public assis »: every player who is not an operator is taken to a seat of the stands ({@link Estrade}) and cannot stand
 * up by himself until « Libérer le public ». While it lasts, a player who logs in or respawns is seated too. Kept in
 * memory only: a restart frees everyone.
 * <p>
 * The static methods are the API the inauguration builds on: {@link #seat}, {@link #release}, {@link #isSeated},
 * {@link #active}.
 */
public final class PublicAssis
{
    /** What a seating did. */
    public record Placement(int seated, int standing)
    {
    }

    private static boolean active;
    /** Seated by us and still on their seat (or about to be). */
    private static final Set<UUID> SEATED = new HashSet<>();
    /** Players to seat at the next tick: just logged in or respawned. */
    private static final Set<UUID> PENDING = new LinkedHashSet<>();

    private PublicAssis()
    {
    }

    static void register()
    {
        NeoForge.EVENT_BUS.addListener(EntityMountEvent.class, PublicAssis::onMount);
        NeoForge.EVENT_BUS.addListener(EntityTeleportEvent.EnderPearl.class, e -> {
            if (isSeated(e.getPlayer()))
            {
                e.setCanceled(true);
            }
        });
        NeoForge.EVENT_BUS.addListener(EntityTeleportEvent.ChorusFruit.class, e -> {
            if (e.getEntityLiving() instanceof ServerPlayer p && isSeated(p))
            {
                e.setCanceled(true);
            }
        });
        NeoForge.EVENT_BUS.addListener(PlayerEvent.PlayerLoggedInEvent.class, e -> later(e.getEntity().getUUID()));
        NeoForge.EVENT_BUS.addListener(PlayerEvent.PlayerRespawnEvent.class, e -> later(e.getEntity().getUUID()));
        NeoForge.EVENT_BUS.addListener(ServerTickEvent.Post.class, e -> tick(e.getServer()));
        NeoForge.EVENT_BUS.addListener(ServerStoppedEvent.class, e -> {
            active = false;
            SEATED.clear();
            PENDING.clear();
        });
    }

    // ---------------------------------------------------------------------------------------------------------------
    // API

    public static boolean active()
    {
        return active;
    }

    public static boolean isSeated(final Entity player)
    {
        return player.getVehicle() instanceof SiegeEstrade seat && seat.locked();
    }

    /** Players seated right now. */
    public static int seatedCount(final MinecraftServer server)
    {
        int count = 0;
        for (final ServerPlayer player : server.getPlayerList().getPlayers())
        {
            count += isSeated(player) ? 1 : 0;
        }
        return count;
    }

    /** Who « Public assis » takes: online, alive, not an operator, not a spectator. */
    public static List<ServerPlayer> audience(final MinecraftServer server)
    {
        final List<ServerPlayer> audience = new ArrayList<>();
        for (final ServerPlayer player : server.getPlayerList().getPlayers())
        {
            if (!Admin.isAdmin(player) && player.isAlive() && !player.isSpectator())
            {
                audience.add(player);
            }
        }
        return audience;
    }

    /**
     * Seats these players on the free seats, in order, and keeps them there. Players already seated by us keep their seat.
     */
    public static Placement seat(final ServerLevel level, final Collection<ServerPlayer> players, final List<Estrade.Seat> seats)
    {
        active = true;
        final Set<BlockPos> taken = new HashSet<>();
        for (final SiegeEstrade existing : level.getEntitiesOfClass(SiegeEstrade.class, seatsBox(seats)))
        {
            taken.add(existing.blockPosition());
        }
        int next = 0;
        int seated = 0;
        int standing = 0;
        for (final ServerPlayer player : players)
        {
            if (isSeated(player))
            {
                SEATED.add(player.getUUID());
                seated++;
                continue;
            }
            while (next < seats.size() && taken.contains(seats.get(next).pos()))
            {
                next++;
            }
            if (next >= seats.size())
            {
                standing++;
                continue;
            }
            final Estrade.Seat seat = seats.get(next++);
            if (sit(level, player, seat))
            {
                taken.add(seat.pos());
                seated++;
            }
            else
            {
                standing++;
            }
        }
        return new Placement(seated, standing);
    }

    /** Frees every seated player and ends « Public assis ». Returns how many stood up. */
    public static int release(final MinecraftServer server)
    {
        active = false;
        PENDING.clear();
        SEATED.clear();
        int freed = 0;
        for (final ServerPlayer player : server.getPlayerList().getPlayers())
        {
            if (player.getVehicle() instanceof SiegeEstrade seat)
            {
                seat.release();
                freed++;
            }
        }
        return freed;
    }

    /** « Public assis » from the tablet: the whole audience into the stands. Null when there are no stands. */
    public static String seatAudience(final MinecraftServer server)
    {
        final Estrade estrade = Estrade.get(server);
        if (!estrade.whole())
        {
            return null;
        }
        final ServerLevel level = server.getLevel(estrade.dimension());
        if (level == null)
        {
            return null;
        }
        final List<Estrade.Seat> seats = estrade.seats(level);
        if (seats.isEmpty())
        {
            return null;
        }
        final Placement placement = seat(level, audience(server), seats);
        return placement.seated() + (placement.seated() > 1 ? " joueurs assis" : " joueur assis") + " sur " + seats.size() + " sièges"
               + (placement.standing() > 0 ? " ; " + placement.standing() + " sans siège : agrandis l'estrade." : ".");
    }

    // ---------------------------------------------------------------------------------------------------------------

    private static boolean sit(final ServerLevel level, final ServerPlayer player, final Estrade.Seat seat)
    {
        if (player.isPassenger())
        {
            player.stopRiding();
        }
        final BlockPos pos = seat.pos();
        final float yaw = seat.front() == null ? player.getYRot() : seat.front().toYRot();
        player.teleportTo(level, pos.getX() + 0.5, pos.getY() + SiegeEstrade.SEAT_HEIGHT, pos.getZ() + 0.5, yaw, 0);
        final SiegeEstrade entity = SiegeEstrade.on(level, pos, seat.front());
        level.addFreshEntity(entity);
        if (!player.startRiding(entity, true))
        {
            entity.discard();
            return false;
        }
        SEATED.add(player.getUUID());
        return true;
    }

    private static net.minecraft.world.phys.AABB seatsBox(final List<Estrade.Seat> seats)
    {
        if (seats.isEmpty())
        {
            return new net.minecraft.world.phys.AABB(BlockPos.ZERO);
        }
        net.minecraft.world.phys.AABB box = new net.minecraft.world.phys.AABB(seats.getFirst().pos());
        for (final Estrade.Seat seat : seats)
        {
            box = box.minmax(new net.minecraft.world.phys.AABB(seat.pos()));
        }
        return box;
    }

    private static void later(final UUID player)
    {
        if (active)
        {
            PENDING.add(player);
        }
    }

    private static void tick(final MinecraftServer server)
    {
        if (!active || PENDING.isEmpty())
        {
            return;
        }
        final List<ServerPlayer> late = new ArrayList<>();
        for (final UUID id : PENDING)
        {
            final ServerPlayer player = server.getPlayerList().getPlayer(id);
            if (player != null && !Admin.isAdmin(player) && player.isAlive() && !player.isSpectator())
            {
                late.add(player);
            }
        }
        PENDING.clear();
        final Estrade estrade = Estrade.get(server);
        final ServerLevel level = estrade.whole() ? server.getLevel(estrade.dimension()) : null;
        if (level != null && !late.isEmpty())
        {
            seat(level, late, estrade.seats(level));
        }
    }

    /**
     * A seated spectator never stands up by himself (sneaking), nor jumps on another mount. Anything else lets him go: a
     * death, a teleport by an operator, a logout.
     */
    static void onMount(final EntityMountEvent event)
    {
        if (event.getLevel().isClientSide() || !(event.getEntityMounting() instanceof ServerPlayer player))
        {
            return;
        }
        if (event.isDismounting())
        {
            if (event.getEntityBeingMounted() instanceof SiegeEstrade seat && seat.locked() && player.isAlive() && !player.isRemoved()
                && player.isShiftKeyDown())
            {
                event.setCanceled(true);
            }
        }
        else if (isSeated(player) && !(event.getEntityBeingMounted() instanceof SiegeEstrade))
        {
            event.setCanceled(true);
        }
    }
}
