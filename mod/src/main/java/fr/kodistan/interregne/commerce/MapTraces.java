package fr.kodistan.interregne.commerce;

import com.minecolonies.api.colony.IColony;
import com.minecolonies.api.colony.IColonyManager;
import com.minecolonies.api.colony.claim.IChunkClaimData;
import fr.kodistan.interregne.InterregneMod;
import fr.kodistan.interregne.music.CityZone;
import fr.kodistan.interregne.politics.Empire;
import fr.kodistan.interregne.routes.RouteRegistry;
import net.minecraft.core.BlockPos;
import net.minecraft.core.HolderLookup;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.chunk.LevelChunk;
import net.minecraft.world.level.levelgen.Heightmap;
import net.minecraft.world.level.saveddata.SavedData;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.event.server.ServerStoppedEvent;
import net.neoforged.neoforge.event.tick.ServerTickEvent;
import org.jetbrains.annotations.Nullable;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.TreeMap;

/**
 * The lines of the kingdom map: roads, towns' borders, the city's walls. A border's heights are read from the chunks that
 * happen to be loaded, and remembered: no chunk is ever loaded for the map.
 */
@EventBusSubscriber(modid = InterregneMod.MODID)
public final class MapTraces
{
    /** Ticks between two looks at the lands and the roads. */
    private static final int PERIODE = 200;
    /** Blocks between two heights along a border. */
    private static final int PAS = 8;
    /** How far a point may lie from the line drawn, in blocks: less than a line's width on screen. */
    private static final double ECART_ROUTE = 1.0;
    private static final double ECART_FRONTIERE = 1.5;

    @Nullable
    private static MapTracesPayload courant;

    private MapTraces()
    {
    }

    public static MapTracesPayload courant(final MinecraftServer server)
    {
        if (courant == null)
        {
            courant = MapTracesPayload.de(tout(server));
        }
        return courant;
    }

    @SubscribeEvent
    public static void onServerTick(final ServerTickEvent.Post event)
    {
        if (event.getServer().getTickCount() % PERIODE == 77 && event.getServer().getPlayerCount() > 0)
        {
            courant = MapTracesPayload.de(tout(event.getServer()));
        }
    }

    @SubscribeEvent
    public static void onStopped(final ServerStoppedEvent event)
    {
        courant = null;
    }

    private static List<MapTracesPayload.Trace> tout(final MinecraftServer server)
    {
        final List<MapTracesPayload.Trace> traces = new ArrayList<>();
        frontieres(server.overworld(), traces);
        cite(server, traces);
        routes(RouteRegistry.get(server), traces);
        return traces;
    }

    private static void routes(final RouteRegistry routes, final List<MapTracesPayload.Trace> traces)
    {
        for (int i = 0; i < routes.roadCount(); i++)
        {
            if (!routes.standing(i))
            {
                continue;
            }
            final int[][] cases = routes.cells(i);
            final Set<Long> aLAir = new HashSet<>();
            for (int k = 0; k < cases[0].length; k++)
            {
                aLAir.add(Contour.cle(cases[0][k], cases[1][k]));
            }
            // A tunnel is not on the ground the map shows: the line stops at one mouth and goes on at the other
            List<int[]> bout = new ArrayList<>();
            for (final BlockPos pos : routes.path(i))
            {
                if (aLAir.contains(Contour.cle(pos.getX(), pos.getZ())))
                {
                    bout.add(new int[] {pos.getX(), pos.getY() + 1, pos.getZ()});
                }
                else if (!bout.isEmpty())
                {
                    route(bout, traces);
                    bout = new ArrayList<>();
                }
            }
            route(bout, traces);
        }
    }

    private static void route(final List<int[]> bout, final List<MapTracesPayload.Trace> traces)
    {
        if (bout.size() > 1)
        {
            traces.add(new MapTracesPayload.Trace(MapTracesPayload.ROUTE, 0, Contour.simplifier(bout.toArray(new int[0][]), ECART_ROUTE)));
        }
    }

    private static void cite(final MinecraftServer server, final List<MapTracesPayload.Trace> traces)
    {
        final CityZone cite = Empire.get(server).cityZone();
        if (cite == null || cite.walls().size() < 3 || !cite.dimension().equals(server.overworld().dimension().location().toString()))
        {
            return;
        }
        final int y = KingdomMap.solDeLaCite(server);
        final List<int[]> points = new ArrayList<>();
        for (final CityZone.Point point : cite.walls())
        {
            points.add(new int[] {(int) Math.round(point.x()), y, (int) Math.round(point.z())});
        }
        points.add(points.getFirst());
        traces.add(new MapTracesPayload.Trace(MapTracesPayload.CITE, 0, Contour.simplifier(points.toArray(new int[0][]), ECART_ROUTE)));
    }

