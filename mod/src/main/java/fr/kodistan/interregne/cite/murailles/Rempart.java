package fr.kodistan.interregne.cite.murailles;

import fr.kodistan.interregne.cite.CitePlan;
import fr.kodistan.interregne.cite.CitePlan.Geo;
import fr.kodistan.interregne.cite.CiteWalls;
import fr.kodistan.interregne.cite.CiteWalls.Opening;
import fr.kodistan.interregne.cite.CiteWalls.Segment;
import net.minecraft.core.Direction;

import java.util.ArrayList;
import java.util.List;
import java.util.function.IntBinaryOperator;

/**
 * The geometry of the ramparts, shared by the curtain walls, the towers and the gate: each straight stretch of wall with
 * its own frame (s along it, d across it, positive toward the countryside), its smoothed height, and the round towers
 * that stand at its joints and along it. Pure: built from the plan and a ground function, no block is drawn here.
 */
public final class Rempart
{
    /** Thickness of the outer wall and of the inner ones. */
    public static final int OUTER = 6;
    public static final int INNER = 4;
    /** Blocks of the wall above the walkway: the parapet and its merlons. */
    public static final int PARAPET = 3;

    /** Where a south gate cuts the wall: the châtelet draws everything inside this box itself. */
    public static final int[] GATE = {-20, 138, 19, 160};

    public enum Kind
    {
        /** Big drum tower of a corner of the enclosure. */
        COIN,
        /** The tower of the north point of the hexagon. */
        BASTION,
        /** A tower along the wall: half of it juts outside. */
        FLANC,
        /** Meeting of two inner walls, or of an inner wall with the enclosure. */
        JONCTION,
        /** A tower of the south gate (drawn by the gate itself). */
        PORTE
    }

    /** A round tower: centre cell, radius, and the floor level of its main room (the wall walk where it meets one). */
    public record Round(String id, Kind kind, int x, int z, int r, int floor, Direction out)
    {
        public boolean contains(final double px, final double pz, final double margin)
        {
            return Geo.dist(px, pz, x, z) <= r + margin;
        }
    }

    /** One straight stretch of wall in its own frame. */
    public static final class Cote
    {
        public final int     index;
        public final Segment seg;
        public final boolean outer;
        public final double  tx;
        public final double  tz;
        /** Unit normal toward the countryside (for an inner wall, an arbitrary side). */
        public final double  nx;
        public final double  nz;
        public final int     thickness;
        /** Wall top at each block along it, at most one block of change from one to the next. */
        public final int[]   top;

        Cote(final int index, final Segment seg, final double centreX, final double centreZ)
        {
            this.index = index;
            this.seg = seg;
            this.outer = seg.outer;
            this.thickness = seg.thickness;
            this.tx = (seg.b[0] - seg.a[0]) / seg.length;
            this.tz = (seg.b[1] - seg.a[1]) / seg.length;
            double px = -tz;
            double pz = tx;
            if (outer && (seg.a[0] - centreX) * px + (seg.a[1] - centreZ) * pz < 0)
            {
                px = -px;
                pz = -pz;
            }
            this.nx = px;
            this.nz = pz;
            this.top = seg.top.clone();
        }

        public double s(final double x, final double z)
        {
            return (x - seg.a[0]) * tx + (z - seg.a[1]) * tz;
        }

        public double d(final double x, final double z)
        {
            return (x - seg.a[0]) * nx + (z - seg.a[1]) * nz;
        }

        /** The block centre on the line of the wall at s, moved d across it. */
        public double[] at(final double s, final double d)
        {
            return new double[] {seg.a[0] + tx * s + nx * d, seg.a[1] + tz * s + nz * d};
        }

        public int topAt(final double s)
        {
            return top[(int) Math.max(0, Math.min(top.length - 1, Math.round(s)))];
        }

        public int walkAt(final double s)
        {
            return topAt(s) - PARAPET;
        }

