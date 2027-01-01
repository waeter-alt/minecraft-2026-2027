package fr.kodistan.interregne.war;

import com.minecolonies.api.colony.IColony;
import fr.kodistan.interregne.InterregneMod;
import fr.kodistan.interregne.routes.RouteRegistry;
import net.minecraft.core.BlockPos;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.TicketType;
import net.minecraft.world.level.ChunkPos;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.event.server.ServerStoppingEvent;
import net.neoforged.neoforge.event.tick.ServerTickEvent;
import org.jetbrains.annotations.Nullable;

import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Deque;
import java.util.HashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

/**
 * The ground of a battle, kept loaded and alive with nobody around: the town attacked, the end of the war road and the
 * place where the assault starts. Asked for before the troops arrive, a few chunks a tick, and never waited for on the
 * server's thread: who needs it asks {@link #prete} again later.
 * <p>
 * {@link #fermer} is the only way out: every end of a march or of an assault goes through it. Nothing is saved.
 */
@EventBusSubscriber(modid = InterregneMod.MODID)
public final class ZoneDeBataille
{
    /**
     * Chunks kept alive on each side of the town centre: 169 of them. MineColonies keeps a town without a player on the
     * spot going only past 40 loaded chunks (and one of its officers online).
     */
    public static final int VILLE = 6;
    /** Same, around the place where the assault should start. */
    private static final int DEPART = 3;
    /** The end of the road, counted from the town centre, in blocks. */
    private static final int ROUTE = 240;
    /** Makes the chunk itself tick its entities; the two around it are loaded, without life. */
    private static final int PORTEE = 2;
    private static final int PAR_TICK = 8;
    private static final TicketType<Long> TICKET = TicketType.create("interregne_bataille", Long::compare);

    private static final class Zone
    {
        final ServerLevel level;
        final long cle;
        final BlockPos ville;
        final long depuis;
        final Set<ChunkPos> demandes = new LinkedHashSet<>();
        final Deque<ChunkPos> aDemander = new ArrayDeque<>();
        @Nullable BlockPos etendard;
        boolean complete;
        /** Over, but a building of the town is still falling, block by block. */
        boolean finie;
        /** Game time at which it closes if no assault came of it, or -1. */
        long jusqua = -1;

        Zone(final ServerLevel level, final long cle, final BlockPos ville)
        {
            this.level = level;
            this.cle = cle;
            this.ville = ville;
            this.depuis = level.getGameTime();
        }

        void demander(final ChunkPos chunk)
        {
            if (demandes.add(chunk))
            {
                aDemander.add(chunk);
                complete = false;
            }
        }

        void carre(final BlockPos centre, final int rayon)
        {
            final ChunkPos c = new ChunkPos(centre);
            demander(c);
            ChunkPos.rangeClosed(c, rayon).forEach(this::demander);
        }

        void relacher()
        {
            demandes.removeAll(aDemander);
            demandes.forEach(chunk -> level.getChunkSource().removeRegionTicket(TICKET, chunk, PORTEE, cle));
            demandes.clear();
            aDemander.clear();
        }
    }

    private static final Map<Long, Zone> ZONES = new HashMap<>();

    private ZoneDeBataille()
    {
    }

    private static long cle(final int attaquante, final int defenseure)
    {
        return (long) attaquante << 32 | defenseure & 0xFFFFFFFFL;
    }

    /** Asks for the whole battlefield of this assault; safe to call again. */
    public static void ouvrir(final ServerLevel level, final IColony attaquante, final IColony defenseure)
    {
        final Zone zone = tenir(level, attaquante.getID(), defenseure.getID(), defenseure.getCenter());
        for (final BlockPos hutte : defenseure.getBuildingManager().getBuildings().keySet())
        {
            zone.demander(new ChunkPos(hutte));
        }
        final BlockPos[] route = RouteRegistry.get(level.getServer()).pathBetween(attaquante.getID(), defenseure.getID());
        for (int i = route == null ? -1 : route.length - 1; i >= 0; i--)
        {
            if (Math.hypot(route[i].getX() - zone.ville.getX(), route[i].getZ() - zone.ville.getZ()) <= ROUTE)
            {
                zone.demander(new ChunkPos(route[i]));
            }
        }
        zone.carre(PointDeDepart.estimer(attaquante, defenseure, route), DEPART);
    }

    /** The town alone, for as long as it is needed ({@code tutorial.Rivale}, while it is built and until it falls). */
    public static void ouvrirVille(final ServerLevel level, final int attaquante, final int defenseure, final BlockPos centre)
    {
        tenir(level, attaquante, defenseure, centre);
    }

