package fr.kodistan.interregne.cite.rues;

import fr.kodistan.interregne.cite.CiteBounds;
import fr.kodistan.interregne.cite.CiteCirculation;
import fr.kodistan.interregne.cite.CiteCirculation.Path;
import fr.kodistan.interregne.cite.CiteCirculation.Zone;
import fr.kodistan.interregne.cite.CiteClearance;
import fr.kodistan.interregne.cite.CiteWalls.Opening;
import fr.kodistan.interregne.cite.CitePlan;
import fr.kodistan.interregne.cite.CitePlan.Element;
import fr.kodistan.interregne.cite.CitePlan.Geo;
import fr.kodistan.interregne.cite.CitePlan.Line;
import fr.kodistan.interregne.cite.CiteTerrain;
import fr.kodistan.interregne.cite.build.Brush;
import fr.kodistan.interregne.cite.build.Canvas;
import fr.kodistan.interregne.cite.build.CiteRegistry;
import fr.kodistan.interregne.cite.build.CiteStructure;
import fr.kodistan.interregne.cite.build.Palettes;
import fr.kodistan.interregne.cite.build.Site;
import fr.kodistan.interregne.cite.decor.Mats;
import fr.kodistan.interregne.cite.murailles.Rempart;
import com.mojang.logging.LogUtils;
import net.minecraft.core.Direction;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.StairBlock;
import net.minecraft.world.level.block.state.BlockState;

import org.jetbrains.annotations.Nullable;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.HashMap;
import java.util.IdentityHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.WeakHashMap;

/**
 * "rues" layer: the plan's streets paved with cobbles of the kit inside the walls (beaten earth and gravel outside) with
 * a stone kerb, the squares paved in rings and spokes around their centre, and the canals dug as stone channels with
 * quays, bollards and a small stone bridge with parapets every {@link #BRIDGE_EVERY} blocks.
 * <ul>
 *   <li>Where a street climbs by one block, the lower cell takes a stair so the way is walkable without jumping.</li>
 *   <li>A canal keeps one water level per stretch between two bridges; where the ground rises the stretches are
 *   separated by a stone weir hidden under the bridge, so the water never spills into the next, lower one.</li>
 * </ul>
 * With the logical plan (plan-circulation.json): each path is paved by its rank (1 wide cobbles with a gutter of worn
 * stones from 9 blocks, 2 plain cobbles, 3 flagstones), the new squares and the forecourts are paved, the south gutter is
 * one row of water beside the street with no quay, and every declared bridge gets its deck at street level, with parapets
 * along its sides only.
 * Buildings, gates, bridges and the great stair keep their own ground.
 */
public final class Rues implements CiteStructure
{
    public static final String ID = "rues";

    private static final int MIN_X = CiteBounds.MIN_X;
    private static final int MAX_X = CiteBounds.MAX_X;
    private static final int MIN_Z = CiteBounds.MIN_Z;
    private static final int MAX_Z = CiteBounds.MAX_Z;
    private static final int H = MAX_Z - MIN_Z + 1;
    /** Distance along a canal between two bridges. */
    public static final int BRIDGE_EVERY = 24;
    /** Where the first bridge of a canal stands, and how wide the bridge band is along the canal. */
    public static final int BRIDGE_AT = 10;
    public static final int BRIDGE_LEN = 5;
    /** Width of the paved quay on each side of a canal's own stone edge. */
    public static final double QUAY = 3.5;
    /** Plots whose ground belongs to their own structure. */
    private static final Set<String> OWN_GROUND = Set.of("batiment", "porte", "pont", "escalier", "plateforme");

    private static final byte NONE = 0;
    private static final byte ROAD = 1;
    private static final byte TRACK = 2;
    private static final byte PLACE = 3;
    private static final byte CANAL = 4;
    /** A new square or a forecourt of the logical plan: plainly paved. */
    private static final byte CLEARED = 5;

    private Rues()
    {
    }

    public static void register(final CiteRegistry r)
    {
        r.structure(ID, CiteRegistry.RUES, new Rues());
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
        final List<Element> places = plan.elements.stream().filter(e -> e.kind().equals("place")).toList();
        final CiteCirculation circ = plan.circulation;
        final Map<String, Integer> ranks = new HashMap<>();
        if (circ != null)
        {
            for (final Path path : circ.paths)
            {
                ranks.put(path.id(), path.rank());
            }
        }
        final long seed = site.seed();
        final Grid grid = grid(plan);
        final byte[] kind = grid.kind;
        final short[] ground = grid.ground;
        final Line[] canalAt = grid.canalAt;
        final short[] terrainGround = grid.terrainGround;
        final Map<Line, int[]> levels = new IdentityHashMap<>();
        final Map<Line, Gutter> gutters = new IdentityHashMap<>();
        final Rempart rempart = Rempart.of(site);
        for (final Line canal : plan.canals)
        {
            if (isGutter(plan, canal))
            {
                gutters.put(canal, new Gutter(canal, terrain, circ.bridges));
            }
            else
            {
                levels.put(canal, waterLevels(canal, terrain));
            }
        }
        for (int x = MIN_X; x <= MAX_X; x++)
        {
            for (int z = MIN_Z; z <= MAX_Z; z++)
            {
                final int i = index(x, z);
                final int g = ground[i];
                if (g > terrainGround[i] && kind[i] != NONE && kind[i] != CANAL)
                {
                    // A way the plan lifts over a step of the ground: stone under its paving
                    for (int y = terrainGround[i]; y < g; y++)
                    {
                        c.set(x, y, z, Brush.noise(seed, x, y, z) < 0.2 ? Palettes.PIERRE_USEE.get() : Palettes.PIERRE.get());
                    }
                }
                switch (kind[i])
                {
                    case CANAL ->
                    {
                        final Gutter gutter = gutters.get(canalAt[i]);
                        if (gutter != null)
                        {
                            gutter.cell(c, x, z, g, seed);
                        }
                        else
                        {
                            canal(canalAt[i], levels.get(canalAt[i]), bridgeAt(plan, x, z), plan.clearance(), rempart, c, x, z, g, seed);
                        }
                    }
                    case PLACE -> c.set(x, g, z, square(places, seed, x, g, z));
                    case CLEARED ->
                    {
                        c.set(x, g, z, plainSquare(seed, x, g, z));
                        ramp(c, kind, ground, x, z, g, seed);
                    }
                    case ROAD ->
                    {
                        c.set(x, g, z, street(plan, ranks, seed, x, g, z));
                        ramp(c, kind, ground, x, z, g, seed);
                    }
                    case TRACK -> c.set(x, g, z, track(seed, x, g, z));
                    default ->
                    {
                    }
                }
            }
        }
    }

    // ---------------------------------------------------------------------------------------------------------------
    // The street grid, shared with the passes that fit themselves to it (city gate towers, thresholds)

