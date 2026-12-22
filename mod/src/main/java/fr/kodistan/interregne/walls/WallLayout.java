package fr.kodistan.interregne.walls;

import org.jetbrains.annotations.Nullable;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;

/**
 * A traced wall laid on the terrain: the columns of wall between the points, a square tower on each point and the
 * gatehouses. The wall keeps the same height above the ground everywhere; its crest is smoothed so it rises and falls
 * with the relief instead of stepping every block. Shared by the planner's ghost and the construction.
 */
public final class WallLayout
{
    public enum Status
    {
        OK,
        /**
         * A building of the town is in the way, a trade road would be cut, a ravine is too deep, or a gate does not fit there.
         */
        BLOCKED,
        /**
         * Outside the town.
         */
        OUTSIDE
    }

    /**
     * One column of wall, from bottom to top inclusive. riseDx/riseDz point towards the neighbouring index when
     * the crest climbs exactly one block that way (a stair goes here instead of a flat floor); (0, 0) on the flat.
     */
    public record Column(int x, int z, int bottom, int top, Status status, int index, int riseDx, int riseDz)
    {
    }

    /**
     * A round tower inside the size x size square whose north-west corner is (x, z). walk is the y of its floor at the
     * level of the wall's walkway, top the y of its roof.
     */
    public record Tower(int x, int z, int size, int bottom, int top, int walk, Status status, int index)
    {
        public boolean covers(final int cx, final int cz)
        {
            final int dx = cx - x;
            final int dz = cz - z;
            return dx >= 0 && dz >= 0 && dx < size && dz < size && round(dx + 0.5 - size / 2.0, dz + 0.5 - size / 2.0, size);
        }
    }

    /**
     * Whether a cell at this offset from a tower's centre is inside its round footprint.
     */
    static boolean round(final double ox, final double oz, final int size)
    {
        final double r = size / 2.0;
        return ox * ox + oz * oz <= r * r + 0.5;
    }

    /**
     * A gatehouse across the wall, centred on (x, z): it runs GATE_HALF blocks each way along (ux, uz) and depth blocks
     * each way across. The passage is the middle PASSAGE_HALF each way; turrets stand on either side. floor is the y of
     * the passage's floor, crest the y of the lintel.
     */
    public record Gate(int x, int z, int ux, int uz, int depth, int floor, int crest, Status status, int index)
    {
        public boolean passage(final int along)
        {
            return Math.abs(along) <= PASSAGE_HALF;
        }
    }

    /**
     * Terrain for one column.
     */
    @FunctionalInterface
    public interface Ground
    {
        Terrain.Probe at(int x, int z);
    }

    /**
     * Whether a column belongs to the colony.
     */
    @FunctionalInterface
    public interface Claim
    {
        boolean contains(int x, int z);
    }

    /**
     * Cells a forgiving layout must never build over (a hut's footprint): their column is simply left out.
     */
    @FunctionalInterface
    public interface Keep
    {
        boolean keep(int x, int z);

        Keep NOTHING = (x, z) -> false;
    }

    /**
     * A gatehouse is 7 blocks along the wall: a 3-wide passage between two 2-wide turrets.
     */
    public static final int GATE_HALF = 3;
    public static final int PASSAGE_HALF = 1;

    /**
     * How much taller than the wall's nominal height the crest may climb above its own local ground to bridge a
     * ravine with a ramp: the hollow is filled in under the wall (see {@link #PILE}). Beyond that it is not worth it:
     * the cells there are shown blocked ("trop profond") instead of building a very tall pier.
     */
    public static final int PLAFOND = 24;

    /**
     * Below this many blocks under the wall's own height, what holds the wall up is no longer masonry but earth: the
     * ravine is filled in under the wall, as the terraforming fills a hollow under a building.
     */
    public static final int PILE = 4;

    private final List<Column> columns;
    private final List<Tower> towers;
    private final List<Gate> gates;
    private final int length;
    private final List<WallTrace.Point> center;
    private final boolean closed;
    private final Set<Long> towerCells;
    private final Set<Long> spared;
    private final int ownGates;
    private final int[] causes;

    private WallLayout(final List<Column> columns, final List<Tower> towers, final List<Gate> gates, final int length,
      final List<WallTrace.Point> center, final boolean closed, final Set<Long> towerCells, final Set<Long> spared, final int ownGates,
      final int[] causes)
    {
        this.spared = spared;
        this.ownGates = ownGates;
        this.causes = causes;
        this.columns = columns;
        this.towers = towers;
        this.gates = gates;
        this.length = length;
        this.center = center;
        this.closed = closed;
        this.towerCells = towerCells;
    }

    public List<Column> columns()
    {
        return columns;
    }

    public List<Tower> towers()
    {
        return towers;
    }

    public List<Gate> gates()
    {
        return gates;
    }

    /**
     * Blocks of wall along the trace, towers and gates excluded.
     */
    public int length()
    {
        return length;
    }

