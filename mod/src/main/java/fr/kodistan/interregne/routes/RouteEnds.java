package fr.kodistan.interregne.routes;

import com.minecolonies.api.colony.IColony;
import com.minecolonies.api.colony.IColonyManager;
import com.minecolonies.api.colony.buildings.IBuilding;
import com.minecolonies.api.colony.claim.IChunkClaimData;
import fr.kodistan.interregne.routes.plan.HeightField;
import fr.kodistan.interregne.routes.plan.Lead;
import fr.kodistan.interregne.walls.Terrain;
import fr.kodistan.interregne.walls.WallBlocks;
import fr.kodistan.interregne.walls.WallLayout;
import fr.kodistan.interregne.walls.WallLevels;
import fr.kodistan.interregne.walls.WallRegistry;
import fr.kodistan.interregne.walls.WallTrace;
import it.unimi.dsi.fastutil.longs.LongOpenHashSet;
import it.unimi.dsi.fastutil.longs.LongSet;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.util.Tuple;
import net.minecraft.world.level.ChunkPos;
import org.jetbrains.annotations.Nullable;

import java.util.List;
import java.util.Map;
import java.util.Set;

/**
 * Where a route ends in a colony: the outer threshold of one of its wall gates (the one the post was set by, or
 * else the one facing the other end); without a gate, just past the edge of its land. A route never crosses a town's
 * land but for the corridor from the border to that gate ({@link TerresRoutes}, {@link Couloir}).
 */
public final class RouteEnds
{
    /** Cells of straight approach out of a gate, over which the road widens from the passage to its full width. */
    public static final int LEAD = 8;
    /** A post set this close to a gate picks that gate. */
    private static final int PICK = 24;
    /** Columns this close to a wall's trace are the wall's: the road and its shoulders keep off them. */
    private static final int WALL_MARGIN = 4;
    /** How far past the edge of an unwalled colony's land the road stops. */
    private static final int BEYOND_BORDER = 2;
    /** Columns this close to a building stay clear of the road coming to the gate. */
    private static final int BUILDING_MARGIN = 1;
    /** How far along the edge of an unwalled colony's land the road may slide to find dry ground to stop on. */
    private static final int BORDER_SLIDE = 32;

    private RouteEnds()
    {
    }

    /**
     * @param at     where the route ends (y: the ground block)
     * @param lead   the straight approach out of a gate, null when there is none
     * @param colony the colony this end belongs to, 0 for none
     * @param gate   where its gate stands along the wall ({@link WallLayout.Gate#index}), -1 for none
     * @param border the end stops at the edge of a colony's land: a marker is set there once the road is built
     */
    public record End(BlockPos at, @Nullable Lead lead, int colony, int gate, boolean border)
    {
    }

    /**
     * @param post   the Poste commercial standing for this end
     * @param toward the other end, for a colony to pick the gate facing it
     */
    public static End of(final ServerLevel level, final BlockPos post, final BlockPos toward)
    {
        return of(level, IColonyManager.getInstance().getColonyByPosFromWorld(level, post), post, toward);
    }

    /**
     * Same, for the given colony whether or not the post stands on its land; a bare end at the post when null.
     */
    public static End of(final ServerLevel level, @Nullable final IColony colony, final BlockPos post, final BlockPos toward)
    {
        if (colony == null)
        {
            return new End(post.below(), null, 0, -1, false);
        }
        final WallRegistry.Wall wall = WallRegistry.get(level.getServer()).of(colony);
        if (wall != null && !wall.gates().isEmpty())
        {
            final List<WallLayout.Gate> gates = layout(level, colony, wall).gates();
            if (!gates.isEmpty())
            {
                return atGate(colony, wall, gates, post, toward);
            }
        }
        return atBorder(level, colony, toward);
    }

    /**
     * The end at the imperial city's south gate: {@code point} is already the ground block (no block stands there to
     * step down from, unlike a Poste commercial or an Entrepôts de la Couronne).
     */
    public static End empire(final BlockPos point)
    {
        return new End(point, null, 0, -1, false);
    }

