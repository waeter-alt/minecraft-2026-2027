package fr.kodistan.interregne.cite.rues;

import fr.kodistan.interregne.cite.CiteBounds;
import fr.kodistan.interregne.cite.CiteCirculation;
import fr.kodistan.interregne.cite.CiteCirculation.Path;
import fr.kodistan.interregne.cite.CiteCirculation.Zone;
import fr.kodistan.interregne.cite.CiteClearance;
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
import net.minecraft.core.Direction;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.StairBlock;
import net.minecraft.world.level.block.state.BlockState;

import org.jetbrains.annotations.Nullable;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.HashMap;
import java.util.IdentityHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;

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
        final List<Element> owned = plan.elements.stream().filter(e -> OWN_GROUND.contains(e.kind())).toList();
        final CiteCirculation circ = plan.circulation;
        final List<Zone> cleared = new ArrayList<>();
        final Map<String, Integer> ranks = new HashMap<>();
        if (circ != null)
        {
            circ.squares.stream().filter(Zone::drawn).forEach(cleared::add);
            circ.cleared.stream().filter(Zone::drawn).forEach(cleared::add);
            for (final Path path : circ.paths)
            {
                ranks.put(path.id(), path.rank());
            }
        }
        final long seed = site.seed();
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
        if (circ != null)
        {
            level(plan, terrain, circ, kind, ground);
        }
        final Map<Line, int[]> levels = new IdentityHashMap<>();
        final Map<Line, Gutter> gutters = new IdentityHashMap<>();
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
                            canal(canalAt[i], levels.get(canalAt[i]), bridgeAt(plan, x, z), plan.clearance(), c, x, z, g, seed);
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

    private static int index(final int x, final int z)
    {
        return (x - MIN_X) * H + (z - MIN_Z);
    }

    private static byte kindAt(final byte[] kind, final int x, final int z)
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
     */
    private static void level(final CitePlan plan, final CiteTerrain terrain, final CiteCirculation circ, final byte[] kind, final short[] ground)
    {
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
    private static void canal(final Line canal, final int[] levels, @Nullable final Zone declared, final CiteClearance mask, final Canvas c, final int x,
      final int z, final int g, final long seed)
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
            // path band (the foot of the great stair, between the Crescent bridge and landing D) is quay too
            final boolean nearBridge = phase < BRIDGE_LEN + 2 || phase > BRIDGE_EVERY - 2 || declared != null;
            if (!nearBridge && (int) Math.floor(along) % 6 == 3 && hit[0] > canal.width() / 2 + 0.5 && !mask.reservedNear(x, z, 1))
            {
                c.set(x, street + 1, z, Mats.BORNE.get());
            }
        }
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