        /** The cardinal direction closest to the outward normal. */
        public Direction out()
        {
            return Math.abs(nx) >= Math.abs(nz) ? (nx > 0 ? Direction.EAST : Direction.WEST) : (nz > 0 ? Direction.SOUTH : Direction.NORTH);
        }

        /**
         * The cardinal direction to face for a piece sticking out toward the countryside at this block: the best cardinal
         * of the normal, or the second best when that leaves the stretch on the wrong side (diagonal walls).
         */
        public Direction out(final int x, final int z)
        {
            final Direction first = out();
            final Direction second = Math.abs(nx) >= Math.abs(nz) ? (nz > 0 ? Direction.SOUTH : Direction.NORTH) : (nx > 0 ? Direction.EAST : Direction.WEST);
            final double here = d(x + 0.5, z + 0.5);
            final boolean firstOut = d(x + 0.5 + first.getStepX(), z + 0.5 + first.getStepZ()) > here + 0.01;
            if (firstOut)
            {
                // At a very diagonal angle alternate the two, so the face is a staircase rather than a row of one kind
                if (Math.abs(Math.abs(nx) - Math.abs(nz)) < 0.3 && Math.floorMod(x + z, 2) == 1
                      && d(x + 0.5 + second.getStepX(), z + 0.5 + second.getStepZ()) > here + 0.01)
                {
                    return second;
                }
                return first;
            }
            return second;
        }

        /** The opening whose passage covers this s, or null. */
        public Opening opening(final double s)
        {
            Opening best = null;
            for (final Opening o : seg.openings)
            {
                if (Math.abs(s - o.s()) <= o.half() && (best == null || o.half() > best.half()))
                {
                    best = o;
                }
            }
            return best;
        }
    }

    public final CitePlan             plan;
    public final IntBinaryOperator    ground;
    public final CiteWalls            walls;
    public final List<Cote>           cotes  = new ArrayList<>();
    public final List<Round>          rounds = new ArrayList<>();
    public final double               centreX;
    public final double               centreZ;

    public static Rempart of(final fr.kodistan.interregne.cite.build.Site site)
    {
        return new Rempart(site.plan(), new fr.kodistan.interregne.cite.CiteTerrain(site.plan())::ground);
    }

    public Rempart(final CitePlan plan, final IntBinaryOperator ground)
    {
        this.plan = plan;
        this.ground = ground;
        this.walls = new CiteWalls(plan, ground);
        double cx = 0;
        double cz = 0;
        for (final double[] p : plan.hexagon)
        {
            cx += p[0] / plan.hexagon.length;
            cz += p[1] / plan.hexagon.length;
        }
        this.centreX = cx;
        this.centreZ = cz;
        int i = 0;
        for (final Segment seg : walls.segments())
        {
            final Cote cote = new Cote(i++, seg, cx, cz);
            smooth(cote);
            cotes.add(cote);
        }
        corners();
        junctions();
        flanks();
        levelAtTowers();
        levelAtGate();
    }

    /** Floor of the south gatehouse: at least the walk of the walls that reach it, and 19 blocks above the road. */
    public int gateFloor;

    private void levelAtGate()
    {
        int floor = ground.applyAsInt(0, 150) + 19;
        for (final Cote c : cotes)
        {
            if (!c.outer)
            {
                continue;
            }
            final double s = Math.max(0, Math.min(c.seg.length, c.s(0.5, 150.5)));
            if (Geo.distToSegment(0.5, 150.5, c.seg.a, c.seg.b) < 8)
            {
                floor = Math.max(floor, c.walkAt(s));
            }
        }
        gateFloor = floor;
        for (final Cote c : cotes)
        {
            if (!c.outer || Geo.distToSegment(0.5, 150.5, c.seg.a, c.seg.b) > 8)
            {
                continue;
            }
            final double sc = c.s(0.5, 150.5);
            for (int s = 0; s < c.top.length; s++)
            {
                if (Math.abs(s - sc) <= 24)
                {
                    c.top[s] = Math.max(c.top[s], gateFloor + PARAPET);
                }
            }
            for (int pass = 0; pass < 2; pass++)
            {
                for (int s = 1; s < c.top.length; s++)
                {
                    c.top[s] = Math.max(c.top[s], c.top[s - 1] - 1);
                }
                for (int s = c.top.length - 2; s >= 0; s--)
                {
                    c.top[s] = Math.max(c.top[s], c.top[s + 1] - 1);
                }
            }
        }
        for (int i = 0; i < rounds.size(); i++)
        {
            final Round r = rounds.get(i);
            if (r.kind() == Kind.PORTE)
            {
                rounds.set(i, new Round(r.id(), r.kind(), r.x(), r.z(), r.r(), gateFloor, r.out()));
            }
        }
    }