    private static void frontieres(final ServerLevel level, final List<MapTracesPayload.Trace> traces)
    {
        final Map<ChunkPos, IChunkClaimData> terres = IColonyManager.getInstance().getClaimData(level.dimension());
        if (terres == null)
        {
            return;
        }
        final Map<Integer, Set<Long>> parVille = new TreeMap<>();
        for (final Map.Entry<ChunkPos, IChunkClaimData> terre : terres.entrySet())
        {
            final int ville = terre.getValue() == null ? 0 : terre.getValue().getOwningColony();
            if (ville > 0)
            {
                parVille.computeIfAbsent(ville, v -> new HashSet<>()).add(Contour.cle(terre.getKey().x, terre.getKey().z));
            }
        }
        final Hauteurs hauteurs = Hauteurs.de(level.getServer());
        final Set<Long> utiles = new HashSet<>();
        for (final Map.Entry<Integer, Set<Long>> ville : parVille.entrySet())
        {
            final IColony colony = IColonyManager.getInstance().getColonyByWorld(ville.getKey(), level);
            if (colony == null)
            {
                continue;
            }
            for (final int[][] bord : Contour.bords(ville.getValue(), PAS))
            {
                int y = colony.getCenter().getY();
                final int[][] points = new int[bord.length][];
                for (int i = 0; i < bord.length; i++)
                {
                    utiles.add(Contour.cle(bord[i][0], bord[i][1]));
                    y = hauteurs.sol(level, bord[i][0], bord[i][1], y);
                    points[i] = new int[] {bord[i][0], y, bord[i][1]};
                }
                traces.add(new MapTracesPayload.Trace(MapTracesPayload.FRONTIERE, ville.getKey(), Contour.simplifier(points, ECART_FRONTIERE)));
            }
        }
        hauteurs.garder(utiles);
    }

    /** The ground's height along the borders, as last seen loaded. */
    private static final class Hauteurs extends SavedData
    {
        private static final String NAME = "interregne_carte_hauteurs";

        private final Map<Long, Integer> sols = new HashMap<>();

        private static Hauteurs de(final MinecraftServer server)
        {
            return server.overworld().getDataStorage().computeIfAbsent(new Factory<>(Hauteurs::new, Hauteurs::load, null), NAME);
        }

        private int sol(final ServerLevel level, final int x, final int z, final int defaut)
        {
            final long cle = Contour.cle(x, z);
            // The corner of a chunk is as much its neighbour's
            for (final int d : new int[] {0, 1})
            {
                final LevelChunk chunk = level.getChunkSource().getChunkNow(x - d >> 4, z - d >> 4);
                if (chunk != null)
                {
                    final int y = chunk.getHeight(Heightmap.Types.MOTION_BLOCKING_NO_LEAVES, x - d, z - d) + 1;
                    final Integer avant = sols.put(cle, y);
                    if (avant == null || avant != y)
                    {
                        setDirty();
                    }
                    return y;
                }
            }
            return sols.getOrDefault(cle, defaut);
        }

        private void garder(final Set<Long> utiles)
        {
            if (sols.keySet().retainAll(utiles))
            {
                setDirty();
            }
        }

        @Override
        public CompoundTag save(final CompoundTag tag, final HolderLookup.Provider provider)
        {
            final long[] ou = new long[sols.size()];
            final int[] y = new int[sols.size()];
            int i = 0;
            for (final Map.Entry<Long, Integer> sol : sols.entrySet())
            {
                ou[i] = sol.getKey();
                y[i++] = sol.getValue();
            }
            tag.putLongArray("ou", ou);
            tag.putIntArray("y", y);
            return tag;
        }

        private static Hauteurs load(final CompoundTag tag, final HolderLookup.Provider provider)
        {
            final Hauteurs hauteurs = new Hauteurs();
            final long[] ou = tag.getLongArray("ou");
            final int[] y = tag.getIntArray("y");
            for (int i = 0; i < Math.min(ou.length, y.length); i++)
            {
                hauteurs.sols.put(ou[i], y[i]);
            }
            return hauteurs;
        }
    }
}
