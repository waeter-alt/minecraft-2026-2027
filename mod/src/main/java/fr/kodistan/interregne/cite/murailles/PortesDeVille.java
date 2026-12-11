package fr.kodistan.interregne.cite.murailles;

import fr.kodistan.interregne.cite.CitePlan;
import fr.kodistan.interregne.cite.CiteWalls.Opening;
import fr.kodistan.interregne.cite.build.Brush;
import fr.kodistan.interregne.cite.build.Canvas;
import fr.kodistan.interregne.cite.build.Palette.Roof;
import fr.kodistan.interregne.cite.build.Palettes;
import fr.kodistan.interregne.cite.build.Site;
import fr.kodistan.interregne.cite.murailles.Rempart.CityGate;
import fr.kodistan.interregne.cite.murailles.Rempart.Cote;
import fr.kodistan.interregne.cite.rues.Rues;
import net.minecraft.core.Direction;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.LanternBlock;
import net.minecraft.world.level.block.state.BlockState;

import java.util.function.IntBinaryOperator;

/**
 * The city gates of the inner walls (conception B2a §4.2 a, models R2 and R5): a square tower astride each passage, the
 * passage plus three blocks each side along the wall and two blocks out of each face. A round arch of dressed voussoirs on
 * both faces with a raised portcullis behind the city one, a hall at the level of the wall walk with windows, a gable roof
 * of red tiles along the wall, banners and lanterns either side of the arch. The wall walk goes through the hall by a door
 * in each end wall, so it stays continuous. Everything is decided from (s, d) in the frame of the wall, so the diagonal
 * walls get the same tower as a straight one.
 */
public final class PortesDeVille extends Murailles.Pass
{
    public static final String ID = "portes_de_ville";

    /** How far the tower rises above the wall walk. */
    public static final int RISE = 8;
    /** Height of the hall's door in the end walls, and its half width across the wall (the lane of the walk). */
    public static final int DOOR_HEIGHT = 3;
    public static final double DOOR_HALF = 2;

    /**
     * How far inside the edge of the opening the piers start: half a block, so a street of the plan crossing the wall a little
     * askew keeps its whole width under the vault (the curtain's own passage starts 1.5 in).
     */
    public static final double PASSAGE_INSET = 0.5;

    private static final BlockState AIR = Blocks.AIR.defaultBlockState();
    private static final Roof ROOF = Palettes.TUILE_ROUGE;

    @Override
    public void build(final Site site)
    {
        final Rempart rempart = Rempart.of(site);
        final Rues.Grid grid = site.plan() == null ? null : Rues.grid(site.plan());
        for (final CityGate g : rempart.cityGates())
        {
            draw(site.planCanvas(), rempart, grid, g);
        }
    }

    /**
     * The floor of the hall at s along the wall: the wall walk itself, which may climb a block or two across the tower, so
     * the walk goes on through it without a step taller than a block.
     */
    public static int floorAt(final CityGate g, final double s)
    {
        return g.cote().walkAt(Math.max(g.s0(), Math.min(g.s1(), s)));
    }

    /** The lowest floor of the hall: the vault and the string course are set from it. */
    public static int floor(final CityGate g)
    {
        int low = Integer.MAX_VALUE;
        for (double s = g.s0(); s <= g.s1() + 1e-9; s += 0.5)
        {
            low = Math.min(low, floorAt(g, s));
        }
        return low;
    }

    /** The highest floor of the hall. */
    public static int highFloor(final CityGate g)
    {
        int high = Integer.MIN_VALUE;
        for (double s = g.s0(); s <= g.s1() + 1e-9; s += 0.5)
        {
            high = Math.max(high, floorAt(g, s));
        }
        return high;
    }

    /** The top of the tower's walls; the roof starts on the course above. */
    public static int top(final CityGate g)
    {
        return highFloor(g) + RISE;
    }

    /** The highest air block of the passage at {@code off} from its middle along the wall: a round arch on its springers. */
    static int archTop(final CityGate g, final double off)
    {
        final Opening o = g.opening();
        final double clear = o.half() - PASSAGE_INSET;
        final int crown = floor(g) - 2;
        final double t = Math.min(1, Math.abs(off) / clear);
        return crown - (int) Math.round(3 * (1 - Math.sqrt(1 - t * t)));
    }

    /** Whether a column at s along the wall is under the passage of this gate. */
    public static boolean inPassage(final CityGate g, final double s)
    {
        return Math.abs(s - g.opening().s()) <= g.opening().half() - PASSAGE_INSET;
    }