    /** Caps the change of the wall top at one block per step, taking the higher of the two ways, so the walk can be climbed. */
    private static void smooth(final Cote c)
    {
        final int[] t = c.top;
        for (int i = 0; i < t.length; i++)
        {
            // Back to the plain "highest ground around + height" level, then rounded
            t[i] = c.seg.top[i];
        }
        // A dip of a few blocks between two higher stretches is bridged: a wall built by hand runs level over a hollow
        // (the face just gets taller there) instead of sagging into a V
        final int[] filled = t.clone();
        for (int i = 0; i < t.length; i++)
        {
            int left = Integer.MIN_VALUE;
            int right = Integer.MIN_VALUE;
            for (int k = Math.max(0, i - HOLLOW_SPAN); k <= i; k++)
            {
                left = Math.max(left, t[k]);
            }
            for (int k = i; k <= Math.min(t.length - 1, i + HOLLOW_SPAN); k++)
            {
                right = Math.max(right, t[k]);
            }
            filled[i] = Math.max(t[i], Math.min(left, right) - HOLLOW_DEPTH);
        }
        System.arraycopy(filled, 0, t, 0, t.length);
        for (int pass = 0; pass < 2; pass++)
        {
            for (int i = 1; i < t.length; i++)
            {
                t[i] = Math.max(t[i], t[i - 1] - 1);
            }
            for (int i = t.length - 2; i >= 0; i--)
            {
                t[i] = Math.max(t[i], t[i + 1] - 1);
            }
        }
    }

    private static final int HOLLOW_SPAN  = 60;
    private static final int HOLLOW_DEPTH = 3;

    private void corners()
    {
        int n = 0;
        for (int i = 0; i < walls.towers().size(); i++)
        {
            final CitePlan.Tower t = walls.towers().get(i);
            final int x = (int) Math.round(t.x());
            final int z = (int) Math.round(t.z());
            rounds.add(new Round("coin" + n++, Kind.COIN, x, z, (int) Math.round(t.r()), 0, outward(x, z)));
        }
        // The north point of the hexagon
        final double[] north = plan.hexagon[0];
        rounds.add(new Round("bastion", Kind.BASTION, (int) north[0], (int) north[1], 14, 0, Direction.NORTH));
        // The two towers of the south gate
        rounds.add(new Round("porte_ouest", Kind.PORTE, -12, 153, 6, 0, Direction.SOUTH));
        rounds.add(new Round("porte_est", Kind.PORTE, 12, 153, 6, 0, Direction.SOUTH));
    }

    private void junctions()
    {
        int n = 0;
        for (final Cote c : cotes)
        {
            if (c.outer)
            {
                continue;
            }
            for (final double[] end : new double[][] {c.seg.a, c.seg.b})
            {
                final int x = (int) Math.round(end[0]);
                final int z = (int) Math.round(end[1]);
                boolean known = false;
                for (final Round r : rounds)
                {
                    if (Geo.dist(r.x(), r.z(), x, z) < 10)
                    {
                        known = true;
                    }
                }
                if (!known)
                {
                    rounds.add(new Round("jonction" + n++, Kind.JONCTION, x, z, 8, 0, outward(x, z)));
                }
            }
        }
    }

