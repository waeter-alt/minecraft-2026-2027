package fr.kodistan.interregne.cite.decor;

import fr.kodistan.interregne.cite.CitePlan;
import fr.kodistan.interregne.cite.CitePlan.Element;
import fr.kodistan.interregne.cite.CitePlan.Geo;
import fr.kodistan.interregne.cite.CitePlan.Line;
import fr.kodistan.interregne.cite.CitePlan.Tower;
import fr.kodistan.interregne.cite.CiteTerrain;
import fr.kodistan.interregne.cite.build.Brush;
import fr.kodistan.interregne.cite.build.Canvas;
import fr.kodistan.interregne.cite.build.CiteRegistry;
import fr.kodistan.interregne.cite.build.CiteStructure;
import fr.kodistan.interregne.cite.build.Site;
import fr.kodistan.interregne.cite.rues.Rues;
import net.minecraft.world.level.block.Blocks;

/**
 * "decor" layer, across the plan: the ground inside the walls that no plot, street, canal or wall owns (the bands round the
 * palace platform, along the ramparts, between the buildings) is not left a lawn. Groves of oaks, birches and blossoming
 * trees where a slow noise is high, flower meadows where it is low, meandering footpaths where a second noise crosses zero,
 * a hedge where the free ground meets a street or a wall of a house. A tree needs four free blocks all round it.
 */
public final class Verdure implements CiteStructure
{
    public static final String ID = "verdure_cite";

    /** Margin round the hexagon's box, east-west and north-south: the band at the foot of the wall is in, the countryside out. */
    private static final int MARGIN_X = 7;
    private static final int MARGIN_Z = 2;

    public static void register(final CiteRegistry r)
    {
        r.structure(ID, CiteRegistry.DECOR, new Verdure());
        r.pass(ID);
    }

    @Override
    public boolean needsDoor()
    {
        return false;
    }

    @Override
    public int clearHeight()
    {
        return 0;
    }

    @Override
    public void build(final Site site)
    {
        final CitePlan plan = site.plan();
        if (plan == null)
        {
            return;
        }
        final CiteTerrain terrain = new CiteTerrain(plan);
        final Canvas c = site.canvas();
        final double[] hex = plan.hexagonBounds();
        final int minX = (int) Math.floor(hex[0]) - MARGIN_X;
        final int maxX = (int) Math.ceil(hex[2]) + MARGIN_X;
        final int minZ = (int) Math.floor(hex[1]) - MARGIN_Z;
        final int maxZ = (int) Math.ceil(hex[3]) + MARGIN_Z;
        final int w = maxX - minX + 1;
        final int d = maxZ - minZ + 1;
        final boolean[][] free = new boolean[w][d];
        for (int i = 0; i < w; i++)
        {
            for (int j = 0; j < d; j++)
            {
                free[i][j] = isFree(plan, terrain, minX + i + 0.5, minZ + j + 0.5);
            }
        }
        final int[][] dist = ZonesLibres.distances(free);
        final long seed = site.seed();
        final boolean[][] tree = new boolean[w][d];
        for (int i = 0; i < w; i++)
        {
            for (int j = 0; j < d; j++)
            {
                if (dist[i][j] > 0)
                {
                    plant(c, terrain, dist, tree, seed, minX + i, minZ + j, i, j);
                }
            }
        }
    }

    private static boolean isFree(final CitePlan plan, final CiteTerrain terrain, final double x, final double z)
    {
        if (!terrain.insideWalls(x, z) || Geo.distToPolyline(plan.hexagon, true, x, z) < 11)
        {
            return false;
        }
        // Not on a path, a square, a bridge or a forecourt, nor two blocks from one: a hedge never closes a way
        if (plan.clearance().reservedNear((int) Math.floor(x), (int) Math.floor(z), 2))
        {
            return false;
        }
        for (final Element e : plan.elements)
        {
            if (e.shape().contains(x, z))
            {
                return false;
            }
        }
        for (final Line wall : plan.innerWalls)
        {
            if (Geo.distToPolyline(wall.points(), false, x, z) < 10)
            {
                return false;
            }
        }
        for (final Tower t : plan.towers)
        {
            if (Geo.dist(x, z, t.x(), t.z()) < t.r() + 9)
            {
                return false;
            }
        }
        for (final Line road : plan.roads)
        {
            if (Geo.distToPolyline(road.points(), false, x, z) <= road.width() / 2 + 2)
            {
                return false;
            }
        }
        for (final Line canal : plan.canals)
        {
            if (Geo.distToPolyline(canal.points(), false, x, z) <= canal.width() / 2 + 2 + Rues.QUAY)
            {
                return false;
            }
        }
        return true;
    }