    /**
     * @return the colony of this dimension whose centre lies nearest the position, null when there is none
     */
    @Nullable
    public static IColony nearest(final ServerLevel level, final BlockPos pos)
    {
        IColony best = null;
        double bestD = Double.MAX_VALUE;
        for (final IColony colony : IColonyManager.getInstance().getColonies(level))
        {
            final double d = colony.getCenter().distSqr(pos);
            if (d < bestD)
            {
                bestD = d;
                best = colony;
            }
        }
        return best;
    }

    /**
     * @return the colony of this dimension nearest the given one that is not the colony itself, is allied to it and that no road joins
     * to it yet, null when there is none
     */
    @Nullable
    public static IColony nearestUnlinked(final ServerLevel level, final IColony from, final RouteRegistry registry)
    {
        IColony best = null;
        double bestD = Double.MAX_VALUE;
        for (final IColony colony : IColonyManager.getInstance().getColonies(level))
        {
            // A war road links them for the troops only: their first trade road is still to open
            if (colony.getID() == from.getID() || registry.areLinked(from.getID(), colony.getID()) && registry.warRoad(from.getID(), colony.getID()) < 0
                  || !fr.kodistan.interregne.politics.Alliances.get(level.getServer()).areAllied(from.getID(), colony.getID()))
            {
                continue;
            }
            final double d = colony.getCenter().distSqr(from.getCenter());
            if (d < bestD)
            {
                bestD = d;
                best = colony;
            }
        }
        return best;
    }

    private static WallLayout layout(final ServerLevel level, final IColony colony, final WallRegistry.Wall wall)
    {
        final Set<Long> own = WallLayout.ownCells(wall.points(), wall.closed());
        final java.util.function.LongPredicate roads = RouteRegistry.get(level.getServer())::onRoad;
        final WallLayout.Ground reader = (x, z) -> {
            final long cell = WallRegistry.cell(x, z);
            final Terrain.Probe known = wall.ground().get(cell);
            return known != null ? known : WallLayout.overRoad(Terrain.probe(level, x, z, own.contains(cell) ? WallBlocks::isWallBlock : null), x, z, roads);
        };
        final WallLayout.Claim claim = (x, z) -> colony.isCoordInColony(level, new BlockPos(x, 64, z));
        return WallLayout.of(wall.points(), wall.closed(), wall.gates(), WallLevels.of(wall.level()), reader, claim);
    }

    private static End atGate(final IColony colony, final WallRegistry.Wall wall, final List<WallLayout.Gate> gates, final BlockPos post,
                              final BlockPos toward)
    {
        final BlockPos centre = colony.getCenter();
        WallLayout.Gate best = null;
        double bestScore = Double.MAX_VALUE;
        // A post set by a gate picks that gate
        for (final WallLayout.Gate gate : gates)
        {
            final double d = sq(gate.x() - post.getX(), gate.z() - post.getZ());
            if (d <= PICK * PICK && d < bestScore)
            {
                best = gate;
                bestScore = d;
            }
        }
        // Otherwise the gate whose threshold lies nearest the other end
        if (best == null)
        {
            for (final WallLayout.Gate gate : gates)
            {
                final int[] n = outward(wall, gate, centre);
                final double d = sq(gate.x() + n[0] * (gate.depth() + 1) - toward.getX(), gate.z() + n[1] * (gate.depth() + 1) - toward.getZ());
                if (d < bestScore)
                {
                    bestScore = d;
                    best = gate;
                }
            }
        }
        final int[] n = outward(wall, best, centre);
        final int tx = best.x() + n[0] * (best.depth() + 1);
        final int tz = best.z() + n[1] * (best.depth() + 1);
        final Lead lead = new Lead(tx, tz, n[0], n[1], LEAD, best.floor());
        return new End(new BlockPos(tx, best.floor(), tz), lead, colony.getID(), best.index(), false);
    }

    /**
     * The side of a gate that faces out of the town: out of the wall's ring when it is closed, away from the
     * colony's centre otherwise.
     */
    private static int[] outward(final WallRegistry.Wall wall, final WallLayout.Gate gate, final BlockPos centre)
    {
        final int nx = -gate.uz();
        final int nz = gate.ux();
        final boolean plus;
        if (wall.closed() && wall.points().size() > 2)
        {
            plus = !inside(wall.points(), gate.x() + nx * (gate.depth() + 2), gate.z() + nz * (gate.depth() + 2));
        }
        else
        {
            plus = nx * (gate.x() - centre.getX()) + nz * (gate.z() - centre.getZ()) >= 0;
        }
        return plus ? new int[] {nx, nz} : new int[] {-nx, -nz};
    }