    /** Towers along the outer wall, a few dozen blocks apart, never on an opening, a corner or the gate. */
    private void flanks()
    {
        int n = 0;
        for (final Cote c : cotes)
        {
            if (!c.outer)
            {
                continue;
            }
            final double spacing = 52;
            final int count = Math.max(1, (int) Math.round(c.seg.length / spacing));
            for (int k = 0; k < count; k++)
            {
                final double s = c.seg.length * (k + 0.5) / count;
                final double[] p = c.at(s, 3);
                final int x = (int) Math.round(p[0] - 0.5);
                final int z = (int) Math.round(p[1] - 0.5);
                boolean ok = true;
                for (final Round r : rounds)
                {
                    ok &= Geo.dist(r.x(), r.z(), x, z) > r.r() + 16;
                }
                for (final Opening o : c.seg.openings)
                {
                    ok &= Math.abs(s - o.s()) > o.half() + 12;
                }
                ok &= !inGate(x, z, 24);
                if (ok)
                {
                    rounds.add(new Round("flanc" + n++, Kind.FLANC, x, z, 6, 0, c.out()));
                }
            }
        }
    }

    /** The floor of every tower is the highest walk of the walls that reach it, and those walls are lifted to meet it. */
    private void levelAtTowers()
    {
        for (int i = 0; i < rounds.size(); i++)
        {
            final Round r = rounds.get(i);
            if (r.kind() == Kind.PORTE)
            {
                continue;
            }
            int floor = Integer.MIN_VALUE;
            for (final Cote c : cotes)
            {
                final double d = Math.abs(c.d(r.x() + 0.5, r.z() + 0.5));
                final double s = c.s(r.x() + 0.5, r.z() + 0.5);
                if (d <= r.r() + 3 && s >= -r.r() && s <= c.seg.length + r.r())
                {
                    floor = Math.max(floor, c.walkAt(Math.max(0, Math.min(c.seg.length, s))));
                }
            }
            if (floor == Integer.MIN_VALUE)
            {
                int g = Integer.MIN_VALUE;
                for (int dx = -r.r(); dx <= r.r(); dx += 3)
                {
                    for (int dz = -r.r(); dz <= r.r(); dz += 3)
                    {
                        g = Math.max(g, ground.applyAsInt(r.x() + dx, r.z() + dz));
                    }
                }
                floor = g + plan.wallHeight - PARAPET;
            }
            rounds.set(i, new Round(r.id(), r.kind(), r.x(), r.z(), r.r(), floor, r.out()));
            // The walls end at this floor: the walk reaches the tower without a step
            for (final Cote c : cotes)
            {
                final double d = Math.abs(c.d(r.x() + 0.5, r.z() + 0.5));
                if (d > r.r() + 3)
                {
                    continue;
                }
                final double sc = c.s(r.x() + 0.5, r.z() + 0.5);
                for (int s = 0; s < c.top.length; s++)
                {
                    final double off = Math.abs(s - sc);
                    if (off <= r.r() + 2)
                    {
                        c.top[s] = Math.max(c.top[s], floor + PARAPET);
                    }
                }
                for (int pass = 0; pass < 2; pass++)
                {
                    for (int s = 1; s < c.top.length; s++)
                    {
                        c.top[s] = Math.max(c.top[s], c.top[s - 1] - 1);
                    }
                    for (int s = c.top.length - 2; s >= 0; s--)
                    {
                        c.top[s] = Math.max(c.top[s], c.top[s + 1] - 1);
                    }
                }
            }
        }
    }

    private Direction outward(final int x, final int z)
    {
        final double dx = x - centreX;
        final double dz = z - centreZ;
        return Math.abs(dx) >= Math.abs(dz) ? (dx > 0 ? Direction.EAST : Direction.WEST) : (dz > 0 ? Direction.SOUTH : Direction.NORTH);
    }

    /** How far past the city face of a wall the raised ground of a terre-plein is read (beyond the gap it fills). */
    private static final double BANK_PROBE = 5;