    public int blocked()
    {
        int count = 0;
        for (final Column column : columns)
        {
            if (column.status != Status.OK)
            {
                count++;
            }
        }
        for (final Tower tower : towers)
        {
            if (tower.status != Status.OK)
            {
                count++;
            }
        }
        for (final Gate gate : gates)
        {
            if (gate.status != Status.OK)
            {
                count++;
            }
        }
        return count;
    }

    public int cost(final WallLevels.Level level)
    {
        return length * level.perColumn() + towers.size() * level.perTower() + gatesCost(level);
    }

    /**
     * What the gates cost: the first is free, each further one dearer. The gates a trace gets on its own where it
     * crosses a trade road are not the player's choice: they cost nothing and take no rank.
     */
    public int gatesCost(final WallLevels.Level level)
    {
        int cost = 0;
        for (int i = 0; i < ownGates; i++)
        {
            cost += level.gatePrice(i);
        }
        return cost;
    }

    /**
     * The gates that count toward {@link WallLevels#MAX_GATES}: all but those standing on a trade road.
     */
    public int ownGates()
    {
        return ownGates;
    }

    /**
     * A tower's cell the site leaves alone: inside a building's footprint or outside the town, while the tower's centre
     * is free. The tower rises around it.
     */
    public boolean spared(final int x, final int z)
    {
        return spared.contains(key(x, z));
    }

    public static final int BATIMENT = 0;
    public static final int ROUTE = 1;
    public static final int RAVIN = 2;
    public static final int HORS_VILLE = 3;
    public static final int PORTE = 4;
    public static final int TROP_DE_PORTES = 5;

    /**
     * Why parts of the wall cannot stand, counted by cause (indexes {@link #BATIMENT}, {@link #ROUTE}, {@link #RAVIN},
     * {@link #HORS_VILLE}, {@link #PORTE}, {@link #TROP_DE_PORTES}): the planner and the server word their reason from it.
     */
    public int[] causes()
    {
        return causes.clone();
    }

    /**
     * Whether a gate set on this cell still stands on a straight stretch of the trace, clear of the towers.
     */
    public boolean holds(final WallTrace.Point gate)
    {
        final int index = center.indexOf(gate);
        return index >= 0 && direction(center, index, closed, towerCells) != null;
    }

    /**
     * The nearest cell of the trace where a gatehouse fits, however far from {@code from}; null when the trace has none.
     */
    @Nullable
    public WallTrace.Point nearestSpot(final WallTrace.Point from, final List<WallTrace.Point> others)
    {
        return spot(from, others, Integer.MAX_VALUE);
    }

    /**
     * Where a gate goes on its own once the trace is finished: the middle of the longest straight stretch that takes
     * one, or as near that middle as nothing is in the way. Null when no stretch takes a gate.
     */
    @Nullable
    public static WallTrace.Point bestGate(final List<WallTrace.Point> points, final boolean closed, final List<WallTrace.Point> others,
      final WallLevels.Level level, final Ground ground, final Claim claim)
    {
        if (points.size() < 2)
        {
            return null;
        }
        final WallLayout bare = of(points, closed, others, level, ground, claim);
        final List<WallTrace.Point> center = bare.center;
        final int n = center.size();
        final boolean[] fits = new boolean[n];
        for (int i = 0; i < n; i++)
        {
            fits[i] = direction(center, i, closed, bare.towerCells) != null && clearOf(center.get(i), others);
        }
        // Runs of cells a gate's centre may take, longest first
        final List<int[]> runs = new ArrayList<>();
        for (int i = 0; i < n; i++)
        {
            if (fits[i] && (i == 0 || !fits[i - 1]))
            {
                int end = i;
                while (end + 1 < n && fits[end + 1])
                {
                    end++;
                }
                runs.add(new int[] {i, end});
            }
        }
        runs.sort((a, b) -> Integer.compare(b[1] - b[0], a[1] - a[0]));
        for (final int[] run : runs.subList(0, Math.min(runs.size(), 8)))
        {
            final int middle = (run[0] + run[1]) / 2;
            for (int k = 0; k <= run[1] - run[0]; k++)
            {
                final int i = middle + ((k & 1) == 0 ? k / 2 : -(k + 1) / 2);
                if (i < run[0] || i > run[1] || k > 24)
                {
                    continue;
                }
                final List<WallTrace.Point> with = new ArrayList<>(others);
                with.add(center.get(i));
                if (of(points, closed, with, level, ground, claim).gates().getLast().status() == Status.OK)
                {
                    return center.get(i);
                }
            }
        }
        return null;
    }