    /**
     * Min x, min z, max x, max z of a building's footprint.
     */
    static int[] box(final Tuple<BlockPos, BlockPos> corners)
    {
        return new int[] {
          Math.min(corners.getA().getX(), corners.getB().getX()), Math.min(corners.getA().getZ(), corners.getB().getZ()),
          Math.max(corners.getA().getX(), corners.getB().getX()), Math.max(corners.getA().getZ(), corners.getB().getZ())};
    }

    /**
     * Walks from the colony's centre toward the other end until past the edge of its land.
     */
    private static End atBorder(final ServerLevel level, final IColony colony, final BlockPos toward)
    {
        final BlockPos centre = colony.getCenter();
        final double dx = toward.getX() - centre.getX();
        final double dz = toward.getZ() - centre.getZ();
        final double length = Math.max(1, Math.sqrt(dx * dx + dz * dz));
        final TerresRoutes.Terres terres = TerresRoutes.terres(level);
        int x = centre.getX();
        int z = centre.getZ();
        for (int step = 0; step < length; step++)
        {
            x = centre.getX() + (int) Math.round(dx * step / length);
            z = centre.getZ() + (int) Math.round(dz * step / length);
            if (!colony.isCoordInColony(level, new BlockPos(x, 64, z)) && libre(terres, x, z))
            {
                break;
            }
        }
        final RouteProbe.Column column = RouteProbe.of(level, x, z);
        if (column.wet() || (column.flags() & (HeightField.BLOCKED | HeightField.LAVA)) != 0)
        {
            final BlockPos dry = dryEdge(level, colony, x, z);
            if (dry != null)
            {
                return new End(dry, null, colony.getID(), -1, true);
            }
        }
        final int y = Terrain.probe(level, x, z).ground();
        return new End(new BlockPos(x, y, z), null, colony.getID(), -1, true);
    }

    /**
     * The dry ground nearest this point that lies just past the edge of the colony's land, as far as
     * {@link #BORDER_SLIDE} along it; null when there is none. A road cannot stop in water (pp2, 2026-11-27: a colony
     * on a frozen sea, the edge facing the other end all open water).
     */
    @Nullable
    private static BlockPos dryEdge(final ServerLevel level, final IColony colony, final int cx, final int cz)
    {
        final TerresRoutes.Terres terres = TerresRoutes.terres(level);
        final int near = BEYOND_BORDER + 1;
        for (int r = 1; r <= BORDER_SLIDE; r++)
        {
            BlockPos best = null;
            double bestD = Double.MAX_VALUE;
            for (int dz = -r; dz <= r; dz++)
            {
                for (int dx = -r; dx <= r; dx++)
                {
                    if (Math.max(Math.abs(dx), Math.abs(dz)) != r)
                    {
                        continue;
                    }
                    final int x = cx + dx;
                    final int z = cz + dz;
                    final double d = sq(dx, dz);
                    if (d >= bestD || !libre(terres, x, z)
                          || terres.de(x + near, z) != colony.getID() && terres.de(x - near, z) != colony.getID()
                               && terres.de(x, z + near) != colony.getID() && terres.de(x, z - near) != colony.getID())
                    {
                        continue;
                    }
                    final RouteProbe.Column column = RouteProbe.of(level, x, z);
                    if (!column.wet() && (column.flags() & (HeightField.BLOCKED | HeightField.LAVA)) == 0)
                    {
                        best = new BlockPos(x, column.ground(), z);
                        bestD = d;
                    }
                }
            }
            if (best != null)
            {
                return best;
            }
        }
        return null;
    }

    /**
     * Whether a road may end here: every column within {@link #BEYOND_BORDER} is nobody's land.
     */
    static boolean libre(final TerresRoutes.Terres terres, final int x, final int z)
    {
        for (int dz = -BEYOND_BORDER; dz <= BEYOND_BORDER; dz++)
        {
            for (int dx = -BEYOND_BORDER; dx <= BEYOND_BORDER; dx++)
            {
                if (terres.de(x + dx, z + dz) != 0)
                {
                    return false;
                }
            }
        }
        return true;
    }