    /** What each cell of the streets is, the level it is paved at, the terrain under it, and the thresholds at the inner walls. */
    public static final class Grid
    {
        final byte[]  kind;
        final short[] ground;
        final short[] terrainGround;
        final Line[]  canalAt;
        public final List<Seuil> seuils;

        Grid(final byte[] kind, final short[] ground, final short[] terrainGround, final Line[] canalAt, final List<Seuil> seuils)
        {
            this.kind = kind;
            this.ground = ground;
            this.terrainGround = terrainGround;
            this.canalAt = canalAt;
            this.seuils = seuils;
        }

        /** The level this cell is paved at, or Integer.MIN_VALUE when the streets draw nothing there (or water). */
        public int level(final int x, final int z)
        {
            final byte k = kindAt(kind, x, z);
            return k == NONE || k == CANAL ? Integer.MIN_VALUE : ground[index(x, z)];
        }

        /** Whether this cell is a canal of the streets. */
        public boolean canal(final int x, final int z)
        {
            return kindAt(kind, x, z) == CANAL;
        }

        /** Whether the streets pave this cell (a road, a square, a forecourt; not a canal). */
        public boolean paved(final int x, final int z)
        {
            final byte k = kindAt(kind, x, z);
            return k == ROAD || k == PLACE || k == CLEARED;
        }
    }

    private static final Map<CitePlan, Grid> GRIDS = Collections.synchronizedMap(new WeakHashMap<>());

    /** The street grid of a plan, computed once per plan object (the gate towers and the thresholds read it before and after the streets). */
    public static Grid grid(final CitePlan plan)
    {
        final Grid known = GRIDS.get(plan);
        if (known != null)
        {
            return known;
        }
        final Grid grid = computeGrid(plan);
        GRIDS.put(plan, grid);
        return grid;
    }

    private static Grid computeGrid(final CitePlan plan)
    {
        final CiteTerrain terrain = new CiteTerrain(plan);
        final List<Element> places = plan.elements.stream().filter(e -> e.kind().equals("place")).toList();
        final List<Element> owned = plan.elements.stream().filter(e -> OWN_GROUND.contains(e.kind())).toList();
        final CiteCirculation circ = plan.circulation;
        final List<Zone> cleared = new ArrayList<>();
        if (circ != null)
        {
            circ.squares.stream().filter(Zone::drawn).forEach(cleared::add);
            circ.cleared.stream().filter(Zone::drawn).forEach(cleared::add);
        }
        final int size = (MAX_X - MIN_X + 1) * H;
        final byte[] kind = new byte[size];
        final short[] ground = new short[size];
        final Line[] canalAt = new Line[size];
        for (int x = MIN_X; x <= MAX_X; x++)
        {
            for (int z = MIN_Z; z <= MAX_Z; z++)
            {
                final double cx = x + 0.5;
                final double cz = z + 0.5;
                final boolean inside = terrain.insideWalls(cx, cz);
                final Line canal = inside ? nearCanal(plan, cx, cz) : null;
                final boolean place = canal == null && inside && within(places, cx, cz);
                final boolean open = canal == null && !place && inZone(cleared, x, z);
                final boolean road = canal == null && !place && !open && (onRoad(plan, cx, cz) || (inside && quay(plan, cx, cz)));
                if ((canal == null && !place && !open && !road) || within(owned, cx, cz) || terrain.water(x, z) != Integer.MIN_VALUE)
                {
                    continue;
                }
                final int i = index(x, z);
                kind[i] = canal != null ? CANAL : place ? PLACE : open ? CLEARED : inside ? ROAD : TRACK;
                ground[i] = (short) terrain.ground(x, z);
                canalAt[i] = canal;
            }
        }
        final short[] terrainGround = ground.clone();
        final List<Seuil> seuils = level(plan, terrain, circ, kind, ground);
        return new Grid(kind, ground, terrainGround, canalAt, seuils);
    }

    static int index(final int x, final int z)
    {
        return (x - MIN_X) * H + (z - MIN_Z);
    }

    static byte kindAt(final byte[] kind, final int x, final int z)
    {
        return x < MIN_X || x > MAX_X || z < MIN_Z || z > MAX_Z ? NONE : kind[index(x, z)];
    }

    /**
     * Where a paved neighbour is one block lower, this cell's paving becomes a stair that climbs away from it: the step is
     * taken in two halves, and the way keeps the height of the ground (a stair laid on the lower cell lifted it by a block,
     * a step of two to the next one down).
     */
    private static void ramp(final Canvas c, final byte[] kind, final short[] ground, final int x, final int z, final int g, final long seed)
    {
        for (final Direction d : new Direction[] {Direction.NORTH, Direction.EAST, Direction.SOUTH, Direction.WEST})
        {
            final int nx = x + d.getStepX();
            final int nz = z + d.getStepZ();
            final byte k = kindAt(kind, nx, nz);
            if ((k == ROAD || k == PLACE || k == CLEARED) && ground[index(nx, nz)] == g - 1)
            {
                final BlockState stair = Brush.noise(seed, x, g, z) < 0.5 ? Blocks.STONE_BRICK_STAIRS.defaultBlockState() : Blocks.COBBLESTONE_STAIRS.defaultBlockState();
                c.set(x, g, z, stair.setValue(StairBlock.FACING, d.getOpposite()));
                return;
            }
        }
    }

    /** Highest a way is lifted over the ground to meet its neighbours; a taller step is left for the plan to redraw. */
    private static final int MAX_LIFT = 6;