    /**
     * Where a tower set at {@code at} goes so that it does not stand on a trade road: {@code at} itself when no road
     * is near, otherwise the nearest cell back along the stretch towards {@code from}, or further on past the road,
     * that is clear of it by a tower and a gatehouse. {@code at} again when neither is found within a few blocks.
     */
    public static WallTrace.Point offRoad(final WallTrace.Point at, @Nullable final WallTrace.Point from, final java.util.function.LongPredicate onRoad)
    {
        if (from == null || from.equals(at) || roadFree(at, onRoad))
        {
            return at;
        }
        final List<WallTrace.Point> back = WallTrace.line(at, from);
        for (int k = 1; k < Math.min(back.size() - ROAD_CLEAR, 2 * ROAD_CLEAR + 4); k++)
        {
            if (roadFree(back.get(k), onRoad))
            {
                return back.get(k);
            }
        }
        final int reach = 2 * ROAD_CLEAR + 4;
        final double length = Math.sqrt(at.distanceSq(from));
        final WallTrace.Point beyond = new WallTrace.Point(at.x() + (int) Math.round((at.x() - from.x()) / length * reach),
          at.z() + (int) Math.round((at.z() - from.z()) / length * reach));
        for (final WallTrace.Point cell : WallTrace.line(at, beyond))
        {
            if (roadFree(cell, onRoad))
            {
                return cell;
            }
        }
        return at;
    }

    /** A tower's half width and a gatehouse's, between a tower's centre and a road's centre line. */
    private static final int ROAD_CLEAR = 8;

    private static boolean roadFree(final WallTrace.Point at, final java.util.function.LongPredicate onRoad)
    {
        for (int dz = -ROAD_CLEAR; dz <= ROAD_CLEAR; dz++)
        {
            for (int dx = -ROAD_CLEAR; dx <= ROAD_CLEAR; dx++)
            {
                if (onRoad.test(WallRegistry.cell(at.x() + dx, at.z() + dz)))
                {
                    return false;
                }
            }
        }
        return true;
    }

    /**
     * Where a gate would go for the mouse over hover: the nearest cell of the trace, within a few blocks, where a
     * gatehouse fits (a straight stretch, clear of the towers and of the other gates). Null when none.
     */
    @Nullable
    public WallTrace.Point gateSpot(final WallTrace.Point hover, final List<WallTrace.Point> others)
    {
        return spot(hover, others, 10);
    }

    @Nullable
    private WallTrace.Point spot(final WallTrace.Point hover, final List<WallTrace.Point> others, final int within)
    {
        WallTrace.Point best = null;
        int bestDistance = within;
        for (int i = 0; i < center.size(); i++)
        {
            final WallTrace.Point cell = center.get(i);
            final int distance = cell.distanceSq(hover);
            if (distance < bestDistance && direction(center, i, closed, towerCells) != null && clearOf(cell, others))
            {
                best = cell;
                bestDistance = distance;
            }
        }
        return best;
    }

    /**
     * The gate whose footprint holds this cell, if any.
     */
    @Nullable
    public Gate gateAt(final WallTrace.Point cell)
    {
        for (final Gate gate : gates)
        {
            final int dx = cell.x() - gate.x();
            final int dz = cell.z() - gate.z();
            final int along = dx * gate.ux() + dz * gate.uz();
            final int across = -dx * gate.uz() + dz * gate.ux();
            if (Math.abs(along) <= GATE_HALF && Math.abs(across) <= gate.depth() + 1)
            {
                return gate;
            }
        }
        return null;
    }

    /**
     * The gates a trace gets on its own where it crosses a road (Manor Lords style): one in the middle of each run of
     * trace cells a road's centre line passes through or beside, unless the player already set a gate near there.
     * Where the crossing falls on a corner or a tower, the gate shows red like any misplaced one.
     */
    public static List<WallTrace.Point> crossings(final List<WallTrace.Point> points, final boolean closed, final List<WallTrace.Point> userGates,
                                                  final java.util.function.LongPredicate onRoad)
    {
        final List<WallTrace.Point> out = new ArrayList<>();
        if (points.size() < 2)
        {
            return out;
        }
        final List<WallTrace.Point> center = centerline(points, closed);
        final int n = center.size();
        final boolean[] hit = new boolean[n];
        boolean all = true;
        for (int i = 0; i < n; i++)
        {
            final WallTrace.Point c = center.get(i);
            for (int dz = -1; dz <= 1 && !hit[i]; dz++)
            {
                for (int dx = -1; dx <= 1 && !hit[i]; dx++)
                {
                    hit[i] = onRoad.test(WallRegistry.cell(c.x() + dx, c.z() + dz));
                }
            }
            all &= hit[i];
        }
        if (all)
        {
            return out;
        }
        // On a ring, start the walk on a cell off any road so no run is cut in two at index 0
        int start = 0;
        if (closed)
        {
            while (hit[start])
            {
                start++;
            }
        }
        int k = 0;
        while (k < n)
        {
            final int i = (start + k) % n;
            if (!hit[i])
            {
                k++;
                continue;
            }
            int length = 0;
            while (k + length < n && hit[(start + k + length) % n])
            {
                length++;
            }
            final WallTrace.Point middle = center.get((start + k + length / 2) % n);
            if (clearOf(middle, userGates) && clearOf(middle, out))
            {
                out.add(middle);
            }
            k += length;
        }
        return out;
    }