    static void draw(final Canvas c, final Rempart r, final Rues.Grid grid, final CityGate g)
    {
        final Cote w = g.cote();
        final Opening o = g.opening();
        final int floor = floor(g);
        final int top = top(g);
        final long seed = 6151L * (w.index + 11) + Math.round(o.s());
        final double over = 1;
        int x0 = Integer.MAX_VALUE;
        int z0 = Integer.MAX_VALUE;
        int x1 = Integer.MIN_VALUE;
        int z1 = Integer.MIN_VALUE;
        for (final double s : new double[] {g.s0() - over - 1, g.s1() + over + 1})
        {
            for (final double d : new double[] {g.d0() - over - 1, g.d1() + over + 1})
            {
                final double[] p = w.at(s, d);
                x0 = Math.min(x0, (int) Math.floor(p[0]));
                z0 = Math.min(z0, (int) Math.floor(p[1]));
                x1 = Math.max(x1, (int) Math.ceil(p[0]));
                z1 = Math.max(z1, (int) Math.ceil(p[1]));
            }
        }
        for (int x = x0; x <= x1; x++)
        {
            for (int z = z0; z <= z1; z++)
            {
                final double s = w.s(x + 0.5, z + 0.5);
                final double d = w.d(x + 0.5, z + 0.5);
                if (s >= g.s0() && s <= g.s1() && d >= g.d0() && d < g.d1())
                {
                    column(c, r, grid, g, x, z, s, d, floorAt(g, s), floor, top, seed);
                }
            }
        }
        roof(c, g, x0, z0, x1, z1, top + 1);
        dressing(c, r, grid, g, x0, z0, x1, z1, floor);
    }

    /** The level the street passes at under the tower, or the ground. */
    private static int street(final Rempart r, final Rues.Grid grid, final int x, final int z)
    {
        final int g = r.ground.applyAsInt(x, z);
        final int level = grid == null ? Integer.MIN_VALUE : grid.level(x, z);
        return Math.max(g, level);
    }

    private static void column(final Canvas c, final Rempart r, final Rues.Grid grid, final CityGate g, final int x, final int z, final double s, final double d,
      final int floor, final int course, final int top, final long seed)
    {
        final IntBinaryOperator ground = r.ground;
        final int earth = ground.applyAsInt(x, z);
        final int base = street(r, grid, x, z);
        final double off = s - g.opening().s();
        final boolean passage = inPassage(g, s);
        final boolean cityFace = d < g.d0() + 1;
        final boolean fieldFace = d >= g.d1() - 1;
        final boolean face = cityFace || fieldFace;
        final boolean end = s < g.s0() + 1 || s > g.s1() - 1;
        final boolean corner = face && end;
        final boolean door = end && Math.abs(d) < DOOR_HALF;
        final int arch = passage ? Math.max(base + 3, archTop(g, off)) : Integer.MIN_VALUE;
        for (int y = Math.min(earth, base) - 3; y <= top; y++)
        {
            final BlockState state;
            if (passage && y > base && y <= arch)
            {
                state = AIR;
            }
            else if (passage && y <= base)
            {
                // The street paves the floor; under it, the footing
                state = y == base ? Palettes.PAVE.get() : Pierre.core();
            }
            else if (passage && y == arch + 1)
            {
                // The voussoirs, a keystone in the middle, on both faces
                state = face ? (Math.abs(off) < 0.75 ? Blocks.CHISELED_STONE_BRICKS.defaultBlockState() : Pierre.course()) : Pierre.face(seed, x, y, z, y - base);
            }
            else if (!face && !end && y > floor && y <= top)
            {
                // The hall, open up to the roof
                state = AIR;
            }
            else if (!face && !end && y == floor)
            {
                state = Palettes.PLANCHER.get();
            }
            else if (door && y > floor && y <= floor + DOOR_HEIGHT)
            {
                state = AIR;
            }
            else if (door && y == floor + DOOR_HEIGHT + 1)
            {
                state = Pierre.course();
            }
            else if (face && y >= base && y <= base + 1 && !passage)
            {
                state = Pierre.socle();
            }
            else if (face && y == course)
            {
                state = Pierre.cordon();
            }
            else if (y == top && (face || end))
            {
                state = Pierre.course();
            }
            else if (corner)
            {
                state = Math.floorMod(y, 2) == 0 ? Pierre.course() : Palettes.PIERRE.get();
            }
            else if (face || end)
            {
                state = Pierre.face(seed, x, y, z, y - base);
            }
            else
            {
                state = Pierre.core();
            }
            c.set(x, y, z, state);
        }
        // Where the hall floor climbs a block with the walk, a step
        if (!face && (!end || door))
        {
            for (final Direction dir : Direction.Plane.HORIZONTAL)
            {
                final int nx = x + dir.getStepX();
                final int nz = z + dir.getStepZ();
                final double ns = g.cote().s(nx + 0.5, nz + 0.5);
                if (g.holds(nx, nz) && floorAt(g, ns) == floor - 1)
                {
                    c.set(x, floor, z, Blocks.SPRUCE_STAIRS.defaultBlockState().setValue(net.minecraft.world.level.block.StairBlock.FACING, dir.getOpposite()));
                    break;
                }
            }
        }
        // Windows of the hall: two high openings in each face between the corners, glazed
        final double a = Math.abs(off);
        if (face && !end && ((a >= 2.5 && a < 3.5) || (a >= 6.5 && a < 7.5)))
        {
            for (int y = floor + 2; y <= floor + 4; y++)
            {
                c.set(x, y, z, Palettes.VITRE.get());
            }
        }
        // The portcullis, raised: bars under the arch just behind the city face, with teeth
        if (passage && d >= g.d0() + 1 && d < g.d0() + 2 && arch - 1 > base + 2)
        {
            c.set(x, arch, z, Blocks.IRON_BARS.defaultBlockState());
            if (Math.floorMod((int) Math.round(off), 2) == 0 && arch - 2 > base + 2)
            {
                c.set(x, arch - 1, z, Blocks.IRON_BARS.defaultBlockState());
            }
        }
        // Lanterns under the vault, down the middle of the passage
        if (passage && Math.abs(off) < 0.75 && Math.abs(d) < 3 && Math.floorMod((int) Math.floor(d + 10), 3) == 0)
        {
            c.set(x, arch, z, hanging());
        }
    }