    /**
     * Levels the ways of the logical plan: on a path's band, a drawn square, a forecourt or a bridge's deck, no two
     * neighbouring cells (diagonals too) differ by more than a block. Only lifts, never digs: a cell under a higher
     * neighbour is raised to one block below it, so a terrace edge or a dip between two levels becomes a run of single
     * steps (the stairs of {@link #ramp}). The cells of other structures on the way count as they stand on the terrain,
     * except the row that touches the paving: that edge (a parapet, a sill) is theirs to fit to the street.
     * <p>
     * Before that, the thresholds ({@link #thresholds}): where a street crosses a passage of an inner wall between two
     * levels, its band gets a slope along the street instead of a step per cell. Returns them, laid or not.
     */
    private static List<Seuil> level(final CitePlan plan, final CiteTerrain terrain, @Nullable final CiteCirculation circ, final byte[] kind, final short[] ground)
    {
        // First the thresholds at the passages of the inner walls: their slope is set along the street, not cell by cell
        final List<Seuil> seuils = thresholds(plan, terrain, kind, ground);
        if (circ == null)
        {
            return seuils;
        }
        final int x0 = CiteClearance.MIN_X;
        final int z0 = CiteClearance.MIN_Z;
        final int w = CiteClearance.MAX_X - x0 + 1;
        final int d = CiteClearance.MAX_Z - z0 + 1;
        // 1 = a cell of ours to level, 2 = a fixed cell of another structure
        final byte[] role = new byte[w * d];
        final int[] top = new int[w * d];
        final List<int[]> cells = new ArrayList<>();
        final CiteClearance mask = plan.clearance();
        for (int x = x0; x <= x0 + w - 1; x++)
        {
            for (int z = z0; z <= z0 + d - 1; z++)
            {
                if (!mask.reserved(x, z) || !onWay(circ, x, z) || x < MIN_X || x > MAX_X || z < MIN_Z || z > MAX_Z)
                {
                    continue;
                }
                final int j = (x - x0) * d + (z - z0);
                final byte k = kind[index(x, z)];
                final boolean deck = k == CANAL && bridgeAt(plan, x, z) != null && !parapetAt(bridgeAt(plan, x, z), x, z);
                if (k == ROAD || k == PLACE || k == CLEARED || deck)
                {
                    role[j] = 1;
                    top[j] = ground[index(x, z)];
                    cells.add(new int[] {x, z});
                }
                else if (k == NONE)
                {
                    role[j] = 2;
                    top[j] = terrain.ground(x, z);
                }
            }
        }
        // The edge row of another structure touching our paving does not pull the street up: it is fitted to it
        for (final int[] cell : cells)
        {
            for (int dx = -1; dx <= 1; dx++)
            {
                for (int dz = -1; dz <= 1; dz++)
                {
                    final int nx = cell[0] + dx - x0;
                    final int nz = cell[1] + dz - z0;
                    if (nx >= 0 && nz >= 0 && nx < w && nz < d && role[nx * d + nz] == 2)
                    {
                        role[nx * d + nz] = 3;
                    }
                }
            }
        }
        boolean changed = true;
        for (int pass = 0; changed && pass < 4 * MAX_LIFT; pass++)
        {
            changed = false;
            for (final int[] cell : cells)
            {
                final int j = (cell[0] - x0) * d + (cell[1] - z0);
                final int g = ground[index(cell[0], cell[1])];
                int want = top[j];
                for (int dx = -1; dx <= 1; dx++)
                {
                    for (int dz = -1; dz <= 1; dz++)
                    {
                        final int nx = cell[0] + dx - x0;
                        final int nz = cell[1] + dz - z0;
                        if ((dx != 0 || dz != 0) && nx >= 0 && nz >= 0 && nx < w && nz < d && (role[nx * d + nz] == 1 || role[nx * d + nz] == 2))
                        {
                            want = Math.max(want, top[nx * d + nz] - 1);
                        }
                    }
                }
                if (want > top[j] && want - g <= MAX_LIFT)
                {
                    top[j] = want;
                    changed = true;
                }
            }
        }
        for (final int[] cell : cells)
        {
            ground[index(cell[0], cell[1])] = (short) top[(cell[0] - x0) * d + (cell[1] - z0)];
        }
        // A lifted deck carries its parapets up with it
        for (final int[] cell : cells)
        {
            for (int dx = -1; dx <= 1; dx++)
            {
                for (int dz = -1; dz <= 1; dz++)
                {
                    final int nx = cell[0] + dx;
                    final int nz = cell[1] + dz;
                    if (kindAt(kind, nx, nz) != CANAL)
                    {
                        continue;
                    }
                    final Zone bridge = bridgeAt(plan, nx, nz);
                    if (bridge != null && parapetAt(bridge, nx, nz))
                    {
                        final int n = index(nx, nz);
                        ground[n] = (short) Math.max(ground[n], ground[index(cell[0], cell[1])]);
                    }
                }
            }
        }
        return seuils;
    }

    // ---------------------------------------------------------------------------------------------------------------
    // Thresholds: where a street goes through a passage of an inner wall between two levels

    /** Highest a threshold lifts the street: past it the step is logged and left alone. */
    public static final int MAX_THRESHOLD = 12;
    /** Under this many blocks to climb, a ramp of 1 in 4; from it on, a flight with a tread of 2 and a landing every 4 steps. */
    public static final int RAMP_BELOW = 4;
    public static final int RAMP_RUN   = 4;
    public static final int STAIR_RUN  = 2;
    public static final int LANDING    = 3;
    /** How far along the street on each side of the wall a threshold may reach. */
    private static final int REACH = 40;

    /**
     * A threshold of a passage through an inner wall: the street climbs {@code rise} blocks from {@code low} to {@code high},
     * one block for every {@code run} along it ({@code run} = 2: with a landing of {@link #LANDING} every 4 steps), over
     * {@code length} blocks. {@code row} numbers the cells of the band along the street (0 at the wall, {@code lowSide} is
     * the sign of the rows on the low side). {@code why} is null when the profile was laid, the reason otherwise.
     */
    public record Seuil(String road, int cote, double s, int high, int low, int rise, int run, int length, int lowSide, List<int[]> cells, @Nullable String why)
    {
        public boolean laid()
        {
            return why == null;
        }

        public String describe()
        {
            return road + " (mur " + cote + ", s " + (int) Math.round(s) + ") : " + low + " → " + high + ", dénivelée " + rise + ", 1 pour " + run + ", longueur "
              + length + (why == null ? "" : " — " + why);
        }
    }

    /** How many blocks a threshold has dropped {@code n} rows down from its top. */
    public static int drop(final int n, final int run)
    {
        if (run != STAIR_RUN)
        {
            return n / run;
        }
        final int period = 4 * STAIR_RUN + LANDING;
        return 4 * (n / period) + Math.min(4, (n % period) / STAIR_RUN);
    }

    /** The rows a threshold needs to climb {@code rise} blocks. */
    public static int runLength(final int rise, final int run)
    {
        int n = 0;
        while (drop(n, run) < rise)
        {
            n++;
        }
        return n;
    }

    /** Arc length along a polyline of the point closest to (x, z), and the distance to it: {along, across}. */
    static double[] project(final double[][] l, final double x, final double z)
    {
        double best = Double.MAX_VALUE;
        double along = 0;
        double run = 0;
        for (int i = 0; i + 1 < l.length; i++)
        {
            final double dx = l[i + 1][0] - l[i][0];
            final double dz = l[i + 1][1] - l[i][1];
            final double len = Math.hypot(dx, dz);
            if (len == 0)
            {
                continue;
            }
            final double t = Math.max(0, Math.min(len, ((x - l[i][0]) * dx + (z - l[i][1]) * dz) / len));
            final double d = Math.hypot(x - (l[i][0] + dx * t / len), z - (l[i][1] + dz * t / len));
            if (d < best)
            {
                best = d;
                along = run + t;
            }
            run += len;
        }
        return new double[] {along, best};
    }

