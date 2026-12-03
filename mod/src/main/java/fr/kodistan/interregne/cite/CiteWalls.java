package fr.kodistan.interregne.cite;

import fr.kodistan.interregne.cite.CitePlan.Geo;
import fr.kodistan.interregne.cite.CitePlan.Line;
import fr.kodistan.interregne.cite.CitePlan.Tower;
import org.jetbrains.annotations.Nullable;

import java.util.function.IntBinaryOperator;

import java.util.ArrayList;
import java.util.List;

/**
 * Ramparts of the imperial city as a pure model: which columns are wall, how high, where the crenels and the gate passages are.
 * The wall top follows the ground in steps (highest ground within 12 blocks along the wall), so a wall on a slope climbs in stairs
 * instead of growing a cliff on its low side.
 */
public final class CiteWalls
{
    private static final int OUTER_THICKNESS = 6;
    private static final int INNER_THICKNESS = 6;
    private static final int INNER_HEIGHT    = 13;
    private static final int WINDOW          = 12;
    private static final int TOWER_EXTRA     = 5;
    private static final int PARAPET         = 3;

    /** What a column of wall looks like; the generator turns it into blocks. */
    public record Column(int top, int walkway, boolean parapet, boolean merlon, int passage, boolean tower)
    {
    }

    /** A passage through a wall: where along it (s), how far each way (half), how high above the ground, and the road that opens it. */
    public record Opening(double s, double half, int height, String road)
    {
    }

    /** One straight stretch of wall, from a to b; {@code top[s]} is the wall top at each block along it. */
    public static final class Segment
    {
        public final double[] a;
        public final double[] b;
        public final double   length;
        public final int      thickness;
        public final boolean  outer;
        public final int[]    top;
        public final List<Opening> openings = new ArrayList<>();

        Segment(final double[] a, final double[] b, final int thickness, final boolean outer)
        {
            this.a = a;
            this.b = b;
            this.length = Geo.dist(a[0], a[1], b[0], b[1]);
            this.thickness = thickness;
            this.outer = outer;
            this.top = new int[(int) Math.ceil(length) + 1];
        }

        public double along(final double x, final double z)
        {
            return ((x - a[0]) * (b[0] - a[0]) + (z - a[1]) * (b[1] - a[1])) / length;
        }

        public double[] at(final double s)
        {
            final double t = s / length;
            return new double[] {a[0] + t * (b[0] - a[0]), a[1] + t * (b[1] - a[1])};
        }
    }

    private final IntBinaryOperator terrain;
    private final List<Segment> segments = new ArrayList<>();
    private final List<Tower>   towers;
    private final int[]         towerTop;
    private final double        centerX;
    private final double        centerZ;

    public CiteWalls(final CitePlan plan, final CiteTerrain terrain)
    {
        this(plan, terrain::ground);
    }

    public CiteWalls(final CitePlan plan, final IntBinaryOperator terrain)
    {
        this.terrain = terrain;
        this.towers = plan.towers;
        double cx = 0;
        double cz = 0;
        for (final double[] p : plan.hexagon)
        {
            cx += p[0] / plan.hexagon.length;
            cz += p[1] / plan.hexagon.length;
        }
        this.centerX = cx;
        this.centerZ = cz;

        for (int i = 0; i < plan.hexagon.length; i++)
        {
            segments.add(new Segment(plan.hexagon[i], plan.hexagon[(i + 1) % plan.hexagon.length], OUTER_THICKNESS, true));
        }
        for (final Line wall : plan.innerWalls)
        {
            segments.add(new Segment(wall.points()[0], wall.points()[1], INNER_THICKNESS, false));
        }
        for (final Segment seg : segments)
        {
            profile(seg, seg.outer ? plan.wallHeight : INNER_HEIGHT);
            for (final Line road : plan.roads)
            {
                openings(seg, road, stopsShort(plan, road));
            }
        }
        towerTop = new int[towers.size()];
        for (int i = 0; i < towers.size(); i++)
        {
            final Tower t = towers.get(i);
            int max = Integer.MIN_VALUE;
            for (int dx = (int) -t.r(); dx <= t.r(); dx += 3)
            {
                for (int dz = (int) -t.r(); dz <= t.r(); dz += 3)
                {
                    if (dx * dx + dz * dz <= t.r() * t.r())
                    {
                        max = Math.max(max, terrain.applyAsInt((int) (t.x() + dx), (int) (t.z() + dz)));
                    }
                }
            }
            towerTop[i] = max + plan.wallHeight + TOWER_EXTRA;
        }
    }

    private void profile(final Segment seg, final int height)
    {
        final int[] ground = new int[seg.top.length];
        for (int s = 0; s < ground.length; s++)
        {
            final double[] p = seg.at(Math.min(s, seg.length));
            ground[s] = terrain.applyAsInt((int) Math.floor(p[0]), (int) Math.floor(p[1]));
        }
        for (int s = 0; s < ground.length; s++)
        {
            int max = Integer.MIN_VALUE;
            for (int k = Math.max(0, s - WINDOW); k <= Math.min(ground.length - 1, s + WINDOW); k++)
            {
                max = Math.max(max, ground[k]);
            }
            // Even steps read as deliberate stairs rather than noise
            seg.top[s] = ((max + height) / 2) * 2;
        }
    }