    /**
     * A road's paving (cobblestone, bricks, planks...) is not natural ground, so the probe reads it as a building in
     * the way; where a road's centre line passes within its paving's reach the cell is let through, so a gatehouse's
     * turrets may stand on the paving's edges. The road's walkable core (as wide as a gate's passage, dirt roads
     * included) is flagged: wall and towers there show red, so the road is only ever crossed at a gate.
     */
    /**
     * Whether a trade road's centre line passes within its paving's reach of this cell.
     */
    public static boolean nearRoad(final int x, final int z, final java.util.function.LongPredicate onRoad)
    {
        for (int dz = -ROAD_REACH; dz <= ROAD_REACH; dz++)
        {
            for (int dx = -ROAD_REACH; dx <= ROAD_REACH; dx++)
            {
                if (onRoad.test(WallRegistry.cell(x + dx, z + dz)))
                {
                    return true;
                }
            }
        }
        return false;
    }

    public static Terrain.Probe overRoad(final Terrain.Probe probe, final int x, final int z, final java.util.function.LongPredicate onRoad)
    {
        if (!probe.loaded())
        {
            return probe;
        }
        boolean near = false;
        for (int dz = -ROAD_REACH; dz <= ROAD_REACH; dz++)
        {
            for (int dx = -ROAD_REACH; dx <= ROAD_REACH; dx++)
            {
                if (onRoad.test(WallRegistry.cell(x + dx, z + dz)))
                {
                    if (Math.abs(dx) <= ROAD_CORE && Math.abs(dz) <= ROAD_CORE)
                    {
                        return new Terrain.Probe(probe.ground(), false, probe.water(), true, true);
                    }
                    near = true;
                }
            }
        }
        return near ? new Terrain.Probe(probe.ground(), false, probe.water(), true) : probe;
    }

    private static final int ROAD_REACH = 3;
    private static final int ROAD_CORE = PASSAGE_HALF;

    private static boolean clearOf(final WallTrace.Point cell, final List<WallTrace.Point> others)
    {
        for (final WallTrace.Point other : others)
        {
            if (Math.max(Math.abs(other.x() - cell.x()), Math.abs(other.z() - cell.z())) <= GATE_HALF * 2)
            {
                return false;
            }
        }
        return true;
    }

    /**
     * Lays out the points (closed or not) and their gates at this level.
     */
    public static WallLayout of(final List<WallTrace.Point> points, final boolean closed, final List<WallTrace.Point> gatePoints,
      final WallLevels.Level level, final Ground ground, final Claim claim)
    {
        return of(points, closed, gatePoints, level, ground, claim, null);
    }