    /**
     * The profile of every threshold, laid in {@code ground}: on the band of the street (its width plus a block each side),
     * row by row along it, the street is lifted so that it falls at most one block every {@code run} rows from the top of
     * the step. Only lifts, never digs, and never more than the step itself; the cells of other structures are not in the
     * band, so a threshold that does not fit on the street's own cells is logged instead of spilling over.
     */
    private static List<Seuil> thresholds(final CitePlan plan, final CiteTerrain terrain, final byte[] kind, final short[] ground)
    {
        final List<Seuil> out = new ArrayList<>();
        if (plan.hexagon == null || plan.hexagon.length == 0)
        {
            return out;
        }
        final Rempart rempart = new Rempart(plan, terrain::ground);
        for (final Rempart.CityGate gate : rempart.cityGates())
        {
            final Rempart.Cote w = gate.cote();
            final Opening o = gate.opening();
            Line road = null;
            for (final Line l : plan.roads)
            {
                if (l.name().equals(o.road()))
                {
                    road = l;
                }
            }
            if (road == null)
            {
                continue;
            }
            final double[] p = w.at(o.s(), 0);
            final double origin = project(road.points(), p[0], p[1])[0];
            final double half = road.width() / 2 + 1;
            final double wallHalf = w.thickness / 2.0;
            // The rows run along the grid axis nearest to the street, not square to it (capture 09, round 2 of B2a): on a
            // street askew, rows square to it are rasterised lines and every step of the flight came out as a saw edge.
            // Rows along an axis make each step one straight line of blocks, the street's own sign kept.
            final double[] ta = pointAt(road.points(), origin + 2);
            final double[] tb = pointAt(road.points(), origin - 2);
            final double tx = ta[0] - tb[0];
            final double tz = ta[1] - tb[1];
            final int ax = Math.abs(tx) >= Math.abs(tz) ? (tx >= 0 ? 1 : -1) : 0;
            final int az = ax == 0 ? (tz >= 0 ? 1 : -1) : 0;
            final int px = (int) Math.floor(p[0]);
            final int pz = (int) Math.floor(p[1]);
            // The band: the street's own cells, numbered by row along it
            final List<int[]> cells = new ArrayList<>();
            for (int x = (int) Math.floor(p[0] - REACH - half); x <= (int) Math.ceil(p[0] + REACH + half); x++)
            {
                for (int z = (int) Math.floor(p[1] - REACH - half); z <= (int) Math.ceil(p[1] + REACH + half); z++)
                {
                    final byte k = kindAt(kind, x, z);
                    if (k != ROAD && k != PLACE && k != CLEARED)
                    {
                        continue;
                    }
                    final double[] pr = project(road.points(), x + 0.5, z + 0.5);
                    final int row = (x - px) * ax + (z - pz) * az;
                    if (pr[1] <= half && Math.abs(pr[0] - origin) <= REACH && Math.abs(row) <= REACH)
                    {
                        cells.add(new int[] {x, z, row});
                    }
                }
            }
            // The two levels: the top of the step by the wall, the foot on the low side
            int high = Integer.MIN_VALUE;
            final int[] sideLow = {Integer.MAX_VALUE, Integer.MAX_VALUE};
            final int[] sideRow = {0, 0};
            final int[] sideHigh = {Integer.MIN_VALUE, Integer.MIN_VALUE};
            for (final int[] cell : cells)
            {
                final double d = w.d(cell[0] + 0.5, cell[1] + 0.5);
                final int g = ground[index(cell[0], cell[1])];
                if (Math.abs(d) <= wallHalf + 3)
                {
                    high = Math.max(high, g);
                }
                final int side = d < 0 ? 0 : 1;
                if (Math.abs(d) > wallHalf && Math.abs(d) <= wallHalf + 24)
                {
                    sideLow[side] = Math.min(sideLow[side], g);
                    sideHigh[side] = Math.max(sideHigh[side], g);
                    sideRow[side] += Integer.signum(cell[2]);
                }
            }
            if (high == Integer.MIN_VALUE || sideLow[0] == Integer.MAX_VALUE || sideLow[1] == Integer.MAX_VALUE)
            {
                continue;
            }
            final int lowSideIndex = sideLow[0] <= sideLow[1] ? 0 : 1;
            final int low = sideLow[lowSideIndex];
            final int lowSide = Integer.signum(sideRow[lowSideIndex]);
            final int rise = high - low;
            if (rise <= 1)
            {
                out.add(new Seuil(o.road(), w.index, o.s(), high, low, Math.max(0, rise), RAMP_RUN, 0, lowSide, cells, "de plain-pied"));
                continue;
            }
            int run = rise < RAMP_BELOW ? RAMP_RUN : STAIR_RUN;
            String why = null;
            if (rise > MAX_THRESHOLD)
            {
                why = "dénivelée de plus de " + MAX_THRESHOLD + " blocs, laissée en l'état";
            }
            else if (!fits(cells, w, wallHalf, lowSide, runLength(rise, run)))
            {
                if (run == RAMP_RUN && fits(cells, w, wallHalf, lowSide, runLength(rise, STAIR_RUN)))
                {
                    run = STAIR_RUN;
                }
                else
                {
                    why = "la rue n'a pas la longueur libre qu'il faut, laissée en l'état";
                }
            }
            final int length = runLength(rise, run);
            final Seuil seuil = new Seuil(o.road(), w.index, o.s(), high, low, rise, run, length, lowSide, cells, why);
            out.add(seuil);
            if (why != null)
            {
                LogUtils.getLogger().warn("Cité : seuil non posé, {}", seuil.describe());
                continue;
            }
            // Highest ground of each row (never above the top of the step), then the cone that falls from it
            int min = Integer.MAX_VALUE;
            int max = Integer.MIN_VALUE;
            for (final int[] cell : cells)
            {
                min = Math.min(min, cell[2]);
                max = Math.max(max, cell[2]);
            }
            final int[] rowTop = new int[max - min + 1];
            Arrays.fill(rowTop, Integer.MIN_VALUE);
            for (final int[] cell : cells)
            {
                rowTop[cell[2] - min] = Math.max(rowTop[cell[2] - min], Math.min(high, ground[index(cell[0], cell[1])]));
            }
            final int[] profile = new int[rowTop.length];
            for (int i = 0; i < rowTop.length; i++)
            {
                int best = Integer.MIN_VALUE;
                for (int j = 0; j < rowTop.length; j++)
                {
                    if (rowTop[j] != Integer.MIN_VALUE)
                    {
                        best = Math.max(best, rowTop[j] - drop(Math.abs(i - j), run));
                    }
                }
                profile[i] = best;
            }
            squareUp(kind, ground, rempart, w, wallHalf, cells, profile, min, low, high, lowSide, ax, az, px, pz);
            for (final int[] cell : cells)
            {
                final int i = index(cell[0], cell[1]);
                final int g = ground[i];
                ground[i] = (short) Math.max(g, Math.min(profile[cell[2] - min], Math.min(high, g + rise)));
            }
        }
        return out;
    }

