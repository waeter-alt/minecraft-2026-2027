package fr.kodistan.interregne.cite.decor;

import fr.kodistan.interregne.cite.CitePlan;
import fr.kodistan.interregne.cite.build.Brush;
import fr.kodistan.interregne.cite.build.Canvas;
import fr.kodistan.interregne.cite.build.CiteRegistry;
import fr.kodistan.interregne.cite.build.CiteStructure;
import fr.kodistan.interregne.cite.build.Palettes;
import fr.kodistan.interregne.cite.build.Site;
import fr.kodistan.interregne.cite.maisons.MaisonColombages;
import net.minecraft.core.Direction;
import net.minecraft.world.level.block.BeehiveBlock;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.CarvedPumpkinBlock;
import net.minecraft.world.level.block.CropBlock;
import net.minecraft.world.level.block.LanternBlock;
import net.minecraft.world.level.block.RotatedPillarBlock;
import net.minecraft.world.level.block.state.BlockState;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

/**
 * The "zone libre" terraces of the plan, where the players' huts will stand: the city builds no house there, but it does
 * not leave a lawn. Paved lanes in a grid cut the terrace into plots of 27 x 19 blocks, hedged along the streets, lit,
 * with benches; a wood of trees thickens along the terrace edges. Plots are, about one time in six, left bare (grass, flowers, a corner post),
 * mostly meant for a pair of town houses, and otherwise given a pretty use: a lily pond
 * under a willow, an orchard, a flower meadow with a gazebo, a birch grove, a kitchen garden, a sheep pen.
 * Of the house plots, only one in three keeps its houses (Duncan, 2026-12-08: the quarters must leave room for the huts):
 * the others become hut plots, flat grass with a corner post, no tree on them or next to them.
 */
public final class ZonesLibres implements CiteStructure
{
    public static final String ID = "zone_libre_verte";

    private static final int PX   = 30;
    private static final int PZ   = 22;
    private static final int LANE = 3;
    private static final int CW   = PX - LANE;
    private static final int CD   = PZ - LANE;

    private static final int BARE = -1;
    static final int HOUSES = 6;
    /** A house plot left free for a player's hut: flat grass, a corner post, nothing growing on it. */
    static final int HUT_PLOT = 7;

    private final MaisonColombages house = new MaisonColombages();

    /** A tree's pruning looks five blocks round it: two trees closer than this would cut each other's leaves loose. */
    private static final int TREE_GAP = 9;