    /**
     * Same; with {@code forgiving} set, the layout of a wall already standing (its upgrade, its repair): a wall once
     * placed can always be improved, so nothing there is an obstacle. A player's block, the colony's border, a
     * building's margin, a ravine are built through; only a hut's own cells ({@code forgiving}) and a road's walkable
     * core are left open, silently, and a gate that no longer fits is dropped. No cell is ever red.
     */
    public static WallLayout of(final List<WallTrace.Point> points, final boolean closed, final List<WallTrace.Point> gatePoints,
      final WallLevels.Level level, final Ground ground, final Claim claim, @Nullable final Keep forgiving)
    {
        final List<WallTrace.Point> center = centerline(points, closed);
        final int half = level.towerSize() / 2;

        // Towers first: their footprint is taken out of the wall
        final List<Tower> towers = new ArrayList<>();
        final Set<Long> towerCells = new HashSet<>();
        final Set<Long> spared = new HashSet<>();
        final int[] causes = new int[6];
        final List<Boolean> grounded = new ArrayList<>();
        for (final WallTrace.Point point : points)
        {
            int low = Integer.MAX_VALUE;
            int high = Integer.MIN_VALUE;
            Status status = Status.OK;
            boolean road = false;
            // Centred on the wall's axis, which runs half a block past the trace's cells
            for (int dx = 1 - half; dx <= level.towerSize() - half; dx++)
            {
                for (int dz = 1 - half; dz <= level.towerSize() - half; dz++)
                {
                    if (!round(dx - 0.5, dz - 0.5, level.towerSize()))
                    {
                        continue;
                    }
                    final int x = point.x() + dx;
                    final int z = point.z() + dz;
                    towerCells.add(key(x, z));
                    final Terrain.Probe probe = ground.at(x, z);
                    // A standing wall's tower is never questioned (forgiving): only a hut's own cell is left out of it
                    final Status cell = forgiving == null ? statusOf(probe, claim, x, z) : forgiving.keep(x, z) ? Status.BLOCKED : Status.OK;
                    if (cell != Status.OK)
                    {
                        // Only its centre condemns a tower: a cell of its rim in a building's footprint or past the
                        // town's limit is left alone, the tower rises around it
                        if (forgiving == null && (dx == 0 || dx == 1) && (dz == 0 || dz == 1))
                        {
                            status = worse(status, cell);
                        }
                        spared.add(key(x, z));
                        continue;
                    }
                    // A road is another matter: no cell of a new tower may cut it
                    road |= forgiving == null && probe.road();
                    if (probe.loaded())
                    {
                        low = Math.min(low, probe.ground());
                        high = Math.max(high, probe.ground());
                    }
                }
            }
            if (status == Status.OK && road)
            {
                status = Status.BLOCKED;
                causes[ROUTE]++;
            }
            else if (status != Status.OK)
            {
                causes[status == Status.BLOCKED ? BATIMENT : HORS_VILLE]++;
            }
            grounded.add(low != Integer.MAX_VALUE);
            if (low == Integer.MAX_VALUE)
            {
                // Nothing known under it (not loaded here): it takes the wall's heights below
                low = 0;
                high = 0;
            }
            towers.add(new Tower(point.x() + 1 - half, point.z() + 1 - half, level.towerSize(), low + 1, high + level.height() + level.towerExtra(), high + level.height(),
              status, Math.max(0, center.indexOf(point))));
        }

        // Geometric assignment: every candidate cell within the wall's width of a centerline index's own segment,
        // excluding tower footprints, attributed to the first index that claims it. Proven to fully cover corners
        // (90° and 45°, see WallLayoutTest#outerCornerStaysCovered) since each segment's own distance test already
        // clamps to its shared endpoint.
        final int[] segmentOf = segments(points, closed, center.size());
        final double halfWidth = level.thickness() / 2.0;
        final int reach = (int) Math.ceil(halfWidth) + 1;
        final Map<Long, Integer> assignedIndex = new LinkedHashMap<>();
        final Map<Long, Terrain.Probe> assignedProbe = new HashMap<>();
        for (int i = 0; i < center.size(); i++)
        {
            final WallTrace.Point cell = center.get(i);
            final WallTrace.Point a = points.get(segmentOf[i]);
            final WallTrace.Point b = points.get((segmentOf[i] + 1) % points.size());
            for (int dx = -reach; dx <= reach; dx++)
            {
                for (int dz = -reach; dz <= reach; dz++)
                {
                    final int x = cell.x() + dx;
                    final int z = cell.z() + dz;
                    final long cellKey = key(x, z);
                    if (towerCells.contains(cellKey) || assignedIndex.containsKey(cellKey)
                          || distance(x + 0.5, z + 0.5, a.x() + 1.0, a.z() + 1.0, b.x() + 1.0, b.z() + 1.0) > halfWidth)
                    {
                        continue;
                    }
                    assignedIndex.put(cellKey, i);
                    assignedProbe.put(cellKey, ground.at(x, z));
                }
            }
        }

        // The local high ground of each index's whole tranche (not just its centre cell), so every cell across the
        // wall's width shares one crest instead of each reclamping to its own local ground (the main cause of the
        // "holes" on an uneven cross-section, see WallLayoutTest#lateralSlopeMakesOneTrancheUneven).
        final int[] g = new int[center.size()];
        final boolean[] hasG = new boolean[center.size()];
        Arrays.fill(g, Integer.MIN_VALUE);
        for (final Map.Entry<Long, Integer> entry : assignedIndex.entrySet())
        {
            final Terrain.Probe probe = assignedProbe.get(entry.getKey());
            final long cellKey = entry.getKey();
            if (probe.loaded() && (!probe.blocked() || forgiving != null && !forgiving.keep((int) (cellKey >> 32), (int) cellKey)))
            {
                final int i = entry.getValue();
                g[i] = Math.max(g[i], probe.ground());
                hasG[i] = true;
            }
        }
        // An index with no ground of its own (every assigned cell blocked or unloaded, or none assigned at all)
        // borrows its nearest neighbour's, wrapping a closed loop instead of only scanning forward (the old fix
        // for the leading unloaded cells ignored the wrap-around neighbour entirely, see
        // WallLayoutTest#closedLoopSeamIsNotFilledCircularly).
        fillMissingGround(g, hasG, closed);
        // A single-cell relief blip (one isolated block of noise, surrounded by otherwise consistent ground)
        // should not read as a step in the crest: the walkway passes over it smoothly instead of bumping up/down.
        despikeGround(g, closed);

        // The crest: this index's own ground plus the level's nominal height (same resting height as on flat
        // ground before), raised only where a neighbour's cliff forces it, so it climbs or descends at most one
        // block per cell — a ramp, never a cliff — wrapping a closed loop.
        final int[] w = new int[center.size()];
        for (int i = 0; i < center.size(); i++)
        {
            w[i] = g[i] + level.height();
        }
        lipschitzRelax(w, closed);

        // Each tower's walkway reads straight off the crest, so it always agrees with the wall beside it.
        // A single point has no centerline yet: its tower keeps its own heights.
        for (int t = 0; t < towers.size() && w.length > 0; t++)
        {
            final Tower tower = towers.get(t);
            final int walk = w[Math.min(tower.index(), w.length - 1)];
            final boolean known = grounded.get(t);
            towers.set(t, new Tower(tower.x(), tower.z(), tower.size(), known ? tower.bottom() : walk - level.height() + 1,
              known ? Math.max(tower.top(), walk + level.towerExtra()) : walk + level.towerExtra(), walk, tower.status(), tower.index()));
        }

        // Gates next: their footprint is taken out of the wall too
        final int depth = level.thickness() / 2 + 1;
        final List<Gate> gates = new ArrayList<>();
        final Set<Long> gateCells = new HashSet<>();
        final Set<Integer> gateIndexes = new HashSet<>();
        int ownGates = 0;
        for (final WallTrace.Point point : gatePoints)
        {
            // A gate on a trade road is the road's: it takes none of the gates a wall may have
            final boolean own = !ground.at(point.x(), point.z()).road();
            ownGates += own ? 1 : 0;
            final int index = center.indexOf(point);
            final int[] u = index < 0 ? null : direction(center, index, closed, towerCells);
            if (u == null && forgiving != null)
            {
                // A wall being improved never stops on a gate that no longer fits: the wall runs on, unbroken
                ownGates -= own ? 1 : 0;
                continue;
            }
            if (u == null)
            {
                // No longer on a straight stretch of the trace: shown red where it was
                final int at = index >= 0 ? g[index] : ground.at(point.x(), point.z()).ground();
                gates.add(new Gate(point.x(), point.z(), 1, 0, depth, at, at + level.height(), Status.BLOCKED, Math.max(0, index)));
                causes[PORTE]++;
                continue;
            }
            int floor = Integer.MAX_VALUE;
            Status status = Status.OK;
            for (int along = -GATE_HALF; along <= GATE_HALF; along++)
            {
                final int k = closed ? Math.floorMod(index + along, center.size()) : index + along;
                gateIndexes.add(k);
                for (int across = -depth; across <= depth; across++)
                {
                    final int x = point.x() + along * u[0] - across * u[1];
                    final int z = point.z() + along * u[1] + across * u[0];
                    gateCells.add(key(x, z));
                    final Terrain.Probe probe = ground.at(x, z);
                    if (forgiving == null)
                    {
                        status = worse(status, statusOf(probe, claim, x, z));
                    }
                    if (Math.abs(along) <= PASSAGE_HALF && probe.loaded() && (!probe.blocked() || forgiving != null && !forgiving.keep(x, z)))
                    {
                        floor = Math.min(floor, probe.ground());
                    }
                }
            }
            if (floor == Integer.MAX_VALUE)
            {
                floor = g[index];
            }
            if (status != Status.OK)
            {
                causes[status == Status.BLOCKED ? BATIMENT : HORS_VILLE]++;
            }
            // Past the most a wall may have, a gate shows red
            if (own && ownGates > WallLevels.MAX_GATES)
            {
                if (forgiving != null)
                {
                    ownGates--;
                    continue;
                }
                status = Status.BLOCKED;
                causes[TROP_DE_PORTES]++;
            }
            gates.add(new Gate(point.x(), point.z(), u[0], u[1], depth, floor, Math.max(floor + level.height(), w[index]), status, index));
        }

        // Columns: one uniform top per index (the crest), built from the cells assigned earlier, minus whatever a
        // gate has since claimed. A cell too deep below the crest (a ravine the ramp would have to bridge for too
        // long, see PLAFOND) is shown blocked instead of built impossibly tall.
        final Map<Long, Column> columns = new LinkedHashMap<>();
        int length = 0;
        for (int i = 0; i < center.size(); i++)
        {
            final WallTrace.Point cell = center.get(i);
            if (!towerCells.contains(key(cell.x(), cell.z())) && !gateIndexes.contains(i))
            {
                length++;
            }
        }
        for (final Map.Entry<Long, Integer> entry : assignedIndex.entrySet())
        {
            final long cellKey = entry.getKey();
            if (gateCells.contains(cellKey))
            {
                continue;
            }
            final int i = entry.getValue();
            final int x = (int) (cellKey >> 32);
            final int z = (int) cellKey;
            final Terrain.Probe probe = assignedProbe.get(cellKey);
            if (forgiving != null && probe.loaded())
            {
                // A hut's cell or a road's core stays open; anything else is built through, however deep or cluttered
                if (!probe.road() && !forgiving.keep(x, z))
                {
                    columns.put(cellKey, new Column(x, z, probe.ground() + 1, w[i], Status.OK, i, 0, 0));
                }
                continue;
            }
            // Not loaded here is no reason against a cell, forgiving or not: the server reads it
            final Status status = forgiving != null ? Status.OK : onRoad(probe, statusOf(probe, claim, x, z));
            if (status != Status.OK)
            {
                // Where it cannot stand, show the slice of wall that would cut through, at the crest
                columns.put(cellKey, new Column(x, z, w[i] - level.height() + 1, w[i], status, i, 0, 0));
                causes[status == Status.OUTSIDE ? HORS_VILLE : probe.blocked() ? BATIMENT : ROUTE]++;
                continue;
            }
            // Not loaded here: the server will read it; drawn at the wall's own height meanwhile
            final int bottom = probe.loaded() ? probe.ground() + 1 : w[i] - level.height() + 1;
            if (forgiving == null && w[i] - g[i] > level.height() + PLAFOND)
            {
                columns.put(cellKey, new Column(x, z, bottom, w[i], Status.BLOCKED, i, 0, 0));
                causes[RAVIN]++;
                continue;
            }
            columns.put(cellKey, new Column(x, z, bottom, w[i], status, i, 0, 0));
        }
        return new WallLayout(markRises(new ArrayList<>(columns.values()), w, center, closed), towers, gates, length, center, closed, towerCells, spared,
          ownGates, causes);
    }