    /**
     * Squares up the footprint of a flight on its low side: on a street askew, the band's sides run askew too, and the flight
     * read as a ragged patch from the square. In every row of the slope and its top (from the foot row up to the wall),
     * every paved cell across the band's whole width that touches the band joins it, clear of the wall and of the
     * gate tower: the sides of the flight become two straight lines along the rows' axis. Adds to {@code cells}.
     */
    private static void squareUp(final byte[] kind, final short[] ground, final Rempart rempart, final Rempart.Cote w, final double wallHalf, final List<int[]> cells,
      final int[] profile, final int min, final int low, final int high, final int lowSide, final int ax, final int az, final int px, final int pz)
    {
        int latMin = Integer.MAX_VALUE;
        int latMax = Integer.MIN_VALUE;
        int rowMin = Integer.MAX_VALUE;
        int rowMax = Integer.MIN_VALUE;
        final Set<Long> band = new java.util.HashSet<>();
        for (final int[] cell : cells)
        {
            band.add(key(cell[0], cell[1]));
            final int p = profile[cell[2] - min];
            if (Integer.signum(cell[2]) == lowSide && p > low && p <= high && Math.abs(w.d(cell[0] + 0.5, cell[1] + 0.5)) > wallHalf)
            {
                final int lat = ax != 0 ? cell[1] : cell[0];
                latMin = Math.min(latMin, lat);
                latMax = Math.max(latMax, lat);
                rowMin = Math.min(rowMin, cell[2]);
                rowMax = Math.max(rowMax, cell[2]);
            }
        }
        if (latMin > latMax)
        {
            return;
        }
        // And the foot row, so the last step lands on the full width
        if (lowSide > 0)
        {
            rowMax++;
        }
        else
        {
            rowMin--;
        }
        // Grown from the band, so a paved cell cut off from it by another structure is left alone
        final java.util.ArrayDeque<int[]> todo = new java.util.ArrayDeque<>(cells);
        while (!todo.isEmpty())
        {
            final int[] from = todo.poll();
            for (final Direction d : Direction.Plane.HORIZONTAL)
            {
                final int x = from[0] + d.getStepX();
                final int z = from[1] + d.getStepZ();
                final int row = (x - px) * ax + (z - pz) * az;
                final int lat = ax != 0 ? z : x;
                final byte k = kindAt(kind, x, z);
                if (row < rowMin || row > rowMax || lat < latMin || lat > latMax || row - min < 0 || row - min >= profile.length || band.contains(key(x, z))
                  || (k != ROAD && k != PLACE && k != CLEARED) || Math.abs(w.d(x + 0.5, z + 0.5)) <= wallHalf + 1 || rempart.cityGateAt(x, z) != null
                  || ground[index(x, z)] > profile[row - min])
                {
                    continue;
                }
                band.add(key(x, z));
                final int[] cell = {x, z, row};
                cells.add(cell);
                todo.add(cell);
            }
        }
    }

    private static long key(final int x, final int z)
    {
        return ((long) x << 32) ^ (z & 0xffffffffL);
    }

    /** Whether the low side of the band has a cell of the street in every row the slope needs, from the face of the wall on. */
    private static boolean fits(final List<int[]> cells, final Rempart.Cote w, final double wallHalf, final int lowSide, final int length)
    {
        if (lowSide == 0)
        {
            return false;
        }
        // The first row clear of the wall on the low side
        int face = Integer.MAX_VALUE;
        for (final int[] cell : cells)
        {
            if (Integer.signum(cell[2]) == lowSide && Math.abs(w.d(cell[0] + 0.5, cell[1] + 0.5)) > wallHalf)
            {
                face = Math.min(face, Math.abs(cell[2]));
            }
        }
        if (face == Integer.MAX_VALUE)
        {
            return false;
        }
        final boolean[] seen = new boolean[length + 1];
        for (final int[] cell : cells)
        {
            final int along = Math.abs(cell[2]) - face;
            if (Integer.signum(cell[2]) == lowSide && along >= 0 && along <= length)
            {
                seen[along] = true;
            }
        }
        for (final boolean b : seen)
        {
            if (!b)
            {
                return false;
            }
        }
        return true;
    }

    /**
     * Whether a cell is on a way the plan draws (what {@code CitePathsTest} walks): a path's band without its rounded ends,
     * a drawn square or forecourt, a bridge's deck.
     */
    static boolean onWay(final CiteCirculation circ, final int x, final int z)
    {
        for (final Path path : circ.paths)
        {
            if (band(path.line(), path.width(), x, z))
            {
                return true;
            }
        }
        for (final List<Zone> zones : List.of(circ.squares, circ.cleared, circ.bridges))
        {
            for (final Zone zone : zones)
            {
                if (zone.drawn() && (zone.shape() != null || zone.line() == null ? zone.containsBlock(x, z) : band(zone.line(), zone.width(), x, z)))
                {
                    return true;
                }
            }
        }
        return false;
    }

    /** Within {@code width / 2} of a segment of the line, measured square to it (no rounded ends). */
    private static boolean band(final double[][] l, final double width, final int x, final int z)
    {
        final double cx = x + 0.5;
        final double cz = z + 0.5;
        for (int i = 0; i + 1 < l.length; i++)
        {
            final double dx = l[i + 1][0] - l[i][0];
            final double dz = l[i + 1][1] - l[i][1];
            final double len2 = dx * dx + dz * dz;
            if (len2 == 0)
            {
                continue;
            }
            final double t = ((cx - l[i][0]) * dx + (cz - l[i][1]) * dz) / len2;
            if (t >= 0 && t <= 1 && Math.hypot(cx - (l[i][0] + t * dx), cz - (l[i][1] + t * dz)) <= width / 2)
            {
                return true;
            }
        }
        return false;
    }

    public static boolean within(final List<Element> elements, final double x, final double z)
    {
        for (final Element e : elements)
        {
            if (e.shape().contains(x, z))
            {
                return true;
            }
        }
        return false;
    }

    public static boolean onRoad(final CitePlan plan, final double x, final double z)
    {
        for (final Line road : plan.roads)
        {
            if (Geo.distToPolyline(road.points(), false, x, z) <= road.width() / 2)
            {
                return true;
            }
        }
        return false;
    }

    /**
     * Whether the point is on the paved quay beside a canal (outside the canal's own edge).
     */
    public static boolean quay(final CitePlan plan, final double x, final double z)
    {
        for (final Line canal : plan.canals)
        {
            if (!isGutter(plan, canal) && Geo.distToPolyline(canal.points(), false, x, z) <= canal.width() / 2 + 1 + QUAY)
            {
                return true;
            }
        }
        return false;
    }