    /**
     * The level the city-side foot of an outer wall is filled to where the palace platform stops a few blocks short of it, or
     * Integer.MIN_VALUE. Left at the low city ground, that strip is a slot a dozen blocks deep between the platform and the wall,
     * and the wall-walk stairs opened at its bottom: from the platform nobody reached the north walks.
     */
    public int bank(final Cote w, final double s)
    {
        if (!w.outer || plan == null)
        {
            return Integer.MIN_VALUE;
        }
        final double[] p = w.at(s, -w.thickness / 2.0 - BANK_PROBE);
        final double[] f = w.at(s, -w.thickness / 2.0 - 1.5);
        if (roundAt(p[0], p[1], 0) != null)
        {
            return Integer.MIN_VALUE;
        }
        for (final CitePlan.Element e : plan.elements)
        {
            if (e.kind().equals("plateforme") && e.shape().contains(p[0], p[1]))
            {
                final int behind = ground.applyAsInt((int) Math.floor(p[0]), (int) Math.floor(p[1]));
                final int foot = ground.applyAsInt((int) Math.floor(f[0]), (int) Math.floor(f[1]));
                return behind - foot >= 3 ? behind : Integer.MIN_VALUE;
            }
        }
        return Integer.MIN_VALUE;
    }

    /** How far a city gate tower runs past each side of its passage, along the wall. */
    public static final int GATE_TOWER_SIDE = 3;
    /** How far a city gate tower juts out of each face of its wall. */
    public static final int GATE_TOWER_JUT  = 2;

    /**
     * The square gate tower standing astride a passage of an inner wall (PortesDeVille draws it over the curtain, which no
     * longer dresses the passage there; the thresholds keep off it): in the frame of its wall, s0..s1 along it and d0..d1
     * across it, the passage in the middle.
     */
    public record CityGate(Cote cote, Opening opening, double s0, double s1, double d0, double d1)
    {
        public boolean contains(final double x, final double z, final double margin)
        {
            final double s = cote.s(x, z);
            final double d = cote.d(x, z);
            return s >= s0 - margin && s <= s1 + margin && d >= d0 - margin && d < d1 + margin;
        }

        /** Whether the centre of block (x, z) is inside. */
        public boolean holds(final int x, final int z)
        {
            return contains(x + 0.5, z + 0.5, 0);
        }
    }

    private List<CityGate> cityGates;

    /** One gate tower per passage of an inner wall, unless a junction tower already stands on it. */
    public List<CityGate> cityGates()
    {
        if (cityGates == null)
        {
            final List<CityGate> out = new ArrayList<>();
            for (final Cote c : cotes)
            {
                if (c.outer)
                {
                    continue;
                }
                for (final Opening o : c.seg.openings)
                {
                    final double[] mid = c.at(o.s(), 0);
                    if (roundAt(mid[0], mid[1], o.half() + GATE_TOWER_SIDE) != null)
                    {
                        continue;
                    }
                    final double half = c.thickness / 2.0;
                    out.add(new CityGate(c, o, o.s() - o.half() - GATE_TOWER_SIDE, o.s() + o.half() + GATE_TOWER_SIDE, -half - GATE_TOWER_JUT, half + GATE_TOWER_JUT));
                }
            }
            cityGates = List.copyOf(out);
        }
        return cityGates;
    }

    /** The city gate tower whose box holds block (x, z), or null. */
    public CityGate cityGateAt(final int x, final int z)
    {
        for (final CityGate g : cityGates())
        {
            if (g.holds(x, z))
            {
                return g;
            }
        }
        return null;
    }

    public static boolean inGate(final double x, final double z, final double margin)
    {
        return x >= GATE[0] - margin && x <= GATE[2] + margin && z >= GATE[1] - margin;
    }

    /** The round tower that holds this block (within {@code margin} of its edge), or null. */
    public Round roundAt(final double x, final double z, final double margin)
    {
        for (final Round r : rounds)
        {
            if (r.contains(x, z, margin))
            {
                return r;
            }
        }
        return null;
    }

    public List<Round> rounds(final Kind kind)
    {
        return rounds.stream().filter(r -> r.kind() == kind).toList();
    }
}