    /**
     * Whether a road ending near a wall must stop there instead of going through: an alley (rank 3) or a path leading to a
     * corner or a door. Only the streets the plan means as passages (and the old roads) pierce the wall at their end.
     */
    private static boolean stopsShort(final CitePlan plan, final Line road)
    {
        final CiteCirculation.Path path = plan.circulation == null ? null : plan.circulation.path(road.name());
        return path != null && (path.rank() >= 3 || path.end() != null);
    }

    private static void openings(final Segment seg, final Line road, final boolean stopsShort)
    {
        final double[][] pts = road.points();
        final double half = road.width() / 2 + 2;
        final int height = road.width() >= 10 ? 10 : 7;
        for (int i = 0; i + 1 < pts.length; i++)
        {
            if (Geo.crosses(pts[i], pts[i + 1], seg.a, seg.b))
            {
                final double[] hit = Geo.intersection(pts[i], pts[i + 1], seg.a, seg.b);
                seg.openings.add(new Opening(seg.along(hit[0], hit[1]), half, height, road.name()));
            }
        }
        if (stopsShort)
        {
            return;
        }
        // A road that stops right at a wall (the side gates, the two posterns) goes through it too
        for (final double[] end : new double[][] {pts[0], pts[pts.length - 1]})
        {
            if (Geo.distToSegment(end[0], end[1], seg.a, seg.b) < 5)
            {
                seg.openings.add(new Opening(Math.max(0, Math.min(seg.length, seg.along(end[0], end[1]))), half, height, road.name()));
            }
        }
    }

    public List<Segment> segments()
    {
        return segments;
    }

    public List<Tower> towers()
    {
        return towers;
    }

    public int towerTop(final int i)
    {
        return towerTop[i];
    }

    /** The wall at this column, or null. */
    @Nullable
    public Column column(final int x, final int z)
    {
        final double cx = x + 0.5;
        final double cz = z + 0.5;
        for (int i = 0; i < towers.size(); i++)
        {
            final Tower t = towers.get(i);
            final double d = Geo.dist(cx, cz, t.x(), t.z());
            if (d <= t.r())
            {
                final int top = towerTop[i];
                final boolean rim = d > t.r() - 1.5;
                final double arc = (Math.atan2(cz - t.z(), cx - t.x()) + Math.PI) * t.r();
                return new Column(top, top - PARAPET, rim, rim && Math.floorMod((int) Math.floor(arc / 2), 2) == 0, 0, true);
            }
        }
        for (final Segment seg : segments)
        {
            final double d = Geo.distToSegment(cx, cz, seg.a, seg.b);
            if (d > seg.thickness / 2.0)
            {
                continue;
            }
            final double s = seg.along(cx, cz);
            if (s < -seg.thickness || s > seg.length + seg.thickness)
            {
                continue;
            }
            final int top = seg.top[(int) Math.max(0, Math.min(seg.top.length - 1, Math.round(s)))];
            final boolean edge = d > seg.thickness / 2.0 - 1;
            final boolean parapet = edge && (!seg.outer || outerSide(seg, cx, cz));
            final boolean merlon = parapet && Math.floorMod((int) Math.floor(s / 2), 2) == 0;
            int passage = 0;
            for (final Opening o : seg.openings)
            {
                final double off = Math.abs(s - o.s());
                if (off <= o.half())
                {
                    final double k = off / o.half();
                    passage = Math.max(passage, (int) Math.round(o.height() - 3 * k * k));
                }
            }
            return new Column(top, top - PARAPET, parapet || (seg.outer && edge), merlon, passage, false);
        }
        return null;
    }

    /** True on the half of an outer wall that faces the countryside. */
    private boolean outerSide(final Segment seg, final double x, final double z)
    {
        final double nx = -(seg.b[1] - seg.a[1]);
        final double nz = seg.b[0] - seg.a[0];
        final double sideP = (x - seg.a[0]) * nx + (z - seg.a[1]) * nz;
        final double sideC = (centerX - seg.a[0]) * nx + (centerZ - seg.a[1]) * nz;
        return (sideP > 0) != (sideC > 0);
    }

    /** Distance below which a column may be wall; lets the generator skip the walls quickly far from them. */
    public boolean near(final int x, final int z)
    {
        for (final Tower t : towers)
        {
            if (Geo.dist(x, z, t.x(), t.z()) <= t.r() + 2)
            {
                return true;
            }
        }
        for (final Segment seg : segments)
        {
            if (Geo.distToSegment(x, z, seg.a, seg.b) <= seg.thickness)
            {
                return true;
            }
        }
        return false;
    }
}