    /** Whether this canal is a gutter of the logical plan: one row of water, no quay, no regular bridges. */
    public static boolean isGutter(final CitePlan plan, final Line canal)
    {
        return plan.circulation != null && plan.circulation.gutters.contains(canal.name());
    }

    private static boolean inZone(final List<Zone> zones, final int x, final int z)
    {
        for (final Zone zone : zones)
        {
            if (zone.containsBlock(x, z))
            {
                return true;
            }
        }
        return false;
    }

    /** The bridge the logical plan declares over this block (its deck, or the parapet row along one of its sides), or null. */
    @Nullable
    public static Zone bridgeAt(final CitePlan plan, final int x, final int z)
    {
        if (plan.circulation == null)
        {
            return null;
        }
        for (final Zone bridge : plan.circulation.bridges)
        {
            if (bridge.drawn() && (bridge.containsBlock(x, z) || parapetAt(bridge, x, z)))
            {
                return bridge;
            }
        }
        return null;
    }

    /**
     * Whether a declared bridge has a parapet on this block: on the row just outside each side, parallel to the path it
     * carries, never across its ends (a bridge drawn as a rectangle is a flat slab and has none). Outside, not on its outer
     * row: the deck keeps the whole width of the path it carries.
     */
    public static boolean parapetAt(final Zone bridge, final int x, final int z)
    {
        final double[][] pts = bridge.line();
        if (pts == null)
        {
            return false;
        }
        final double px = x + 0.5;
        final double pz = z + 0.5;
        double best = Double.MAX_VALUE;
        double bestT = 0;
        for (int i = 0; i + 1 < pts.length; i++)
        {
            final double dx = pts[i + 1][0] - pts[i][0];
            final double dz = pts[i + 1][1] - pts[i][1];
            final double len2 = dx * dx + dz * dz;
            final double raw = len2 == 0 ? 0 : ((px - pts[i][0]) * dx + (pz - pts[i][1]) * dz) / len2;
            final double t = Math.max(0, Math.min(1, raw));
            final double d = Geo.dist(px, pz, pts[i][0] + t * dx, pts[i][1] + t * dz);
            if (d < best)
            {
                best = d;
                // Inner joints of a bent bridge count as along its side
                bestT = (raw <= 0 && i > 0) || (raw >= 1 && i + 2 < pts.length) ? 0.5 : raw;
            }
        }
        return bestT > 0 && bestT < 1 && best > bridge.width() / 2 && best <= bridge.width() / 2 + 1;
    }

    @Nullable
    public static Line nearCanal(final CitePlan plan, final double x, final double z)
    {
        for (final Line canal : plan.canals)
        {
            if (Geo.distToPolyline(canal.points(), false, x, z) <= canal.width() / 2 + 1)
            {
                return canal;
            }
        }
        return null;
    }

    /**
     * One water level per stretch of canal: the lowest ground of its centre line in the stretch, so the channel is never
     * more than a block or two deep where the street climbs. Stretches are numbered from a weir every
     * {@link #BRIDGE_EVERY} blocks, under the middle of a bridge.
     */
    private static int[] waterLevels(final Line canal, final CiteTerrain terrain)
    {
        final double length = length(canal.points());
        final int[] levels = new int[(int) ((length + 12) / BRIDGE_EVERY) + 1];
        Arrays.fill(levels, Integer.MAX_VALUE);
        for (int s = 0; s <= length; s++)
        {
            final double[] p = pointAt(canal.points(), s);
            final int idx = (s + 12) / BRIDGE_EVERY;
            levels[idx] = Math.min(levels[idx], terrain.ground((int) Math.floor(p[0]), (int) Math.floor(p[1])));
        }
        for (int i = 0; i < levels.length; i++)
        {
            if (levels[i] == Integer.MAX_VALUE)
            {
                levels[i] = i > 0 ? levels[i - 1] : 0;
            }
        }
        return levels;
    }

    private static double length(final double[][] pts)
    {
        double len = 0;
        for (int i = 0; i + 1 < pts.length; i++)
        {
            len += Math.hypot(pts[i + 1][0] - pts[i][0], pts[i + 1][1] - pts[i][1]);
        }
        return len;
    }

    private static double[] pointAt(final double[][] pts, final double along)
    {
        double run = 0;
        for (int i = 0; i + 1 < pts.length; i++)
        {
            final double len = Math.hypot(pts[i + 1][0] - pts[i][0], pts[i + 1][1] - pts[i][1]);
            if (run + len >= along || i + 2 == pts.length)
            {
                final double t = len == 0 ? 0 : Math.max(0, Math.min(1, (along - run) / len));
                return new double[] {pts[i][0] + t * (pts[i + 1][0] - pts[i][0]), pts[i][1] + t * (pts[i + 1][1] - pts[i][1])};
            }
            run += len;
        }
        return pts[0];
    }

    /**
     * A stone channel with its quay on both sides; a bridge band (deck, parapets at both ends) every {@link #BRIDGE_EVERY}
     * blocks, a weir hidden under its middle.
     */
    private static void canal(final Line canal, final int[] levels, @Nullable final Zone declared, final CiteClearance mask, final Rempart rempart,
      final Canvas c, final int x, final int z, final int g, final long seed)
    {
        final double[] hit = closest(canal.points(), x + 0.5, z + 0.5);
        final double along = hit[1];
        final int idx = Math.min(levels.length - 1, (int) ((along + 12) / BRIDGE_EVERY));
        final int level = levels[idx];
        final double phase = Math.floorMod((int) Math.floor(along) - BRIDGE_AT, BRIDGE_EVERY) + (along - Math.floor(along));
        // A declared bridge carries a path across at street level, its parapets along the path; the regular ones stand elsewhere
        final boolean bridge = declared != null || phase < BRIDGE_LEN;
        final boolean parapet = declared != null ? parapetAt(declared, x, z) : phase < 1 || phase >= BRIDGE_LEN - 1;
        final boolean weir = idx > 0 && phase >= 2 && phase < 3;
        // Where the ground falls away below the channel, the edges stand up as a dyke and the floor rests on solid stone
        final int street = Math.max(g, level);
        for (int y = Math.min(g, level - 3); y < level - 3; y++)
        {
            c.set(x, y, z, Palettes.PIERRE.get());
        }
        if (hit[0] <= canal.width() / 2)
        {
            final int top = weir ? Math.max(level, levels[idx - 1]) : level;
            c.set(x, level - 3, z, Palettes.PIERRE.get());
            for (int y = level - 2; y < top; y++)
            {
                c.set(x, y, z, weir ? Palettes.PIERRE.get() : Blocks.WATER.defaultBlockState());
            }
            for (int y = top; y < street; y++)
            {
                c.set(x, y, z, Blocks.AIR.defaultBlockState());
            }
            c.set(x, street, z, bridge ? Mats.DALLE_QUAI.get() : Blocks.AIR.defaultBlockState());
            if (bridge && parapet)
            {
                c.set(x, street + 1, z, Palettes.RAMBARDE.get());
                if (declared == null && hit[0] > canal.width() / 2 - 1.0)
                {
                    c.set(x, street + 2, z, Blocks.LANTERN.defaultBlockState());
                }
            }
        }
        else
        {
            for (int y = level - 3; y < street; y++)
            {
                c.set(x, y, z, Brush.noise(seed, x, y, z) < 0.2 ? Palettes.PIERRE_USEE.get() : Palettes.PIERRE.get());
            }
            c.set(x, street, z, Mats.DALLE_QUAI.get());
            if (declared != null && parapetAt(declared, x, z))
            {
                c.set(x, street + 1, z, Palettes.RAMBARDE.get());
            }
            // A bollard now and then along the quay, never near a bridge nor on or beside a path of the plan: the round end of a
            // path band (the foot of the great stair, between the Crescent bridge and landing D) is quay too. Nor where a rampart
            // stands: the quay runs under the towers and curtains, whose masonry would wall the bollard in (reliquat B2 R11)
            final boolean nearBridge = phase < BRIDGE_LEN + 2 || phase > BRIDGE_EVERY - 2 || declared != null;
            if (!nearBridge && (int) Math.floor(along) % 6 == 3 && hit[0] > canal.width() / 2 + 0.5 && !mask.reservedNear(x, z, 1)
              && !underRampart(rempart, x, z))
            {
                c.set(x, street + 1, z, Mats.BORNE.get());
            }
        }
    }