    /**
     * Fills the indices with no ground of their own from the nearest index that has one (forward or backward,
     * whichever is closer), wrapping around a closed loop.
     */
    static void fillMissingGround(final int[] g, final boolean[] hasG, final boolean closed)
    {
        final int n = g.length;
        boolean anyKnown = false;
        for (final boolean known : hasG)
        {
            anyKnown |= known;
        }
        if (!anyKnown)
        {
            return;
        }
        final int[] filled = g.clone();
        for (int i = 0; i < n; i++)
        {
            if (hasG[i])
            {
                continue;
            }
            for (int d = 1; d < n; d++)
            {
                final int forward = closed ? Math.floorMod(i + d, n) : i + d;
                if (forward >= 0 && forward < n && hasG[forward])
                {
                    filled[i] = g[forward];
                    break;
                }
                final int backward = closed ? Math.floorMod(i - d, n) : i - d;
                if (backward >= 0 && backward < n && hasG[backward])
                {
                    filled[i] = g[backward];
                    break;
                }
            }
        }
        System.arraycopy(filled, 0, g, 0, n);
    }

    /**
     * Smooths away an isolated single-cell relief blip: an index whose ground differs from BOTH its neighbours by
     * exactly one block, while those neighbours themselves roughly agree with each other, is noise (a lone rock, a
     * single raised dirt block) rather than a real feature — it is flattened to its neighbours' level instead of
     * poking a one-block bump or dip into the crest. A genuine slope (neighbours disagreeing by more than one) is
     * left untouched.
     */
    static void despikeGround(final int[] g, final boolean closed)
    {
        final int n = g.length;
        if (n < 3)
        {
            return;
        }
        final int[] smoothed = g.clone();
        for (int i = 0; i < n; i++)
        {
            final int prev = closed ? Math.floorMod(i - 1, n) : Math.max(0, i - 1);
            final int next = closed ? Math.floorMod(i + 1, n) : Math.min(n - 1, i + 1);
            if (prev == i || next == i || prev == next)
            {
                continue;
            }
            if (Math.abs(g[prev] - g[next]) <= 1 && Math.abs(g[i] - g[prev]) == 1 && Math.abs(g[i] - g[next]) == 1)
            {
                smoothed[i] = Math.round((g[prev] + g[next]) / 2.0f);
            }
        }
        System.arraycopy(smoothed, 0, g, 0, n);
    }

