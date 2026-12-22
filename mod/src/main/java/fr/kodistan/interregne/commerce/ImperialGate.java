package fr.kodistan.interregne.commerce;

import com.minecolonies.api.colony.IColony;
import fr.kodistan.interregne.cite.CiteGarde;
import fr.kodistan.interregne.music.CityZone;
import fr.kodistan.interregne.region.MarketBlock;
import fr.kodistan.interregne.region.MarketSites;
import fr.kodistan.interregne.routes.RouteCite;
import net.minecraft.core.BlockPos;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.levelgen.Heightmap;
import org.jetbrains.annotations.Nullable;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;

/**
 * Where a colony's caravans to the Empire arrive. In a world with an imperial city, one place only: the south gate of
 * the city, at the first block out of its lands on the axis of the south bridge (no road enters the lands). In a world
 * without one (test worlds), the Entrepôts de la Couronne blocks ({@code marche_imperial}, a dock; the counter inside
 * the city is not one). This is the only place that knows it: the roads and caravans follow.
 */
public final class ImperialGate
{
    /** What the players read for the south gate. */
    public static final String NOM_PORTE_SUD = "Porte sud de la Cité impériale";

    /**
     * A destination and how far it lies from the asking colony, in blocks.
     *
     * @param porteSud the south gate of the imperial city, not an Entrepôts de la Couronne
     */
    public record Dock(BlockPos pos, int distance, boolean porteSud)
    {
    }

    private ImperialGate()
    {
    }

    /**
     * The destinations that exist, nearest to {@code from} first: the city's south gate alone when the world has a city,
     * else the markets that still stand (the others are forgotten).
     */
    public static List<Dock> docks(final MinecraftServer server, final BlockPos from)
    {
        final ServerLevel level = server.overworld();
        final List<Dock> docks = new ArrayList<>();
        final BlockPos porte = porteSud(level);
        if (porte != null)
        {
            docks.add(new Dock(porte, distance(porte, from), true));
            return docks;
        }
        final MarketSites sites = MarketSites.get(server);
        for (final BlockPos pos : sites.all())
        {
            if (level.isLoaded(pos) && !(level.getBlockState(pos).getBlock() instanceof MarketBlock market && market.dock()))
            {
                sites.remove(pos);
                continue;
            }
            docks.add(new Dock(pos, distance(pos, from), false));
        }
        docks.sort(Comparator.comparingInt(Dock::distance));
        return docks;
    }

    private static int distance(final BlockPos pos, final BlockPos from)
    {
        return (int) Math.round(Math.sqrt(pos.distSqr(from)));
    }

    /**
     * The south gate's ground block, worked out and recorded the first time it is needed; null when the world has no
     * imperial city (or its guard is off). Once recorded it no longer moves, even if {@code cite.marge} changes: the
     * roads built to it keep ending there ({@code /commerce empire porte recalculer} moves it while no road leads there).
     * Nothing is written in the world.
     */
    @Nullable
    public static BlockPos porteSud(final ServerLevel level)
    {
        final CityZone zone = RouteCite.zone(level);
        if (zone == null)
        {
            return null;
        }
        final MarketSites sites = MarketSites.get(level.getServer());
        final BlockPos known = sites.porteSud();
        if (known != null)
        {
            return known;
        }
        final BlockPos point = calculer(level, zone);
        sites.setPorteSud(point);
        return point;
    }

    /**
     * The first column out of the city's lands on the axis of the south bridge, on its ground. The bridge lies some
     * 400 blocks from the centre, out of the spawn chunks: its chunk is loaded here, synchronously.
     */
    public static BlockPos calculer(final ServerLevel level, final CityZone zone)
    {
        final int[] end = RouteCite.bridgeEnd(zone, CiteGarde.marge());
        level.getChunk(end[0] >> 4, end[1] >> 4);
        final int y = level.getHeight(Heightmap.Types.MOTION_BLOCKING_NO_LEAVES, end[0], end[1]) - 1;
        return new BlockPos(end[0], y, end[1]);
    }

    /**
     * Whether this destination is the south gate of the city.
     */
    public static boolean estPorteSud(final BlockPos pos)
    {
        return MarketSites.estPorteSud(pos);
    }

    /**
     * The destination's name inside a sentence: « la porte sud de la Cité impériale » or « les Entrepôts de la
     * Couronne ».
     */
    public static String nom(final BlockPos pos)
    {
        return estPorteSud(pos) ? "la porte sud de la Cité impériale" : "les Entrepôts de la Couronne";
    }

    /**
     * The destination the player chose ({@code chosen}, a packed position), the nearest one when it is 0 or unknown.
     *
     * @return null when there is none
     */
    @Nullable
    public static BlockPos find(final MinecraftServer server, final IColony colony, final long chosen)
    {
        final List<Dock> docks = docks(server, colony.getCenter());
        for (final Dock dock : docks)
        {
            if (chosen != 0 && dock.pos().asLong() == chosen)
            {
                return dock.pos();
            }
        }
        return docks.isEmpty() ? null : docks.getFirst().pos();
    }
}