    /** Whether a tower or a stretch of wall stands on this block or right beside it. */
    private static boolean underRampart(final Rempart rempart, final int x, final int z)
    {
        final double cx = x + 0.5;
        final double cz = z + 0.5;
        if (rempart.roundAt(cx, cz, 1.5) != null)
        {
            return true;
        }
        for (final Rempart.Cote w : rempart.cotes)
        {
            final double s = w.s(cx, cz);
            if (s >= -1.5 && s <= w.seg.length + 1.5 && Math.abs(w.d(cx, cz)) <= w.thickness / 2.0 + 1.5)
            {
                return true;
            }
        }
        return false;
    }

    /**
     * A gutter of the logical plan (the south one, beside the street): one row of water on its line, a stone kerb on each
     * side, the water one block below the street. No quay, no bollard, no regular bridge: only the declared slab bridges,
     * which also bound the stretches. Each stretch keeps one water level (its lowest street); where two stretches differ, a
     * stone sill under the slab separates them so no water spills downhill.
     */
    private static final class Gutter
    {
        private final Line       line;
        private final List<Zone> bridges;
        private final int[]      level;
        private final boolean[]  sill;

        Gutter(final Line line, final CiteTerrain terrain, final List<Zone> bridges)
        {
            this.line = line;
            this.bridges = bridges.stream().filter(Zone::drawn).toList();
            final int n = (int) Math.ceil(length(line.points())) + 1;
            final int[] ground = new int[n];
            final boolean[] under = new boolean[n];
            for (int s = 0; s < n; s++)
            {
                final double[] p = pointAt(line.points(), s);
                final int bx = (int) Math.floor(p[0]);
                final int bz = (int) Math.floor(p[1]);
                ground[s] = terrain.ground(bx, bz);
                under[s] = bridged(bx, bz);
            }
            // Stretches: a new one starts at the middle of each bridge
            final int[] stretch = new int[n];
            final List<int[]> runs = new ArrayList<>();
            int id = 0;
            for (int s = 0; s < n; )
            {
                if (!under[s])
                {
                    stretch[s++] = id;
                    continue;
                }
                int end = s;
                while (end + 1 < n && under[end + 1])
                {
                    end++;
                }
                final int mid = (s + end) / 2;
                for (int k = s; k <= end; k++)
                {
                    stretch[k] = k <= mid ? id : id + 1;
                }
                runs.add(new int[] {s, end, id});
                id++;
                s = end + 1;
            }
            final int[] lowest = new int[id + 1];
            Arrays.fill(lowest, Integer.MAX_VALUE);
            for (int s = 0; s < n; s++)
            {
                if (!under[s])
                {
                    lowest[stretch[s]] = Math.min(lowest[stretch[s]], ground[s]);
                }
            }
            // A stretch all under a bridge (the gutter starts or ends beneath one) takes its neighbour's level
            for (int k = 1; k <= id; k++)
            {
                if (lowest[k] == Integer.MAX_VALUE)
                {
                    lowest[k] = lowest[k - 1];
                }
            }
            for (int k = id - 1; k >= 0; k--)
            {
                if (lowest[k] == Integer.MAX_VALUE)
                {
                    lowest[k] = lowest[k + 1];
                }
            }
            level = new int[n];
            sill = new boolean[n];
            for (int s = 0; s < n; s++)
            {
                level[s] = lowest[stretch[s]] == Integer.MAX_VALUE ? ground[s] : lowest[stretch[s]];
            }
            for (final int[] run : runs)
            {
                if (lowest[run[2]] != lowest[run[2] + 1])
                {
                    Arrays.fill(sill, run[0], run[1] + 1, true);
                }
            }
        }

        private boolean bridged(final int x, final int z)
        {
            for (final Zone b : bridges)
            {
                if (b.containsBlock(x, z))
                {
                    return true;
                }
            }
            return false;
        }

        void cell(final Canvas c, final int x, final int z, final int g, final long seed)
        {
            final double[] hit = closest(line.points(), x + 0.5, z + 0.5);
            final int s = Math.max(0, Math.min(level.length - 1, (int) Math.floor(hit[1])));
            final int water = level[s] - 1;
            final int street = Math.max(g, level[s]);
            final boolean bridge = bridged(x, z);
            if (hit[0] <= line.width() / 2)
            {
                c.set(x, water - 1, z, Palettes.PIERRE.get());
                if (bridge && sill[s])
                {
                    for (int y = water; y < street; y++)
                    {
                        c.set(x, y, z, Palettes.PIERRE.get());
                    }
                }
                else
                {
                    c.set(x, water, z, Blocks.WATER.defaultBlockState());
                    for (int y = water + 1; y < street; y++)
                    {
                        c.set(x, y, z, Blocks.AIR.defaultBlockState());
                    }
                }
                c.set(x, street, z, bridge ? Mats.DALLE_QUAI.get() : Blocks.AIR.defaultBlockState());
            }
            else
            {
                for (int y = water - 1; y < street; y++)
                {
                    c.set(x, y, z, Brush.noise(seed, x, y, z) < 0.2 ? Palettes.PIERRE_USEE.get() : Palettes.PIERRE.get());
                }
                c.set(x, street, z, bridge ? Mats.DALLE_QUAI.get() : Palettes.PIERRE.get());
            }
        }
    }