    private static void plant(final Canvas c, final CiteTerrain terrain, final int[][] dist, final boolean[][] tree, final long seed, final int x, final int z, final int i,
      final int j)
    {
        final int g = terrain.ground(x, z);
        final int d = dist[i][j];
        final double groves = CiteTerrain.noise(x / 22.0 + 5, z / 22.0 - 3);
        if (d >= 2 && Math.abs(CiteTerrain.noise(x / 16.0 + 40, z / 16.0 + 9)) < 0.045)
        {
            c.set(x, g, z, Brush.noise(seed, x, g, z) < 0.3 ? Blocks.COARSE_DIRT.defaultBlockState() : Blocks.DIRT_PATH.defaultBlockState());
            return;
        }
        c.set(x, g, z, Blocks.GRASS_BLOCK.defaultBlockState());
        final double n = Brush.noise(seed + 1, x, g, z);
        if (d == 1)
        {
            if (n < 0.45)
            {
                c.set(x, g + 1, z, n < 0.1 ? Mats.FEUILLES_AZALEE.get() : Mats.HAIE.get());
            }
            else if (n < 0.7)
            {
                c.set(x, g + 1, z, Brush.flower(seed, x, g, z));
            }
            return;
        }
        if (d >= 4 && groves > -0.1 && Brush.noise(seed + 2, x, g, z) < 0.06 && !near(tree, i, j, 9))
        {
            tree[i][j] = true;
            final double k = Brush.noise(seed + 3, x, g, z);
            if (k < 0.45)
            {
                Trees.round(c, x, g, z, seed + x * 3 + z, 4, 2.8, Mats.FEUILLES_CHENE, Blocks.OAK_LOG.defaultBlockState());
            }
            else if (k < 0.8)
            {
                Trees.poplar(c, x, g, z, seed + x * 5 + z);
            }
            else
            {
                Trees.blossom(c, x, g, z, seed + x * 7 + z);
            }
            return;
        }
        if (groves > -0.1)
        {
            if (n < 0.04)
            {
                c.setIfAir(x, g + 1, z, Blocks.FERN.defaultBlockState());
            }
            else if (n < 0.07)
            {
                c.setIfAir(x, g + 1, z, Mats.HAIE.get());
            }
            else if (n < 0.27)
            {
                c.setIfAir(x, g + 1, z, Blocks.SHORT_GRASS.defaultBlockState());
            }
        }
        else if (n < 0.17)
        {
            c.setIfAir(x, g + 1, z, Brush.flower(seed + (x / 5) * 3 + z / 5, x, g, z));
        }
        else if (n < 0.2)
        {
            c.setIfAir(x, g + 1, z, Mats.FEUILLES_AZALEE.get());
        }
        else if (n < 0.34)
        {
            c.setIfAir(x, g + 1, z, Blocks.SHORT_GRASS.defaultBlockState());
        }
    }

    private static boolean near(final boolean[][] tree, final int i, final int j, final int r)
    {
        for (int dx = -r; dx <= r; dx++)
        {
            for (int dz = -r; dz <= r; dz++)
            {
                final int nx = i + dx;
                final int nz = j + dz;
                if (nx >= 0 && nz >= 0 && nx < tree.length && nz < tree[0].length && tree[nx][nz])
                {
                    return true;
                }
            }
        }
        return false;
    }
}