    public static void register(final CiteRegistry r)
    {
        r.structure(ID, CiteRegistry.DECOR, new ZonesLibres());
        r.kind("zone_libre", ID);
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

    /**
     * Chessboard distance of every cell to the nearest cell that is not free (0 for those, the grid's border counts as not
     * free), so a column with distance k has k - 1 free columns all around it.
     */
    static int[][] distances(final boolean[][] free)
    {
        final int w = free.length;
        final int d = free[0].length;
        final int[][] out = new int[w][d];
        for (int x = 0; x < w; x++)
        {
            for (int z = 0; z < d; z++)
            {
                out[x][z] = free[x][z] ? 1 << 20 : 0;
            }
        }
        for (int x = 0; x < w; x++)
        {
            for (int z = 0; z < d; z++)
            {
                if (out[x][z] > 0)
                {
                    out[x][z] = Math.min(out[x][z], 1 + Math.min(Math.min(at(out, x - 1, z), at(out, x, z - 1)), Math.min(at(out, x - 1, z - 1), at(out, x + 1, z - 1))));
                }
            }
        }
        for (int x = w - 1; x >= 0; x--)
        {
            for (int z = d - 1; z >= 0; z--)
            {
                if (out[x][z] > 0)
                {
                    out[x][z] = Math.min(out[x][z], 1 + Math.min(Math.min(at(out, x + 1, z), at(out, x, z + 1)), Math.min(at(out, x + 1, z + 1), at(out, x - 1, z + 1))));
                }
            }
        }
        return out;
    }

    private static int at(final int[][] a, final int x, final int z)
    {
        return x < 0 || z < 0 || x >= a.length || z >= a[0].length ? 0 : a[x][z];
    }

    /**
     * What the terrace becomes, before anything is drawn: the free columns, their distance to the edge, the lane grid's
     * offset, each plot's kind, and the sort of the house plots (in serpentine order, and those kept).
     */
    record Layout(boolean[][] ok, int[][] edge, int ox, int oz, Map<Long, Integer> plots, List<Long> houses, Set<Long> kept)
    {
        int x0(final long key)
        {
            return ox + (int) (key >> 32) * PX + LANE;
        }

        int z0(final long key)
        {
            return oz + (int) key * PZ + LANE;
        }
    }

    static Layout layout(final Site site)
    {
        final CitePlan plan = site.plan();
        final int w = site.width();
        final int d = site.depth();
        final long seed = site.seed();
        final boolean[][] ok = new boolean[w][d];
        for (int x = 0; x < w; x++)
        {
            for (int z = 0; z < d; z++)
            {
                // The access lanes of the plan cross the zone: three blocks clear of them, so no hedge, tree or house closes them
                ok[x][z] = site.inside(x, z) && site.roadDistance(x, z) > 2 && (plan == null || !plan.clearance().reservedNear(site.planX(x, z), site.planZ(x, z), 3));
            }
        }
        final int[][] edge = distances(ok);
        final int ox = (int) Math.floorMod(seed, (long) PX);
        final int oz = (int) Math.floorMod(seed >> 8, (long) PZ);

        // Which plots are dressed, found once per plot
        final Map<Long, Integer> plots = new HashMap<>();
        for (int x = 0; x < w; x++)
        {
            for (int z = 0; z < d; z++)
            {
                if (ok[x][z] && !lane(x, z, ox, oz))
                {
                    final int cx = Math.floorDiv(x - ox, PX);
                    final int cz = Math.floorDiv(z - oz, PZ);
                    plots.computeIfAbsent(key(cx, cz), k -> kind(edge, seed, cx, cz, ox, oz));
                }
            }
        }

        // One house plot in three keeps its houses. Only the plots where a house really fits are sorted: the cut ones carry
        // most of the houses of these narrow terraces (7 whole house plots out of the six terraces on 2026-12-08), but a cut
        // plot with no room for a house, once "kept", left a whole street without a roof (terrace y78). Those stay bare
        final List<Long> houses = new ArrayList<>();
        for (final Map.Entry<Long, Integer> plot : plots.entrySet())
        {
            if (plot.getValue() == HOUSES)
            {
                final int cx = (int) (plot.getKey() >> 32);
                final int cz = (int) (long) plot.getKey();
                if (housable(ok, edge, ox + cx * PX + LANE, oz + cz * PZ + LANE))
                {
                    houses.add(plot.getKey());
                }
                else
                {
                    plot.setValue(BARE);
                }
            }
        }
        houses.sort(Comparator.<Long>comparingInt(k -> (int) (long) k).thenComparingInt(k -> (int) (k >> 32)));
        final Set<Long> kept = keep(site, houses, ox, oz, seed);
        // Every plot given back is a hut plot, cut ones too: left bare, they would fill with the edge wood's trees
        for (final long k : houses)
        {
            if (!kept.contains(k))
            {
                plots.put(k, HUT_PLOT);
            }
        }
        return new Layout(ok, edge, ox, oz, plots, List.copyOf(houses), Set.copyOf(kept));
    }

    /**
     * Which house plots keep their houses: one in three, rounded, at least one. Sorting the plots in a serpentine and taking
     * every third one (2026-12-08) left the houses wherever the count fell, often on corner plots cut by the terrace's edge,
     * and the street the players walk had one side all grass. Here the plots are picked one by one, in checkerboard: a plot
     * never stands next to a kept one in its row, is two plots from every kept one when it can, else only touches them by a
     * corner; then a street (row of plots) with no kept plot yet, the longest first, so every lane gets houses; then the
     * plot closest to a road of the plan, the one seen from the street.
     */
    private static Set<Long> keep(final Site site, final List<Long> houses, final int ox, final int oz, final long seed)
    {
        final int want = houses.isEmpty() ? 0 : Math.max(1, Math.round(houses.size() / 3f));
        final Map<Long, Double> front = new HashMap<>();
        for (final long k : houses)
        {
            front.put(k, frontage(site, ox + (int) (k >> 32) * PX + LANE, oz + (int) k * PZ + LANE));
        }
        final Map<Integer, Integer> rowSize = new HashMap<>();
        for (final long k : houses)
        {
            rowSize.merge((int) k, 1, Integer::sum);
        }
        final Set<Long> kept = new HashSet<>();
        final Set<Integer> keptRows = new HashSet<>();
        while (kept.size() < want)
        {
            Long best = null;
            int bestSpread = -1;
            int bestRow = 0;
            double bestFront = 0;
            long bestTie = 0;
            for (final long k : houses)
            {
                final int cx = (int) (k >> 32);
                final int cz = (int) k;
                if (kept.contains(k) || kept.contains(key(cx - 1, cz)) || kept.contains(key(cx + 1, cz)))
                {
                    continue;
                }
                // 4: two plots away or more, 3: a corner touches, 2: a side touches
                int spread = 4;
                for (final long o : kept)
                {
                    final int dx = Math.abs((int) (o >> 32) - cx);
                    final int dz = Math.abs((int) o - cz);
                    spread = Math.min(spread, Math.max(dx, dz) >= 2 ? 4 : dx == 1 && dz == 1 ? 3 : 2);
                }
                final int row = keptRows.contains(cz) ? 0 : rowSize.get(cz);
                final double f = front.get(k);
                final long tie = Long.rotateLeft(k * 0x9E3779B97F4A7C15L ^ seed, 17);
                if (best == null || spread > bestSpread
                  || spread == bestSpread && (row > bestRow
                  || row == bestRow && (f < bestFront || f == bestFront && tie < bestTie)))
                {
                    best = k;
                    bestSpread = spread;
                    bestRow = row;
                    bestFront = f;
                    bestTie = tie;
                }
            }
            if (best == null)
            {
                break;
            }
            kept.add(best);
            keptRows.add((int) (long) best);
        }
        return kept;
    }

    /** Distance from a plot to the nearest road of the plan, measured on a ring four blocks round it, past its lanes. */
    private static double frontage(final Site site, final int x0, final int z0)
    {
        double best = Double.MAX_VALUE;
        for (int i = -4; i <= CW + 4; i += 2)
        {
            best = Math.min(best, Math.min(site.roadDistance(x0 + i, z0 - 4), site.roadDistance(x0 + i, z0 + CD + 4)));
        }
        for (int i = -4; i <= CD + 4; i += 2)
        {
            best = Math.min(best, Math.min(site.roadDistance(x0 - 4, z0 + i), site.roadDistance(x0 + CW + 4, z0 + i)));
        }
        return Math.max(0, best);
    }

    @Override
    public void build(final Site site)
    {
        final Canvas c = site.canvas();
        final int w = site.width();
        final int d = site.depth();
        final long seed = site.seed();
        final Layout layout = layout(site);
        final boolean[][] ok = layout.ok();
        final int[][] edge = layout.edge();
        final int ox = layout.ox();
        final int oz = layout.oz();
        final Map<Long, Integer> plots = layout.plots();

        for (int x = 0; x < w; x++)
        {
            for (int z = 0; z < d; z++)
            {
                if (!ok[x][z])
                {
                    continue;
                }
                final int g = site.ground(x, z);
                c.set(x, g, z, Blocks.GRASS_BLOCK.defaultBlockState());
                final boolean lane = lane(x, z, ox, oz);
                if (lane)
                {
                    pave(c, seed, x, g, z);
                    if (edge[x][z] >= 3 && laneEdge(ok, x, z, ox, oz) && Math.floorMod(x * 7 + z * 13, 23) == 0)
                    {
                        post(c, x, g, z);
                    }
                }
                else if (edge[x][z] == 1)
                {
                    c.set(x, g + 1, z, Brush.noise(seed + 2, x, g, z) < 0.18 ? Mats.FEUILLES_AZALEE.get() : Mats.HAIE.get());
                }
            }
        }

        for (final Map.Entry<Long, Integer> plot : plots.entrySet())
        {
            final int cx = (int) (plot.getKey() >> 32);
            final int cz = (int) (long) plot.getKey();
            final int x0 = ox + cx * PX + LANE;
            final int z0 = oz + cz * PZ + LANE;
            switch (plot.getValue())
            {
                case 0 -> pond(site, c, x0, z0, seed);
                case 1 -> orchard(site, c, x0, z0, seed);
                case 2 -> meadow(site, c, x0, z0, seed);
                case 3 -> grove(site, c, x0, z0, seed);
                case 4 -> kitchenGarden(site, c, x0, z0, seed);
                case 5 -> pen(site, c, x0, z0, seed);
                case HOUSES ->
                {
                    if (!houses(site, c, ok, edge, x0, z0, seed, plot.getKey()))
                    {
                        bare(site, c, ok, edge, x0, z0, seed);
                    }
                }
                case HUT_PLOT -> hutPlot(site, c, ok, edge, x0, z0);
                default -> bare(site, c, ok, edge, x0, z0, seed);
            }
        }

        wood(site, c, ok, edge, plots, ox, oz, seed);
    }

    private static long key(final int cx, final int cz)
    {
        return (long) cx << 32 | (cz & 0xFFFFFFFFL);
    }

    private static boolean lane(final int x, final int z, final int ox, final int oz)
    {
        return Math.floorMod(x - ox, PX) < LANE || Math.floorMod(z - oz, PZ) < LANE;
    }

    private static boolean laneEdge(final boolean[][] ok, final int x, final int z, final int ox, final int oz)
    {
        for (final Direction dir : Direction.Plane.HORIZONTAL)
        {
            final int nx = x + dir.getStepX();
            final int nz = z + dir.getStepZ();
            if (nx < 0 || nz < 0 || nx >= ok.length || nz >= ok[0].length || !ok[nx][nz] || !lane(nx, nz, ox, oz))
            {
                return true;
            }
        }
        return false;
    }

    /**
     * What a plot is: a pretty use when the whole plot, with three blocks of margin, stands inside the zone and the dice
     * say so, else bare.
     */
    private static int kind(final int[][] edge, final long seed, final int cx, final int cz, final int ox, final int oz)
    {
        final int x0 = ox + cx * PX + LANE;
        final int z0 = oz + cz * PZ + LANE;
        final double n = Brush.noise(seed + 77, cx, 0, cz);
        if (n < 0.18)
        {
            return BARE;
        }
        // Most plots are for a pair of town houses (the district must read as a town, not a lawn); the rest keep a pretty use.
        // A plot cut by the terrace's edge is a house plot too: layout() makes it bare when no house fits on it
        if (!whole(edge, cx, cz, ox, oz) || n < 0.76)
        {
            return HOUSES;
        }
        return Math.min(5, (int) ((n - 0.76) / 0.24 * 6));
    }

    /** Whether the whole plot, with three blocks of margin, stands inside the zone. */
    private static boolean whole(final int[][] edge, final int cx, final int cz, final int ox, final int oz)
    {
        final int x0 = ox + cx * PX + LANE;
        final int z0 = oz + cz * PZ + LANE;
        for (int x = x0; x < x0 + CW; x++)
        {
            for (int z = z0; z < z0 + CD; z++)
            {
                if (at(edge, x, z) < 4)
                {
                    return false;
                }
            }
        }
        return true;
    }

    /**
     * A house plot given back to the players' huts: the whole plot levelled in grass at the terrace's ground, nothing on
     * it but the lantern post on its north-west corner, so a hut's blueprint goes down on it as it is. The paved lanes of
     * the grid run all round it.
     */
    private static void hutPlot(final Site site, final Canvas c, final boolean[][] ok, final int[][] edge, final int x0, final int z0)
    {
        final int level = hutLevel(site, ok, x0, z0);
        for (int x = x0; x < x0 + CW; x++)
        {
            for (int z = z0; z < z0 + CD; z++)
            {
                if (x < 0 || z < 0 || x >= ok.length || z >= ok[0].length || !ok[x][z])
                {
                    continue;
                }
                final int g = site.ground(x, z);
                for (int y = g + 1; y < level; y++)
                {
                    c.set(x, y, z, Blocks.DIRT.defaultBlockState());
                }
                if (g > level)
                {
                    c.clear(x, level + 1, z, x, g, z);
                }
                c.set(x, level, z, Blocks.GRASS_BLOCK.defaultBlockState());
            }
        }
        if (x0 >= 0 && z0 >= 0 && x0 < ok.length && z0 < ok[0].length && ok[x0][z0] && edge[x0][z0] >= 3)
        {
            post(c, x0, level, z0);
        }
    }

    /** The ground most of a hut plot's free columns stand on (a plot cut by the terrace's edge may have its centre off the terrace). */
    static int hutLevel(final Site site, final boolean[][] ok, final int x0, final int z0)
    {
        final Map<Integer, Integer> counts = new HashMap<>();
        for (int x = Math.max(0, x0); x < Math.min(ok.length, x0 + CW); x++)
        {
            for (int z = Math.max(0, z0); z < Math.min(ok[0].length, z0 + CD); z++)
            {
                if (ok[x][z])
                {
                    counts.merge(site.ground(x, z), 1, Integer::sum);
                }
            }
        }
        return counts.entrySet().stream().max(Map.Entry.<Integer, Integer>comparingByValue().thenComparing(Map.Entry.comparingByKey()))
          .map(Map.Entry::getKey).orElse(site.y());
    }

    /**
     * Two town houses side by side on the plot's lane side, doors on the south lane, a flowery yard behind. A house whose
     * lot does not stand whole inside the zone is skipped; false when neither fits.
     */
    private boolean houses(final Site site, final Canvas c, final boolean[][] ok, final int[][] edge, final int x0, final int z0, final long seed, final long key)
    {
        final java.util.Random r = new java.util.Random(seed * 131 + key);
        final int depth = Math.min(CD, MaisonColombages.MIN_D + r.nextInt(5) + 1);
        final int w1 = 12 + r.nextInt(3);
        final int w2 = Math.min(MaisonColombages.MAX_W, CW - w1 - 1);
        int built = 0;
        int freeX = x0;
        int minLotZ = z0 + CD;
        for (int i = 0; i < 2; i++)
        {
            // Preferred size first; a lot that does not fit slides along the plot, shrinks, or stands back from the lane
            final int want = i == 0 ? w1 : w2;
            int bx = -1;
            int bz = 0;
            int bw = 0;
            int bd = 0;
            search:
            for (int w = want; w >= MaisonColombages.MIN_W; w--)
            {
                for (int dd = depth; dd >= MaisonColombages.MIN_D; dd--)
                {
                    for (int back = 0; back <= 4; back++)
                    {
                        for (int lx = freeX; lx + w <= x0 + CW; lx++)
                        {
                            final int lz = z0 + CD - dd - back;
                            if (lz >= z0 && lotFree(ok, edge, lx, lz, w, dd))
                            {
                                bx = lx;
                                bz = lz;
                                bw = w;
                                bd = dd;
                                break search;
                            }
                        }
                    }
                }
            }
            if (bx < 0)
            {
                continue;
            }
            for (int x = bx; x < bx + bw; x++)
            {
                for (int z = bz + bd; z < z0 + CD; z++)
                {
                    if (x >= 0 && z >= 0 && x < ok.length && z < ok[0].length && ok[x][z])
                    {
                        pave(c, seed, x, site.ground(x, z), z);
                    }
                }
            }
            house.build(site.lot(bx, bz, bw, bd, Direction.SOUTH, seed * 31 + key + i * 7919L, "maison-" + bx + "-" + bz));
            built++;
            freeX = bx + bw + 1;
            minLotZ = Math.min(minLotZ, bz);
        }
        final int lotZ = minLotZ;
        // Yard behind: flowers, a bush or a tree, the light of a lantern post
        for (int x = x0; x < x0 + CW; x++)
        {
            for (int z = z0; z < lotZ; z++)
            {
                if (x < 0 || z < 0 || x >= ok.length || z >= ok[0].length || !ok[x][z] || edge[x][z] < 2)
                {
                    continue;
                }
                final int g = site.ground(x, z);
                final double n = Brush.noise(seed + 9, x, g, z);
                if (n < 0.12)
                {
                    c.setIfAir(x, g + 1, z, Brush.flower(seed, x, g, z));
                }
                else if (n < 0.2)
                {
                    c.setIfAir(x, g + 1, z, Mats.HAIE.get());
                }
            }
        }
        return built > 0;
    }

    /**
     * Whether houses() finds a lot for at least one house on the plot: its smallest lot, at every place its search tries.
     * The plots kept for houses are taken among these, so a kept plot always shows a roof.
     */
    static boolean housable(final boolean[][] ok, final int[][] edge, final int x0, final int z0)
    {
        for (int back = 0; back <= 4; back++)
        {
            final int lz = z0 + CD - MaisonColombages.MIN_D - back;
            for (int lx = x0; lx + MaisonColombages.MIN_W <= x0 + CW; lx++)
            {
                if (lz >= z0 && lotFree(ok, edge, lx, lz, MaisonColombages.MIN_W, MaisonColombages.MIN_D))
                {
                    return true;
                }
            }
        }
        return false;
    }

    private static boolean lotFree(final boolean[][] ok, final int[][] edge, final int x0, final int z0, final int w, final int d)
    {
        for (int x = x0; x < x0 + w; x++)
        {
            for (int z = z0; z < z0 + d; z++)
            {
                if (x < 0 || z < 0 || x >= ok.length || z >= ok[0].length || !ok[x][z] || edge[x][z] < 2)
                {
                    return false;
                }
            }
        }
        return true;
    }

    private static void pave(final Canvas c, final long seed, final int x, final int g, final int z)
    {
        final double n = Brush.noise(seed, x, g, z);
        c.set(x, g, z, n < 0.5 ? Palettes.PAVE.get() : n < 0.7 ? Blocks.MOSSY_COBBLESTONE.defaultBlockState() : n < 0.85 ? Blocks.ANDESITE.defaultBlockState()
          : Blocks.GRAVEL.defaultBlockState());
    }

    private static void post(final Canvas c, final int x, final int g, final int z)
    {
        c.set(x, g + 1, z, Palettes.RAMBARDE.get());
        c.set(x, g + 2, z, Palettes.RAMBARDE.get());
        final BlockState lantern = Palettes.LANTERNE.get();
        c.set(x, g + 3, z, lantern.hasProperty(LanternBlock.HANGING) ? lantern.setValue(LanternBlock.HANGING, false) : lantern);
    }

    /**
     * A bare plot, kept clear for a hut: grass with a few flowers and tufts, a post with a lantern on its north-west corner,
     * a bench now and then on its edge facing the lane.
     */
    private static void bare(final Site site, final Canvas c, final boolean[][] ok, final int[][] edge, final int x0, final int z0, final long seed)
    {
        for (int x = x0; x < x0 + CW; x++)
        {
            for (int z = z0; z < z0 + CD; z++)
            {
                if (x < 0 || z < 0 || x >= ok.length || z >= ok[0].length || !ok[x][z] || edge[x][z] < 2)
                {
                    continue;
                }
                final int g = site.ground(x, z);
                final double n = Brush.noise(seed + 5, x, g, z);
                if (n < 0.05)
                {
                    c.setIfAir(x, g + 1, z, Brush.flower(seed, x, g, z));
                }
                else if (n < 0.2)
                {
                    c.setIfAir(x, g + 1, z, Blocks.SHORT_GRASS.defaultBlockState());
                }
            }
        }
        if (x0 >= 0 && z0 >= 0 && x0 < ok.length && z0 < ok[0].length && ok[x0][z0] && edge[x0][z0] >= 3)
        {
            post(c, x0, site.ground(x0, z0), z0);
        }
    }

    private static int g(final Site site, final int x, final int z)
    {
        return site.ground(x, z);
    }

    /**
     * A lily pond with a stone rim, a willow at one end, a bench on the bank.
     */
    private static void pond(final Site site, final Canvas c, final int x0, final int z0, final long seed)
    {
        final int mx = x0 + 12;
        final int mz = z0 + 8;
        for (int x = x0; x < x0 + CW; x++)
        {
            for (int z = z0; z < z0 + CD; z++)
            {
                final int g = g(site, x, z);
                final double dx = (x - mx) / 8.0;
                final double dz = (z - mz) / 5.0;
                final double r2 = dx * dx + dz * dz + 0.25 * (Brush.noise(seed, x, g, z) - 0.5);
                if (r2 <= 1)
                {
                    c.set(x, g, z, Blocks.WATER.defaultBlockState());
                    c.set(x, g - 1, z, Blocks.CLAY.defaultBlockState());
                    if (Brush.noise(seed + 1, x, g, z) < 0.22)
                    {
                        c.set(x, g + 1, z, Blocks.LILY_PAD.defaultBlockState());
                    }
                }
                else if (r2 <= 1.5)
                {
                    final double n = Brush.noise(seed + 2, x, g, z);
                    c.set(x, g, z, n < 0.4 ? Blocks.MOSSY_COBBLESTONE.defaultBlockState() : n < 0.6 ? Blocks.MUD.defaultBlockState() : Blocks.GRASS_BLOCK.defaultBlockState());
                    if (n > 0.75)
                    {
                        c.set(x, g + 1, z, Brush.flower(seed, x, g, z));
                    }
                }
                else if (Brush.noise(seed + 3, x, g, z) < 0.12)
                {
                    c.set(x, g + 1, z, Brush.flower(seed, x, g, z));
                }
            }
        }
        Trees.willow(c, x0 + 23, g(site, x0 + 23, z0 + 5), z0 + 5, seed + 9);
        final int bz = z0 + 16;
        c.set(mx - 2, g(site, mx - 2, bz) + 1, bz, Mats.BANC.facing(Direction.NORTH));
        c.set(mx + 2, g(site, mx + 2, bz) + 1, bz, Mats.BANC.facing(Direction.NORTH));
        c.set(mx, g(site, mx, bz) + 1, bz, Mats.JARDINIERE.facing(Direction.NORTH));
    }

    /**
     * Rows of blossoming trees in grass thick with flowers, crates of apples, two hives.
     */
    private static void orchard(final Site site, final Canvas c, final int x0, final int z0, final long seed)
    {
        for (int x = x0; x < x0 + CW; x++)
        {
            for (int z = z0; z < z0 + CD; z++)
            {
                final int g = g(site, x, z);
                final double n = Brush.noise(seed + 4, x, g, z);
                if (n < 0.25)
                {
                    c.setIfAir(x, g + 1, z, Brush.flower(seed, x, g, z));
                }
                else if (n < 0.4)
                {
                    c.setIfAir(x, g + 1, z, Blocks.SHORT_GRASS.defaultBlockState());
                }
            }
        }
        for (int i = 0; i < 4; i++)
        {
            for (int j = 0; j < 2; j++)
            {
                final int tx = x0 + 4 + i * 6 + (j == 1 ? 3 : 0);
                final int tz = z0 + 4 + j * 9;
                Trees.blossom(c, tx, g(site, tx, tz), tz, seed + i * 31 + j);
            }
        }
        final int bx = x0 + 13;
        final int bz = z0 + 16;
        c.set(bx, g(site, bx, bz) + 1, bz, Mats.CAISSE_POMMES.get());
        c.set(bx + 1, g(site, bx + 1, bz) + 1, bz, Mats.CAISSE_POMMES.get());
        c.set(bx, g(site, bx, bz) + 2, bz, Mats.CAISSE_POMMES.get());
        for (final int hx : new int[] {x0 + 1, x0 + 25})
        {
            final int hz = z0 + 9;
            c.set(hx, g(site, hx, hz) + 1, hz, Palettes.RAMBARDE.get());
            c.set(hx, g(site, hx, hz) + 2, hz, Blocks.BEEHIVE.defaultBlockState().setValue(BeehiveBlock.FACING, hx < x0 + 13 ? Direction.EAST : Direction.WEST));
        }
    }

    /**
     * A meadow of wild flowers and azalea bushes round a small gazebo with a bench, two hives at the foot of a hedge.
     */
    private static void meadow(final Site site, final Canvas c, final int x0, final int z0, final long seed)
    {
        final int mx = x0 + 13;
        final int mz = z0 + 9;
        for (int x = x0; x < x0 + CW; x++)
        {
            for (int z = z0; z < z0 + CD; z++)
            {
                final int g = g(site, x, z);
                final double n = Brush.noise(seed + 6, x, g, z);
                if (Math.abs(x - mx) <= 3 && Math.abs(z - mz) <= 3)
                {
                    c.set(x, g, z, Brush.noise(seed, x, g, z) < 0.5 ? Palettes.PAVE.get() : Blocks.MOSSY_COBBLESTONE.defaultBlockState());
                }
                else if (n < 0.5)
                {
                    c.setIfAir(x, g + 1, z, Brush.flower(seed + (x / 4) * 3 + (z / 4), x, g, z));
                }
                else if (n < 0.56)
                {
                    c.setIfAir(x, g + 1, z, Mats.FEUILLES_AZALEE.get());
                }
                else if (n < 0.66)
                {
                    c.setIfAir(x, g + 1, z, Blocks.SHORT_GRASS.defaultBlockState());
                }
            }
        }
        final int g = g(site, mx, mz);
        for (final int sx : new int[] {-2, 2})
        {
            for (final int sz : new int[] {-2, 2})
            {
                for (int y = 1; y <= 3; y++)
                {
                    c.set(mx + sx, g + y, mz + sz, Palettes.RAMBARDE.get());
                }
            }
        }
        for (int dx = -2; dx <= 2; dx++)
        {
            for (int dz = -2; dz <= 2; dz++)
            {
                c.set(mx + dx, g + 4, mz + dz, Palettes.TUILE_ROUGE.slab().slab(false));
            }
        }
        c.set(mx, g + 3, mz, Blocks.LANTERN.defaultBlockState().setValue(LanternBlock.HANGING, true));
        c.set(mx, g + 1, mz - 1, Mats.BANC.facing(Direction.SOUTH));
        c.set(mx, g + 1, mz + 1, Mats.BANC.facing(Direction.NORTH));
        for (final int hx : new int[] {x0 + 3, x0 + 23})
        {
            final int hz = z0 + 15;
            c.set(hx, g(site, hx, hz) + 1, hz, Palettes.RAMBARDE.get());
            c.set(hx, g(site, hx, hz) + 2, hz, Blocks.BEEHIVE.defaultBlockState().setValue(BeehiveBlock.FACING, Direction.NORTH));
        }
    }

    /**
     * Birches and oaks round a clearing with a stump table, a fallen log, ferns and mushrooms.
     */
    private static void grove(final Site site, final Canvas c, final int x0, final int z0, final long seed)
    {
        final int mx = x0 + 13;
        final int mz = z0 + 9;
        for (int x = x0; x < x0 + CW; x++)
        {
            for (int z = z0; z < z0 + CD; z++)
            {
                final int g = g(site, x, z);
                if (Math.hypot(x - mx, z - mz) <= 3.5)
                {
                    c.set(x, g, z, Blocks.COARSE_DIRT.defaultBlockState());
                    continue;
                }
                final double n = Brush.noise(seed + 8, x, g, z);
                if (n < 0.14)
                {
                    c.setIfAir(x, g + 1, z, Blocks.FERN.defaultBlockState());
                }
                else if (n < 0.2)
                {
                    c.setIfAir(x, g + 1, z, Brush.noise(seed + 9, x, g, z) < 0.5 ? Blocks.RED_MUSHROOM.defaultBlockState() : Blocks.BROWN_MUSHROOM.defaultBlockState());
                }
                else if (n < 0.32)
                {
                    c.setIfAir(x, g + 1, z, Blocks.SHORT_GRASS.defaultBlockState());
                }
            }
        }
        final int[][] spots = {{4, 4}, {15, 3}, {25, 5}, {9, 15}, {20, 15}};
        int i = 0;
        for (final int[] s : spots)
        {
            final int tx = x0 + s[0];
            final int tz = z0 + s[1];
            final int g = g(site, tx, tz);
            if (i++ % 2 == 0)
            {
                Trees.poplar(c, tx, g, tz, seed + tx * 7 + tz);
            }
            else
            {
                Trees.round(c, tx, g, tz, seed + tx * 7 + tz, 4, 2.8, Mats.FEUILLES_CHENE, Blocks.OAK_LOG.defaultBlockState());
            }
        }
        final int g = g(site, mx, mz);
        c.set(mx, g + 1, mz, Blocks.OAK_LOG.defaultBlockState());
        c.set(mx, g + 2, mz, Blocks.LANTERN.defaultBlockState());
        c.set(mx - 3, g + 1, mz + 1, Blocks.OAK_LOG.defaultBlockState().setValue(RotatedPillarBlock.AXIS, Direction.Axis.Z));
        c.set(mx - 3, g + 1, mz + 2, Blocks.OAK_LOG.defaultBlockState().setValue(RotatedPillarBlock.AXIS, Direction.Axis.Z));
        c.set(mx + 2, g + 1, mz - 2, Mats.BANC.facing(Direction.WEST));
    }

    /**
     * Beds of ripe crops between water ditches, a scarecrow, hay and a compost barrel.
     */
    private static void kitchenGarden(final Site site, final Canvas c, final int x0, final int z0, final long seed)
    {
        final BlockState[] crops = {Blocks.WHEAT.defaultBlockState(), Blocks.CARROTS.defaultBlockState(), Blocks.POTATOES.defaultBlockState(), Blocks.WHEAT.defaultBlockState()};
        for (int z = z0 + 2; z < z0 + CD - 3; z++)
        {
            final int row = (z - z0 - 2) % 5;
            for (int x = x0 + 2; x < x0 + CW - 2; x++)
            {
                final int g = g(site, x, z);
                if (row == 2)
                {
                    c.set(x, g, z, Blocks.WATER.defaultBlockState());
                    c.set(x, g - 1, z, Blocks.CLAY.defaultBlockState());
                }
                else
                {
                    c.set(x, g, z, Blocks.FARMLAND.defaultBlockState().setValue(net.minecraft.world.level.block.FarmBlock.MOISTURE, 7));
                    c.set(x, g + 1, z, crops[((z - z0) / 5 + (x - x0) / 9) % crops.length].setValue(CropBlock.AGE, 7));
                }
            }
        }
        // The fenced plot's edge
        for (int x = x0 + 1; x < x0 + CW - 1; x++)
        {
            for (final int z : new int[] {z0 + 1, z0 + CD - 2})
            {
                if (!(z > z0 + 2 && Math.abs(x - (x0 + 13)) <= 1))
                {
                    c.set(x, g(site, x, z) + 1, z, Palettes.RAMBARDE.get());
                }
            }
        }
        for (int z = z0 + 1; z < z0 + CD - 1; z++)
        {
            for (final int x : new int[] {x0 + 1, x0 + CW - 2})
            {
                c.set(x, g(site, x, z) + 1, z, Palettes.RAMBARDE.get());
            }
        }
        // The gap at the south gate is a path
        for (int x = x0 + 12; x <= x0 + 14; x++)
        {
            for (int z = z0 + CD - 3; z <= z0 + CD - 2; z++)
            {
                final int g = g(site, x, z);
                c.set(x, g, z, Blocks.DIRT_PATH.defaultBlockState());
                c.clear(x, g + 1, z, x, g + 2, z);
            }
        }
        final int sx = x0 + 13;
        final int sz = z0 + 7;
        final int g = g(site, sx, sz);
        c.set(sx, g, sz, Blocks.DIRT.defaultBlockState());
        for (int y = 1; y <= 3; y++)
        {
            c.set(sx, g + y, sz, Palettes.RAMBARDE.get());
        }
        c.set(sx - 1, g + 3, sz, Palettes.RAMBARDE.get());
        c.set(sx + 1, g + 3, sz, Palettes.RAMBARDE.get());
        c.set(sx, g + 2, sz + 0, Blocks.HAY_BLOCK.defaultBlockState());
        c.set(sx, g + 4, sz, Blocks.CARVED_PUMPKIN.defaultBlockState().setValue(CarvedPumpkinBlock.FACING, Direction.SOUTH));
        final int hx = x0 + CW - 3;
        final int hz = z0 + CD - 2;
        c.set(hx, g(site, hx, hz) + 1, hz, Blocks.HAY_BLOCK.defaultBlockState());
        c.set(hx - 1, g(site, hx - 1, hz) + 1, hz, Blocks.BARREL.defaultBlockState());
    }

    /**
     * A fenced pen of sheep in a pasture, with hay, a water trough and a shed roof of tiles on posts.
     */
    private static void pen(final Site site, final Canvas c, final int x0, final int z0, final long seed)
    {
        final int xa = x0 + 3;
        final int xb = x0 + CW - 4;
        final int za = z0 + 2;
        final int zb = z0 + CD - 3;
        for (int x = x0; x < x0 + CW; x++)
        {
            for (int z = z0; z < z0 + CD; z++)
            {
                final int g = g(site, x, z);
                final boolean inside = x > xa && x < xb && z > za && z < zb;
                final double n = Brush.noise(seed + 10, x, g, z);
                if (inside ? n < 0.1 : n < 0.22)
                {
                    c.setIfAir(x, g + 1, z, inside ? Blocks.SHORT_GRASS.defaultBlockState() : Brush.flower(seed, x, g, z));
                }
                if (x >= xa && x <= xb && z >= za && z <= zb && (x == xa || x == xb || z == za || z == zb) && !(z == zb && Math.abs(x - (x0 + 13)) <= 1))
                {
                    c.set(x, g + 1, z, Palettes.RAMBARDE.get());
                }
            }
        }
        for (int i = 0; i < 3; i++)
        {
            final int sx = x0 + 8 + i * 5;
            final int sz = z0 + 6 + (i % 2) * 3;
            site.animal(sx, g(site, sx, sz) + 1, sz, "minecraft:sheep", "mouton-" + site.seed() % 997 + "-" + x0 + "-" + z0 + "-" + i);
        }
        // Shed in the pen's north-east corner: four posts, a tile roof, hay under it
        final int px = xb - 4;
        final int pz = za + 1;
        final int g = g(site, px, pz);
        for (final int dx : new int[] {0, 3})
        {
            for (final int dz : new int[] {0, 3})
            {
                for (int y = 1; y <= 3; y++)
                {
                    c.set(px + dx, g + y, pz + dz, Palettes.RAMBARDE.get());
                }
            }
        }
        for (int dx = -1; dx <= 4; dx++)
        {
            for (int dz = -1; dz <= 4; dz++)
            {
                c.set(px + dx, g + 4, pz + dz, Palettes.TUILE_ROUGE.slab().slab(false));
            }
        }
        c.set(px + 1, g + 1, pz + 1, Blocks.HAY_BLOCK.defaultBlockState());
        c.set(px + 2, g + 1, pz + 1, Blocks.HAY_BLOCK.defaultBlockState());
        c.set(px + 1, g + 1, pz + 2, Blocks.WATER_CAULDRON.defaultBlockState());
    }

    /**
     * The wood along the terrace's edges: two rows of trees, four and nine blocks in, thinning at random, never on a lane
     * or over a plot that is dressed.
     */
    private static void wood(final Site site, final Canvas c, final boolean[][] ok, final int[][] edge, final Map<Long, Integer> plots, final int ox, final int oz, final long seed)
    {
        final boolean[][] taken = new boolean[ok.length][ok[0].length];
        for (int x = 0; x < ok.length; x++)
        {
            for (int z = 0; z < ok[0].length; z++)
            {
                final int e = edge[x][z];
                if (!ok[x][z] || (e != 4 && e != 5 && e != 9) || lane(x, z, ox, oz))
                {
                    continue;
                }
                final int cx = Math.floorDiv(x - ox, PX);
                final int cz = Math.floorDiv(z - oz, PZ);
                if (plots.getOrDefault(key(cx, cz), BARE) != BARE || Brush.noise(seed + 21, x, 0, z) > 0.2 || near(taken, x, z, TREE_GAP) || dressedNear(plots, x, z, ox, oz))
                {
                    continue;
                }
                taken[x][z] = true;
                final int g = site.ground(x, z);
                final double n = Brush.noise(seed + 22, x, 0, z);
                if (n < 0.4)
                {
                    Trees.round(c, x, g, z, seed + x * 3 + z, 4, 2.8, Mats.FEUILLES_CHENE, Blocks.OAK_LOG.defaultBlockState());
                }
                else if (n < 0.75)
                {
                    Trees.poplar(c, x, g, z, seed + x * 5 + z);
                }
                else
                {
                    Trees.blossom(c, x, g, z, seed + x * 7 + z);
                }
            }
        }
    }

    private static boolean dressedNear(final Map<Long, Integer> plots, final int x, final int z, final int ox, final int oz)
    {
        for (int dx = -TREE_GAP - 1; dx <= TREE_GAP + 1; dx += TREE_GAP + 1)
        {
            for (int dz = -TREE_GAP - 1; dz <= TREE_GAP + 1; dz += TREE_GAP + 1)
            {
                if (plots.getOrDefault(key(Math.floorDiv(x + dx - ox, PX), Math.floorDiv(z + dz - oz, PZ)), BARE) != BARE)
                {
                    return true;
                }
            }
        }
        return false;
    }

    private static boolean near(final boolean[][] taken, final int x, final int z, final int r)
    {
        for (int dx = -r; dx <= r; dx++)
        {
            for (int dz = -r; dz <= r; dz++)
            {
                final int nx = x + dx;
                final int nz = z + dz;
                if (nx >= 0 && nz >= 0 && nx < taken.length && nz < taken[0].length && taken[nx][nz])
                {
                    return true;
                }
            }
        }
        return false;
    }
}