    /** Asked for by hand with nothing loaded: closes by itself unless an assault starts there. */
    static void ouvrirPourUnEssai(final ServerLevel level, final IColony attaquante, final IColony defenseure)
    {
        final Zone avant = ZONES.get(cle(attaquante.getID(), defenseure.getID()));
        final boolean pourRien = avant == null || avant.jusqua >= 0 || avant.finie;
        ouvrir(level, attaquante, defenseure);
        if (pourRien)
        {
            ZONES.get(cle(attaquante.getID(), defenseure.getID())).jusqua = level.getGameTime() + 20 * 60;
        }
    }

    private static Zone tenir(final ServerLevel level, final int attaquante, final int defenseure, final BlockPos centre)
    {
        final Zone zone = ZONES.computeIfAbsent(cle(attaquante, defenseure), cle -> new Zone(level, cle, centre));
        zone.finie = false;
        zone.jusqua = -1;
        zone.carre(centre, VILLE);
        return zone;
    }

    /** The banner's place, once known: the battle is alive only if this place is too. */
    static void planter(final int attaquante, final int defenseure, final BlockPos etendard)
    {
        final Zone zone = ZONES.get(cle(attaquante, defenseure));
        if (zone != null)
        {
            zone.etendard = etendard;
            zone.carre(etendard, 1);
        }
    }

    /** Whether all of it is loaded, entities included. */
    public static boolean prete(final int attaquante, final int defenseure)
    {
        final Zone zone = ZONES.get(cle(attaquante, defenseure));
        if (zone == null)
        {
            return false;
        }
        if (!zone.complete && zone.aDemander.isEmpty())
        {
            zone.complete = zone.demandes.stream().allMatch(chunk -> zone.level.isPositionEntityTicking(chunk.getWorldPosition()));
        }
        return zone.complete;
    }

    /** Whether guards and troops move there right now, at the town hall as at the banner. */
    public static boolean active(final int attaquante, final int defenseure)
    {
        final Zone zone = ZONES.get(cle(attaquante, defenseure));
        return zone != null && zone.level.isPositionEntityTicking(zone.ville) && (zone.etendard == null || zone.level.isPositionEntityTicking(zone.etendard));
    }

    /** Game time at which it was asked for, or -1. */
    static long depuis(final int attaquante, final int defenseure)
    {
        final Zone zone = ZONES.get(cle(attaquante, defenseure));
        return zone == null ? -1 : zone.depuis;
    }

    /** Gives the ground back, whatever ended the campaign. A building still falling is let down first: it would load it all again. */
    public static void fermer(final int attaquante, final int defenseure)
    {
        final Zone zone = ZONES.get(cle(attaquante, defenseure));
        if (zone == null)
        {
            return;
        }
        if (WarAssaults.effondrement(defenseure))
        {
            zone.finie = true;
            return;
        }
        ZONES.remove(zone.cle);
        zone.relacher();
    }

    /** Chunks held for this battle, 0 once closed (GameTests). */
    public static int tickets(final int attaquante, final int defenseure)
    {
        final Zone zone = ZONES.get(cle(attaquante, defenseure));
        return zone == null ? 0 : zone.demandes.size();
    }

    @SubscribeEvent
    public static void onServerTick(final ServerTickEvent.Post event)
    {
        for (final Zone zone : ZONES.isEmpty() ? List.<Zone>of() : new ArrayList<>(ZONES.values()))
        {
            final int attaquante = (int) (zone.cle >> 32);
            final int defenseure = (int) zone.cle;
            if (zone.finie || zone.jusqua >= 0 && zone.level.getGameTime() > zone.jusqua)
            {
                fermer(attaquante, defenseure);
                continue;
            }
            for (int i = 0; i < PAR_TICK && !zone.aDemander.isEmpty(); i++)
            {
                zone.level.getChunkSource().addRegionTicket(TICKET, zone.aDemander.poll(), PORTEE, zone.cle);
            }
            if (WarAssaults.assaulting(attaquante, defenseure) || DefenseVille.active(defenseure))
            {
                // A level without players stops its entities after 15 s, whatever its tickets say
                zone.level.resetEmptyTime();
            }
        }
    }

    @SubscribeEvent
    public static void onServerStopping(final ServerStoppingEvent event)
    {
        ZONES.values().forEach(Zone::relacher);
        ZONES.clear();
    }
}