    private static BlockState hanging()
    {
        final BlockState l = Palettes.LANTERNE_SUSPENDUE.get();
        return l.hasProperty(LanternBlock.HANGING) ? l.setValue(LanternBlock.HANGING, true) : l;
    }

    /** The height of the roof's surface over (s, d), or Integer.MIN_VALUE off it: two slopes falling from a ridge along the wall. */
    static int roofTop(final CityGate g, final double s, final double d, final int base)
    {
        final double over = eaves(g);
        if (s < g.s0() - over || s > g.s1() + over || d < g.d0() - over || d >= g.d1() + over)
        {
            return Integer.MIN_VALUE;
        }
        final double mid = (g.d0() + g.d1()) / 2;
        final double half = (g.d1() - g.d0()) / 2 + over;
        return base + (int) Math.floor(half - Math.abs(d - mid) - 0.5);
    }

    /**
     * The eaves' reach past the walls: one block on a straight wall, none on a diagonal one. On a diagonal the rows of the
     * slope are rasterised steps that touch each other by their corners only: an eave there hung in the air, and so did
     * every stair not filled down to its lower neighbour (CiteStructuresTest, nothing floats).
     */
    private static double eaves(final CityGate g)
    {
        final Cote w = g.cote();
        return Math.abs(w.nx) < 1e-6 || Math.abs(w.nz) < 1e-6 ? 1 : 0;
    }