    /**
     * Relaxes the crest so it never differs by more than one block between neighbours, by raising (never
     * lowering) whichever side is low until it is consistent — a ramp instead of a cliff, wrapping a closed loop.
     * Converges because every step only raises a value, bounded by the array's own maximum.
     */
    static void lipschitzRelax(final int[] w, final boolean closed)
    {
        final int n = w.length;
        if (n < 2)
        {
            return;
        }
        boolean changed = true;
        while (changed)
        {
            changed = false;
            for (int i = 0; i < n; i++)
            {
                final int prev = closed ? Math.floorMod(i - 1, n) : Math.max(0, i - 1);
                final int next = closed ? Math.floorMod(i + 1, n) : Math.min(n - 1, i + 1);
                final int raised = Math.max(w[i], Math.max(w[prev] - 1, w[next] - 1));
                if (raised != w[i])
                {
                    w[i] = raised;
                    changed = true;
                }
            }
        }
    }

    /**
     * Marks, for every column, the direction (if any) in which its index's crest climbs exactly one block FROM a
     * neighbour: a stair goes on the HIGHER of the two indices (replacing what would otherwise be a one-block-tall
     * wall blocking the step up from the lower one), facing the direction of ascent. A local one-cell dip between
     * two higher neighbours is a known rare edge case where only one of its two directions is kept.
     */
    private static List<Column> markRises(final List<Column> columns, final int[] w, final List<WallTrace.Point> center, final boolean closed)
    {
        final int n = w.length;
        if (n < 2)
        {
            return columns;
        }
        final int[] riseDx = new int[n];
        final int[] riseDz = new int[n];
        for (int i = 0; i < n; i++)
        {
            final int next = closed ? Math.floorMod(i + 1, n) : i + 1;
            if (!closed && next >= n)
            {
                continue;
            }
            final WallTrace.Point here = center.get(i);
            final WallTrace.Point there = center.get(next);
            if (w[next] == w[i] + 1)
            {
                // "there" (next) is higher: it gets the stair, facing the way you climb up to reach it.
                riseDx[next] = Integer.signum(there.x() - here.x());
                riseDz[next] = Integer.signum(there.z() - here.z());
            }
            else if (w[next] == w[i] - 1)
            {
                // "here" (i) is higher: it gets the stair, facing the way you climb up to reach it.
                riseDx[i] = Integer.signum(here.x() - there.x());
                riseDz[i] = Integer.signum(here.z() - there.z());
            }
        }
        final List<Column> marked = new ArrayList<>(columns.size());
        for (final Column column : columns)
        {
            marked.add(new Column(column.x(), column.z(), column.bottom(), column.top(), column.status(), column.index(),
              riseDx[column.index()], riseDz[column.index()]));
        }
        return marked;
    }