    /**
     * Marks out of bounds, on a surveyed relief, every town's land but the corridor from the border to the gate each end is
     * hooked to, then opens the straight approach out of that gate at its floor. Server thread only.
     *
     * @param large the whole land outside the wall and the buildings instead of the corridor, when that one leads nowhere
     */
    public static void exclude(final ServerLevel level, final HeightField field, final End a, final End b, final boolean large)
    {
        final Map<ChunkPos, IChunkClaimData> claims = IColonyManager.getInstance().getClaimData(level.dimension());
        final LongOpenHashSet open = new LongOpenHashSet();
        if (claims != null)
        {
            ouvrir(level, claims, a, b, large, open);
            ouvrir(level, claims, b, a, large, open);
            for (final Map.Entry<ChunkPos, IChunkClaimData> entry : claims.entrySet())
            {
                if (entry.getValue().getOwningColony() <= 0)
                {
                    continue;
                }
                final ChunkPos chunk = entry.getKey();
                for (int z = chunk.getMinBlockZ(); z <= chunk.getMaxBlockZ(); z++)
                {
                    for (int x = chunk.getMinBlockX(); x <= chunk.getMaxBlockX(); x++)
                    {
                        if (field.inside(x, z) && !open.contains(WallRegistry.cell(x, z)))
                        {
                            field.mark(x, z, HeightField.FOREIGN);
                        }
                    }
                }
            }
        }
        for (final End end : List.of(a, b))
        {
            final Lead lead = end.lead();
            if (lead == null)
            {
                continue;
            }
            final WallRegistry.Wall wall = mur(level, end);
            if (wall != null)
            {
                fence(wall, (x, z) -> {
                    if (field.inside(x, z))
                    {
                        field.mark(x, z, HeightField.FOREIGN);
                    }
                });
            }
        }
        final TerresRoutes.Terres terres = TerresRoutes.terres(level);
        for (final End end : List.of(a, b))
        {
            final Lead lead = end.lead();
            if (lead == null)
            {
                continue;
            }
            for (int k = 0; k <= lead.length(); k++)
            {
                final int half = k <= 2 ? 1 : k <= 4 ? 2 : 3;
                for (int o = -half; o <= half; o++)
                {
                    final int x = lead.x() + lead.nx() * k - lead.nz() * o;
                    final int z = lead.z() + lead.nz() * k + lead.nx() * o;
                    final int owner = terres.de(x, z);
                    if (field.inside(x, z) && (owner == 0 || owner == end.colony()))
                    {
                        field.set(x, z, lead.y(), lead.y(), 0);
                    }
                }
            }
        }
    }

    @Nullable
    static WallRegistry.Wall mur(final ServerLevel level, final End end)
    {
        final IColony colony = end.colony() <= 0 ? null : IColonyManager.getInstance().getColonyByWorld(end.colony(), level);
        return colony == null ? null : WallRegistry.get(level.getServer()).of(colony);
    }