    private static void roof(final Canvas c, final CityGate g, final int x0, final int z0, final int x1, final int z1, final int base)
    {
        final Cote w = g.cote();
        final double mid = (g.d0() + g.d1()) / 2;
        final boolean diagonal = eaves(g) == 0;
        for (int x = x0; x <= x1; x++)
        {
            for (int z = z0; z <= z1; z++)
            {
                final double s = w.s(x + 0.5, z + 0.5);
                final double d = w.d(x + 0.5, z + 0.5);
                final int t = roofTop(g, s, d, base);
                if (t == Integer.MIN_VALUE)
                {
                    continue;
                }
                final boolean overhang = s < g.s0() || s > g.s1();
                final boolean onWalls = d < g.d0() + 1 || d >= g.d1() - 1;
                // Fill down to the lowest neighbour so a steep slope shows no hole; a gable end is walled in stone
                int lowest = t;
                for (final Direction dir : Direction.Plane.HORIZONTAL)
                {
                    final int nx = x + dir.getStepX();
                    final int nz = z + dir.getStepZ();
                    final int nt = roofTop(g, w.s(nx + 0.5, nz + 0.5), w.d(nx + 0.5, nz + 0.5), base);
                    lowest = Math.min(lowest, nt == Integer.MIN_VALUE ? base - 1 : nt);
                }
                if (!overhang)
                {
                    final boolean gable = s < g.s0() + 1 || s > g.s1() - 1;
                    for (int y = base; y < t; y++)
                    {
                        if (gable)
                        {
                            c.set(x, y, z, Palettes.PIERRE.get());
                        }
                        else if (y > lowest || (diagonal && y == lowest) || onWalls || (Math.abs(d - mid) < 0.5 && y == t - 1))
                        {
                            c.set(x, y, z, ROOF.full().get());
                            c.roofFill(x, y, z);
                        }
                    }
                }
                // Toward the ridge: the cardinal closest to the way across the wall back to its middle
                final double side = d - mid;
                final double vx = -Math.signum(side) * w.nx;
                final double vz = -Math.signum(side) * w.nz;
                final Direction up = Math.abs(vx) >= Math.abs(vz) ? (vx > 0 ? Direction.EAST : Direction.WEST) : (vz > 0 ? Direction.SOUTH : Direction.NORTH);
                final int ux = x + up.getStepX();
                final int uz = z + up.getStepZ();
                final int upper = roofTop(g, w.s(ux + 0.5, uz + 0.5), w.d(ux + 0.5, uz + 0.5), base);
                if (Math.abs(side) < 0.5 || upper == Integer.MIN_VALUE)
                {
                    // The ridge: a half-block cap
                    c.set(x, t, z, ROOF.slab().slab(false));
                }
                else if (upper >= t)
                {
                    c.set(x, t, z, ROOF.stairs().stairs(up, false));
                    c.roof(x, t, z);
                }
                else
                {
                    c.set(x, t, z, ROOF.full().get());
                    c.roofFill(x, t, z);
                }
            }
        }
    }

    /** Banners and lanterns either side of the arch, on both faces. */
    private static void dressing(final Canvas c, final Rempart r, final Rues.Grid grid, final CityGate g, final int x0, final int z0, final int x1, final int z1, final int floor)
    {
        final Cote w = g.cote();
        final Opening o = g.opening();
        final double clear = o.half() - PASSAGE_INSET;
        for (int side = -1; side <= 1; side += 2)
        {
            for (int face = 0; face < 2; face++)
            {
                final double s = o.s() + side * (clear + 1.5);
                final double d = face == 0 ? g.d0() - 0.5 : g.d1() + 0.5;
                final double[] p = w.at(s, d);
                final int x = (int) Math.floor(p[0]);
                final int z = (int) Math.floor(p[1]);
                // Facing away from the tower: the cardinal closest to the face's outward normal
                final double vx = (face == 0 ? -1 : 1) * w.nx;
                final double vz = (face == 0 ? -1 : 1) * w.nz;
                final Direction out = Math.abs(vx) >= Math.abs(vz) ? (vx > 0 ? Direction.EAST : Direction.WEST) : (vz > 0 ? Direction.SOUTH : Direction.NORTH);
                // Walk back toward the tower to the first cell inside it: the banner and the lantern hang on that face
                int hx = x;
                int hz = z;
                for (int k = 0; k < 3 && !g.holds(hx, hz); k++)
                {
                    hx -= out.getStepX();
                    hz -= out.getStepZ();
                }
                if (!g.holds(hx, hz))
                {
                    continue;
                }
                final int fx = hx + out.getStepX();
                final int fz = hz + out.getStepZ();
                if (g.holds(fx, fz))
                {
                    continue;
                }
                final int base = street(r, grid, fx, fz);
                final boolean banner = Pierre.banniere(c, fx, floor - 2, fz, out);
                // Under the cloth, never through it
                final int corbel = banner ? Math.min(base + 5, floor - 2 - Pierre.BANNIERE_RANGS) : base + 5;
                if (corbel < floor - 3 && corbel - 1 > base + 2)
                {
                    // A lantern hanging from a corbel on the face, well above the heads
                    c.set(fx, corbel, fz, Blocks.STONE_BRICK_STAIRS.defaultBlockState()
                      .setValue(net.minecraft.world.level.block.StairBlock.FACING, out.getOpposite())
                      .setValue(net.minecraft.world.level.block.StairBlock.HALF, net.minecraft.world.level.block.state.properties.Half.TOP));
                    c.set(fx, corbel - 1, fz, hanging());
                }
            }
        }
    }
}
