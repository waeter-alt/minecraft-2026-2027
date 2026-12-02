package fr.kodistan.interregne.cite.rues;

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

import java.util.Arrays;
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
 * Buildings, gates, bridges and the great stair keep their own ground.
 */
public final class Rues implements CiteStructure
{
    public static final String ID = "rues";

    private static final int MIN_X = -520;
    private static final int MAX_X = 560;
    private static final int MIN_Z = -440;
    private static final int MAX_Z = 470;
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
                final boolean road = canal == null && !place && (onRoad(plan, cx, cz) || (inside && quay(plan, cx, cz)));
                if ((canal == null && !place && !road) || within(owned, cx, cz) || terrain.water(x, z) != Integer.MIN_VALUE)
                {
                    continue;
                }
                final int i = index(x, z);
                kind[i] = canal != null ? CANAL : place ? PLACE : inside ? ROAD : TRACK;
                ground[i] = (short) terrain.ground(x, z);
                canalAt[i] = canal;
            }
        }
        final Map<Line, int[]> levels = new IdentityHashMap<>();
        for (final Line canal : plan.canals)
        {
            levels.put(canal, waterLevels(canal, terrain));
        }
        for (int x = MIN_X; x <= MAX_X; x++)
        {
            for (int z = MIN_Z; z <= MAX_Z; z++)
            {
                final int i = index(x, z);
                final int g = ground[i];
                switch (kind[i])
                {
                    case CANAL -> canal(canalAt[i], levels.get(canalAt[i]), c, x, z, g, seed);
                    case PLACE -> c.set(x, g, z, square(places, seed, x, g, z));
                    case ROAD ->
                    {
                        c.set(x, g, z, street(plan, seed, x, g, z));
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
     * Where a paved neighbour is one block higher, a stair climbs toward it on this cell (the way up in two half steps).
     */
    private static void ramp(final Canvas c, final byte[] kind, final short[] ground, final int x, final int z, final int g, final long seed)
    {
        for (final Direction d : new Direction[] {Direction.NORTH, Direction.EAST, Direction.SOUTH, Direction.WEST})
        {
            final int nx = x + d.getStepX();
            final int nz = z + d.getStepZ();
            final byte k = kindAt(kind, nx, nz);
            if ((k == ROAD || k == PLACE) && ground[index(nx, nz)] == g + 1)
            {
                final BlockState stair = Brush.noise(seed, x, g, z) < 0.5 ? Blocks.STONE_BRICK_STAIRS.defaultBlockState() : Blocks.COBBLESTONE_STAIRS.defaultBlockState();
                c.set(x, g + 1, z, stair.setValue(StairBlock.FACING, d));
                return;
            }
        }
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
            if (Geo.distToPolyline(canal.points(), false, x, z) <= canal.width() / 2 + 1 + QUAY)
            {
                return true;
            }
        }
        return false;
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
    private static void canal(final Line canal, final int[] levels, final Canvas c, final int x, final int z, final int g, final long seed)
    {
        final double[] hit = closest(canal.points(), x + 0.5, z + 0.5);
        final double along = hit[1];
        final int idx = Math.min(levels.length - 1, (int) ((along + 12) / BRIDGE_EVERY));
        final int level = levels[idx];
        final double phase = Math.floorMod((int) Math.floor(along) - BRIDGE_AT, BRIDGE_EVERY) + (along - Math.floor(along));
        final boolean bridge = phase < BRIDGE_LEN;
        final boolean parapet = phase < 1 || phase >= BRIDGE_LEN - 1;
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
                if (hit[0] > canal.width() / 2 - 1.0)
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
            // A bollard now and then along the quay, never near a bridge
            final boolean nearBridge = phase < BRIDGE_LEN + 2 || phase > BRIDGE_EVERY - 2;
            if (!nearBridge && (int) Math.floor(along) % 6 == 3 && hit[0] > canal.width() / 2 + 0.5)
            {
                c.set(x, street + 1, z, Mats.BORNE.get());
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
    private static BlockState street(final CitePlan plan, final long seed, final int x, final int y, final int z)
    {
        double depth = -1;
        double centre = Double.MAX_VALUE;
        double width = 0;
        for (final Line road : plan.roads)
        {
            final double d = Geo.distToPolyline(road.points(), false, x + 0.5, z + 0.5);
            if (d <= road.width() / 2 && road.width() / 2 - d > depth)
            {
                depth = road.width() / 2 - d;
                centre = d;
                width = road.width();
            }
        }
        for (final Line canal : plan.canals)
        {
            final double reach = canal.width() / 2 + 1 + QUAY;
            final double d = Geo.distToPolyline(canal.points(), false, x + 0.5, z + 0.5);
            if (d <= reach && reach - d > depth)
            {
                depth = reach - d;
                centre = Double.MAX_VALUE;
            }
        }
        if (depth < 1.0)
        {
            return Mats.DALLE_QUAI.get();
        }
        final double n = Brush.noise(seed, x, y, z);
        if (width >= 9 && centre < 0.9)
        {
            return n < 0.5 ? Palettes.PIERRE_USEE.get() : Blocks.MOSSY_COBBLESTONE.defaultBlockState();
        }
        return n < 0.42 ? Palettes.PAVE.get() : n < 0.74 ? Mats.PAVE_B.get() : n < 0.82 ? Blocks.ANDESITE.defaultBlockState()
          : n < 0.89 ? Blocks.MOSSY_COBBLESTONE.defaultBlockState() : n < 0.95 ? Blocks.TUFF.defaultBlockState() : Blocks.PACKED_MUD.defaultBlockState();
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