    /**
     * {distance to the polyline, distance along it to the closest point}.
     */
    private static double[] closest(final double[][] pts, final double x, final double z)
    {
        double best = Double.MAX_VALUE;
        double along = 0;
        double run = 0;
        for (int i = 0; i + 1 < pts.length; i++)
        {
            final double[] a = pts[i];
            final double[] b = pts[i + 1];
            final double dx = b[0] - a[0];
            final double dz = b[1] - a[1];
            final double len = Math.hypot(dx, dz);
            final double t = len == 0 ? 0 : Math.max(0, Math.min(1, ((x - a[0]) * dx + (z - a[1]) * dz) / (len * len)));
            final double d = Geo.dist(x, z, a[0] + t * dx, a[1] + t * dz);
            if (d < best)
            {
                best = d;
                along = run + t * len;
            }
            run += len;
        }
        return new double[] {best, along};
    }

    /**
     * Cobbles of the kit mixed with a few older stones; a kerb on the outer cell of each side and, on the wide avenues, a
     * gutter of worn stones down the middle.
     */
    private static BlockState street(final CitePlan plan, final Map<String, Integer> ranks, final long seed, final int x, final int y, final int z)
    {
        double depth = -1;
        double centre = Double.MAX_VALUE;
        double width = 0;
        int rank = 1;
        for (final Line road : plan.roads)
        {
            final double d = Geo.distToPolyline(road.points(), false, x + 0.5, z + 0.5);
            if (d <= road.width() / 2 && road.width() / 2 - d > depth)
            {
                depth = road.width() / 2 - d;
                centre = d;
                width = road.width();
                // A road the logical plan does not rank (the old streets) is paved as a main street
                rank = ranks.getOrDefault(road.name(), 1);
            }
        }
        for (final Line canal : plan.canals)
        {
            if (isGutter(plan, canal))
            {
                continue;
            }
            final double reach = canal.width() / 2 + 1 + QUAY;
            final double d = Geo.distToPolyline(canal.points(), false, x + 0.5, z + 0.5);
            if (d <= reach && reach - d > depth)
            {
                depth = reach - d;
                centre = Double.MAX_VALUE;
                rank = 1;
            }
        }
        final double n = Brush.noise(seed, x, y, z);
        if (rank >= 3)
        {
            // An alley reads as an alley: lighter flagstones, no kerb
            return n < 0.6 ? Mats.DALLE_QUAI.get() : Mats.PAVE_B.get();
        }
        if (depth < 1.0)
        {
            return Mats.DALLE_QUAI.get();
        }
        if (rank == 1 && width >= 9 && centre < 0.9)
        {
            return n < 0.5 ? Palettes.PIERRE_USEE.get() : Blocks.MOSSY_COBBLESTONE.defaultBlockState();
        }
        return n < 0.42 ? Palettes.PAVE.get() : n < 0.74 ? Mats.PAVE_B.get() : n < 0.82 ? Blocks.ANDESITE.defaultBlockState()
          : n < 0.89 ? Blocks.MOSSY_COBBLESTONE.defaultBlockState() : n < 0.95 ? Blocks.TUFF.defaultBlockState() : Blocks.PACKED_MUD.defaultBlockState();
    }

    /** The new squares and the forecourts: the stone of the fountain square, a few joints of stone bricks and andesite. */
    private static BlockState plainSquare(final long seed, final int x, final int y, final int z)
    {
        final double n = Brush.noise(seed, x, y, z);
        return n < 0.86 ? Mats.PAVE_PLACE.get() : n < 0.94 ? Blocks.STONE_BRICKS.defaultBlockState() : Blocks.ANDESITE.defaultBlockState();
    }

    private static BlockState track(final long seed, final int x, final int y, final int z)
    {
        final double n = Brush.noise(seed, x, y, z);
        return n < 0.6 ? Blocks.DIRT_PATH.defaultBlockState() : n < 0.8 ? Blocks.COARSE_DIRT.defaultBlockState() : Blocks.GRAVEL.defaultBlockState();
    }

    /**
     * Paving of the squares. The fountain square (a circle) has a flagged inner ring, eight spokes and a rim; the market
     * crescent (an arc) has a promenade along its canal, joints in rings and fans, and a rim.
     */
    private static BlockState square(final List<Element> places, final long seed, final int x, final int y, final int z)
    {
        final double px = x + 0.5;
        final double pz = z + 0.5;
        Element arc = null;
        Element circle = null;
        for (final Element e : places)
        {
            if (e.shape().contains(px, pz))
            {
                if (e.shape().type().equals("arc"))
                {
                    arc = e;
                }
                else
                {
                    circle = e;
                }
            }
        }
        final double n = Brush.noise(seed, x, y, z);
        final BlockState plain = n < 0.86 ? Mats.PAVE_PLACE.get() : n < 0.94 ? Blocks.STONE_BRICKS.defaultBlockState() : Blocks.ANDESITE.defaultBlockState();
        if (circle == null)
        {
            return arcSquare(arc, px, pz, plain);
        }
        final double[] v = circle.shape().v();
        final double dx = px - v[0];
        final double dz = pz - v[1];
        final double d = Math.hypot(dx, dz);
        final double r = v[2];
        if (arc == null && d >= r - 1.5)
        {
            return Mats.DALLE_QUAI.get();
        }
        if (arc != null && d >= r - 4)
        {
            return arcSquare(arc, px, pz, plain);
        }
        if (d >= r - 4 && d < r - 2.5)
        {
            return Mats.PAVE_B.get();
        }
        if ((d >= 14.5 && d < 15.5) || (d >= 22 && d < 23))
        {
            return Mats.DALLE_QUAI.get();
        }
        if (d >= 15.5 && d < r - 4)
        {
            final double a = Math.atan2(dz, dx) / (Math.PI / 4);
            if (Math.abs(a - Math.rint(a)) * (Math.PI / 4) * d < 0.55)
            {
                return Mats.PAVE_B.get();
            }
        }
        return plain;
    }

    private static BlockState arcSquare(@Nullable final Element arc, final double px, final double pz, final BlockState plain)
    {
        if (arc == null)
        {
            return plain;
        }
        final double[] v = arc.shape().v();
        final double dx = px - v[0];
        final double dz = pz - v[1];
        final double d = Math.hypot(dx, dz);
        if (d < v[2] + 8 || d >= v[3] - 1.5)
        {
            return Mats.DALLE_QUAI.get();
        }
        if ((d >= 132 && d < 133) || (d >= 140 && d < 141))
        {
            return Mats.PAVE_B.get();
        }
        final double a = Math.toDegrees(Math.atan2(dz, dx)) / 6.0;
        if (d > 126 && d < 143 && Math.abs(a - Math.rint(a)) * Math.toRadians(6) * d < 0.5)
        {
            return Mats.PAVE_B.get();
        }
        return plain;
    }
}