    /**
     * The straight axis (unit x or z step) of the trace around cell i when a whole gatehouse fits there, clear of the
     * towers; null otherwise. Gates only go on north-south or east-west stretches.
     */
    @Nullable
    private static int[] direction(final List<WallTrace.Point> center, final int i, final boolean closed, final Set<Long> towerCells)
    {
        final int n = center.size();
        if (!closed && (i - GATE_HALF < 0 || i + GATE_HALF >= n) || n < GATE_HALF * 2 + 1)
        {
            return null;
        }
        final WallTrace.Point here = center.get(i);
        final WallTrace.Point next = center.get(Math.floorMod(i + 1, n));
        final int ux = next.x() - here.x();
        final int uz = next.z() - here.z();
        for (int along = -GATE_HALF; along <= GATE_HALF; along++)
        {
            final WallTrace.Point cell = center.get(Math.floorMod(i + along, n));
            if (cell.x() != here.x() + along * ux || cell.z() != here.z() + along * uz)
            {
                return null;
            }
            // The gatehouse's turrets may touch a tower's side, not overlap it
            if (towerCells.contains(key(cell.x(), cell.z())))
            {
                return null;
            }
        }
        return new int[] {ux, uz};
    }

    /**
     * Every cell along the segments, in order, without repeating the shared ends.
     */
    /**
     * For each centerline cell, the index of the trace segment it lies on.
     */
    private static int[] segments(final List<WallTrace.Point> points, final boolean closed, final int size)
    {
        final int[] of = new int[size];
        int k = 0;
        final int segments = closed ? points.size() : points.size() - 1;
        for (int s = 0; s < segments && k < size; s++)
        {
            final List<WallTrace.Point> line = WallTrace.line(points.get(s), points.get((s + 1) % points.size()));
            for (int j = k == 0 ? 0 : 1; j < line.size() && k < size; j++)
            {
                of[k++] = s;
            }
        }
        return of;
    }

    /**
     * Distance from (px, pz) to the segment (ax, az)-(bx, bz).
     */
    private static double distance(final double px, final double pz, final double ax, final double az, final double bx, final double bz)
    {
        final double dx = bx - ax;
        final double dz = bz - az;
        final double length = dx * dx + dz * dz;
        final double t = length == 0 ? 0 : Math.max(0, Math.min(1, ((px - ax) * dx + (pz - az) * dz) / length));
        final double ex = px - (ax + t * dx);
        final double ez = pz - (az + t * dz);
        return Math.sqrt(ex * ex + ez * ez);
    }

    private static List<WallTrace.Point> centerline(final List<WallTrace.Point> points, final boolean closed)
    {
        final List<WallTrace.Point> cells = new ArrayList<>();
        final int segments = closed ? points.size() : points.size() - 1;
        for (int i = 0; i < segments; i++)
        {
            final List<WallTrace.Point> line = WallTrace.line(points.get(i), points.get((i + 1) % points.size()));
            cells.addAll(cells.isEmpty() ? line : line.subList(1, line.size()));
        }
        if (closed && cells.size() > 1)
        {
            cells.removeLast();
        }
        return cells;
    }

    /**
     * The cells around a trace where its own wall may stand: the ground there is read through the wall's blocks, the
     * same way in the planner and on the server.
     */
    public static java.util.Set<Long> ownCells(final List<WallTrace.Point> points, final boolean closed)
    {
        final java.util.Set<Long> cells = new java.util.HashSet<>();
        final int reach = GATE_HALF + 3;
        for (int i = 0; i < points.size(); i++)
        {
            if (i + 1 < points.size() || closed && points.size() > 2)
            {
                for (final WallTrace.Point cell : WallTrace.line(points.get(i), points.get((i + 1) % points.size())))
                {
                    for (int dx = -reach; dx <= reach; dx++)
                    {
                        for (int dz = -reach; dz <= reach; dz++)
                        {
                            cells.add(key(cell.x() + dx, cell.z() + dz));
                        }
                    }
                }
            }
        }
        return cells;
    }

    /**
     * Masonry on a road's walkable core would cut it: the road may only be crossed through a gate's passage.
     */
    private static Status onRoad(final Terrain.Probe probe, final Status status)
    {
        return status == Status.OK && probe.road() ? Status.BLOCKED : status;
    }

    /**
     * Only two things stop a wall on a cell: the town's limit, and a building of the town (the ground reader flags its
     * footprint, already one block wider than the building: no further margin). Ground the client has not loaded is
     * no reason: the server reads it.
     */
    private static Status statusOf(final Terrain.Probe probe, final Claim claim, final int x, final int z)
    {
        if (!claim.contains(x, z))
        {
            return Status.OUTSIDE;
        }
        return probe.blocked() ? Status.BLOCKED : Status.OK;
    }

    private static Status worse(final Status a, final Status b)
    {
        return a.ordinal() >= b.ordinal() ? a : b;
    }

    private static long key(final int x, final int z)
    {
        return ((long) x << 32) | (z & 0xFFFFFFFFL);
    }
}