    /**
     * Adds to {@code open} the columns of an end's town its road may cross to reach the gate; none for an end without one.
     */
    private static void ouvrir(final ServerLevel level, final Map<ChunkPos, IChunkClaimData> claims, final End end, final End other, final boolean large,
      final LongSet open)
    {
        final WallRegistry.Wall wall = end.lead() == null ? null : mur(level, end);
        if (wall == null)
        {
            return;
        }
        int minX = end.lead().outX();
        int minZ = end.lead().outZ();
        int maxX = minX;
        int maxZ = minZ;
        final IColony colony = IColonyManager.getInstance().getColonyByWorld(end.colony(), level);
        final int[] emprise = Couloir.emprise((cx, cz) -> {
            final IChunkClaimData claim = claims.get(new ChunkPos(cx, cz));
            return claim != null && claim.getOwningColony() == end.colony();
        }, minX >> 4, minZ >> 4, colony.getCenter().getX() >> 4, colony.getCenter().getZ() >> 4);
        if (emprise != null)
        {
            minX = Math.min(minX, emprise[0] << 4);
            minZ = Math.min(minZ, emprise[1] << 4);
            maxX = Math.max(maxX, (emprise[2] << 4) + 15);
            maxZ = Math.max(maxZ, (emprise[3] << 4) + 15);
        }
        final int x0 = minX - 8;
        final int z0 = minZ - 8;
        final int w = maxX - minX + 17;
        final int h = maxZ - minZ + 17;
        final boolean[] libre = new boolean[w * h];
        final boolean[] dehors = new boolean[w * h];
        final TerresRoutes.Terres terres = TerresRoutes.terres(level);
        for (int i = 0; i < w * h; i++)
        {
            final int owner = terres.de(x0 + i % w, z0 + i / w);
            libre[i] = owner == end.colony();
            dehors[i] = owner == 0;
        }
        final Colonne fermer = (x, z) -> {
            if (x >= x0 && z >= z0 && x < x0 + w && z < z0 + h)
            {
                libre[(z - z0) * w + x - x0] = false;
                dehors[(z - z0) * w + x - x0] = false;
            }
        };
        fence(wall, fermer);
        for (final IBuilding building : colony.getBuildingManager().getBuildings().values())
        {
            final int[] box = box(building.getCorners());
            for (int z = box[1] - BUILDING_MARGIN; z <= box[3] + BUILDING_MARGIN; z++)
            {
                for (int x = box[0] - BUILDING_MARGIN; x <= box[2] + BUILDING_MARGIN; x++)
                {
                    fermer.voir(x, z);
                }
            }
        }
        final boolean[] couloir = large ? null
                                        : Couloir.tracer(w, h, libre, dehors, end.lead().outX() - x0, end.lead().outZ() - z0, other.at().getX() - x0, other.at().getZ() - z0);
        final boolean[] ouvert = couloir == null ? libre : couloir;
        for (int i = 0; i < w * h; i++)
        {
            if (ouvert[i])
            {
                open.add(WallRegistry.cell(x0 + i % w, z0 + i / w));
            }
        }
    }

    @FunctionalInterface
    private interface Colonne
    {
        void voir(int x, int z);
    }

    /**
     * The wall's trace widened by {@link #WALL_MARGIN}, and the inside of its ring when it is closed.
     */
    private static void fence(final WallRegistry.Wall wall, final Colonne marque)
    {
        final List<WallTrace.Point> points = wall.points();
        final boolean ring = wall.closed() && points.size() > 2;
        int minX = Integer.MAX_VALUE;
        int minZ = Integer.MAX_VALUE;
        int maxX = Integer.MIN_VALUE;
        int maxZ = Integer.MIN_VALUE;
        for (int i = 0; i < points.size(); i++)
        {
            final WallTrace.Point p = points.get(i);
            minX = Math.min(minX, p.x());
            maxX = Math.max(maxX, p.x());
            minZ = Math.min(minZ, p.z());
            maxZ = Math.max(maxZ, p.z());
            if (i + 1 < points.size() || ring)
            {
                for (final WallTrace.Point cell : WallTrace.line(p, points.get((i + 1) % points.size())))
                {
                    for (int dz = -WALL_MARGIN; dz <= WALL_MARGIN; dz++)
                    {
                        for (int dx = -WALL_MARGIN; dx <= WALL_MARGIN; dx++)
                        {
                            marque.voir(cell.x() + dx, cell.z() + dz);
                        }
                    }
                }
            }
        }
        if (ring)
        {
            for (int z = minZ; z <= maxZ; z++)
            {
                for (int x = minX; x <= maxX; x++)
                {
                    if (inside(points, x, z))
                    {
                        marque.voir(x, z);
                    }
                }
            }
        }
    }

    /**
     * Even-odd test against the wall's ring.
     */
    static boolean inside(final List<WallTrace.Point> ring, final int x, final int z)
    {
        boolean in = false;
        for (int i = 0, j = ring.size() - 1; i < ring.size(); j = i++)
        {
            final WallTrace.Point p = ring.get(i);
            final WallTrace.Point q = ring.get(j);
            if ((p.z() > z) != (q.z() > z) && x < (double) (q.x() - p.x()) * (z - p.z()) / (q.z() - p.z()) + p.x())
            {
                in = !in;
            }
        }
        return in;
    }

    private static double sq(final double dx, final double dz)
    {
        return dx * dx + dz * dz;
    }
}
