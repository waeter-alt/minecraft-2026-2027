package fr.kodistan.interregne.cite.murailles;

import fr.kodistan.interregne.cite.CitePlan;
import fr.kodistan.interregne.cite.CitePlan.Element;
import fr.kodistan.interregne.cite.CitePlan.Geo;
import fr.kodistan.interregne.cite.CitePlan.Line;
import fr.kodistan.interregne.cite.CiteWalls.Opening;
import fr.kodistan.interregne.cite.build.Brush;
import fr.kodistan.interregne.cite.build.Canvas;
import fr.kodistan.interregne.cite.build.Palettes;
import fr.kodistan.interregne.cite.murailles.Rempart.Cote;
import net.minecraft.core.Direction;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.LanternBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.minecraft.world.level.block.state.properties.Half;
import net.minecraft.world.level.block.state.properties.SlabType;

import java.util.List;
import java.util.function.BiPredicate;

/**
 * Draws a stretch of wall: a battered foot, buttresses, a walk with a parapet and merlons, machicolations and timber
 * hoardings in stretches, hanging turrets, vaulted passages with a raised portcullis, flights of stairs up from the
 * city. Everything is decided from (s, d) in the frame of the stretch, so a diagonal wall gets the same details as a
 * straight one.
 */
public final class Courtines
{
    enum Feature
    {
        NONE, BUTTRESS, MACH, HOURD, TURRET, GATE
    }

    private static final BlockState AIR = Blocks.AIR.defaultBlockState();

    private Courtines()
    {
    }

    /**
     * Draws the stretch on every block {@code keep} accepts (null: all of them), then its stairs and turrets.
     */
    public static void draw(final Canvas c, final Rempart r, final Cote w, final BiPredicate<Integer, Integer> keep)
    {
        final Feature[] features = features(r, w);
        final List<Escaliers.Run> runs = Escaliers.runs(r, w);
        final double reach = w.thickness / 2.0 + (w.outer ? 6 : 3);
        final double[] a = w.seg.a;
        final double[] b = w.seg.b;
        final int x0 = (int) Math.floor(Math.min(a[0], b[0]) - reach);
        final int x1 = (int) Math.ceil(Math.max(a[0], b[0]) + reach);
        final int z0 = (int) Math.floor(Math.min(a[1], b[1]) - reach);
        final int z1 = (int) Math.ceil(Math.max(a[1], b[1]) + reach);
        final long seed = 7919L * (w.index + 3);
        final List<Integer> posts = w.outer ? guardPostSpots(r, w, features, runs, keep) : List.of();
        final boolean[] covered = covered(r, w, features, runs, posts);
        for (int x = x0; x <= x1; x++)
        {
            for (int z = z0; z <= z1; z++)
            {
                if (keep != null && !keep.test(x, z))
                {
                    continue;
                }
                final double s = w.s(x + 0.5, z + 0.5);
                final double d = w.d(x + 0.5, z + 0.5);
                if (s < 0 || s > w.seg.length || Math.abs(d) > reach || r.roundAt(x, z, w.outer ? 0.5 : 0.0) != null)
                {
                    continue;
                }
                column(c, r, w, features, covered, runs, x, z, s, d, seed);
            }
        }
        if (w.outer)
        {
            arcadeDressing(c, r, w, features, keep, x0, z0, x1, z1);
            turrets(c, r, w, features, keep);
            for (final int s0 : posts)
            {
                final double[] mid = w.at(s0, 0);
                guardPost(c, w, s0, (int) Math.floor(mid[0]), (int) Math.floor(mid[1]), w.walkAt(s0));
            }
        }
        Habillage.dress(c, r, w, keep);
    }

    // ---------------------------------------------------------------------------------------------------------------
    // What each stretch of the wall is doing along its length

    static Feature[] features(final Rempart r, final Cote w)
    {
        final int n = w.top.length;
        final boolean side = linksCorners(r, w);
        final Feature[] f = new Feature[n];
        for (int s = 0; s < n; s++)
        {
            f[s] = Feature.NONE;
            if (!w.outer)
            {
                if (Math.floorMod(s, 26) < 2)
                {
                    f[s] = Feature.BUTTRESS;
                }
                continue;
            }
            if (side && Math.floorMod(s + 31 * w.index, 130) >= 70 && Math.floorMod(s + 31 * w.index, 130) < 100 && !nearTower(r, w, s))
            {
                f[s] = Feature.HOURD;
            }
            else if (Math.floorMod(s + 17 * w.index, 130) < 44)
            {
                f[s] = Feature.MACH;
            }
            else if (Math.floorMod(s, 22) < 3)
            {
                f[s] = Feature.BUTTRESS;
            }
            if (f[s] != Feature.HOURD && besideTower(r, w, s))
            {
                // Machicolations run on, unbroken, for 8 blocks each side of a tower
                f[s] = Feature.MACH;
            }
        }
        if (w.outer)
        {
            for (final Opening o : w.seg.openings)
            {
                // ... and of a gate, past its pilasters
                for (int k = (int) Math.floor(o.s() - o.half() - 14); k <= (int) Math.ceil(o.s() + o.half() + 14); k++)
                {
                    if (k >= 0 && k < n && f[k] != Feature.HOURD)
                    {
                        f[k] = Feature.MACH;
                    }
                }
            }
        }
        for (final double s : turretSpots(r, w))
        {
            for (int k = (int) Math.floor(s - 6); k <= (int) Math.ceil(s + 6); k++)
            {
                if (k >= 0 && k < n)
                {
                    f[k] = Feature.TURRET;
                }
            }
        }
        for (final Opening o : w.seg.openings)
        {
            for (int k = (int) Math.floor(o.s() - o.half() - 6); k <= (int) Math.ceil(o.s() + o.half() + 6); k++)
            {
                if (k >= 0 && k < n)
                {
                    f[k] = Feature.GATE;
                }
            }
        }
        return f;
    }

    /**
     * The side walls of the enclosure, from one corner tower to the next, carry the timber hoardings. Chosen by role rather than by
     * slope: on the reduced enclosure these walls are no longer parallel to an axis, and a slope test would drop every hoarding.
     */
    static boolean linksCorners(final Rempart r, final Cote w)
    {
        return w.outer && atCorner(r, w.seg.a) && atCorner(r, w.seg.b);
    }

    private static boolean atCorner(final Rempart r, final double[] p)
    {
        for (final Rempart.Round t : r.rounds(Rempart.Kind.COIN))
        {
            if (Geo.dist(t.x(), t.z(), p[0], p[1]) <= 2)
            {
                return true;
            }
        }
        return false;
    }

    /** A hoarding would run into a tower's ring: leave the stretch to the plain wall. */
    private static boolean nearTower(final Rempart r, final Cote w, final int s)
    {
        final double[] p = w.at(s, 3.5);
        for (final Rempart.Round t : r.rounds)
        {
            if (Geo.dist(t.x(), t.z(), p[0], p[1]) <= t.r() + 8)
            {
                return true;
            }
        }
        return false;
    }

    /** Within 8 blocks of the drum of a tower, along the wall. */
    private static boolean besideTower(final Rempart r, final Cote w, final int s)
    {
        final double[] p = w.at(s, 0);
        for (final Rempart.Round t : r.rounds)
        {
            final double d = Geo.dist(t.x(), t.z(), p[0], p[1]);
            if (d > t.r() && d <= t.r() + 8)
            {
                return true;
            }
        }
        return false;
    }

    /** Hanging turrets: halfway between two towers, never on a passage. */
    private static double[] turretSpots(final Rempart r, final Cote w)
    {
        if (!w.outer)
        {
            return new double[0];
        }
        final int count = Math.max(1, (int) Math.round(w.seg.length / 68));
        final double[] spots = new double[count + 1];
        int n = 0;
        for (int k = 0; k <= count; k++)
        {
            final double s = w.seg.length * k / count;
            final double[] p = w.at(s, 3.5);
            boolean ok = s > 14 && s < w.seg.length - 14 && !Rempart.inGate(p[0], p[1], 14);
            for (final Opening o : w.seg.openings)
            {
                ok &= Math.abs(s - o.s()) > o.half() + 14;
            }
            for (final Rempart.Round t : r.rounds)
            {
                ok &= Geo.dist(t.x(), t.z(), p[0], p[1]) > t.r() + 12;
            }
            if (ok)
            {
                spots[n++] = s;
            }
        }
        final double[] out = new double[n];
        System.arraycopy(spots, 0, out, 0, n);
        return out;
    }

    // ---------------------------------------------------------------------------------------------------------------
    // One column of wall

    private static void column(final Canvas c, final Rempart r, final Cote w, final Feature[] features, final boolean[] covered, final List<Escaliers.Run> runs, final int x,
      final int z, final double s, final double d, final long seed)
    {
        final int t = w.thickness;
        final double half = t / 2.0;
        final int k = (int) Math.floor(d + half);
        final int g = r.ground.applyAsInt(x, z);
        final int walk = w.walkAt(s);
        final Feature f = hoardingRow(w, features, s, d);
        final Opening o = w.opening(s);
        final Direction out = w.out(x, z);

        if (k >= 0 && k < t)
        {
            body(c, r, w, f, features, covered, o, runs, x, z, s, k, g, walk, out, seed);
        }
        else if (k >= t)
        {
            // The flower bed and the foot step along the wall stop where a path of the plan runs: nothing on the way
            if (k - t < 2 || !onPath(r, x, z))
            {
                ring(c, w, f, o, x, z, s, k, g, walk, out, seed);
            }
        }
        else if (k < 0 && !onPath(r, x, z))
        {
            final int bank = r.bank(w, s);
            final int foot = Math.max(g, bank);
            if (bank > g)
            {
                // Terre-plein: the platform runs on to the wall, the stair door and the foot step open at its level
                for (int y = g; y < bank; y++)
                {
                    c.set(x, y, z, Blocks.DIRT.defaultBlockState());
                }
                c.set(x, bank, z, Blocks.GRASS_BLOCK.defaultBlockState());
            }
            if (k >= -3)
            {
                foot(c, w, f, o, Escaliers.entrance(runs, s), x, z, k, foot, out, seed);
            }
        }
    }

    private static Feature featureAt(final Feature[] features, final double s)
    {
        return features[(int) Math.max(0, Math.min(features.length - 1, Math.round(s)))];
    }

    /**
     * The feature of a column, except that a hoarding is decided for the whole row of blocks across the wall (along its main
     * outward direction): on a sloping side wall the s of one row spans a few blocks, and a gallery whose end cut that row would
     * leave its roof hanging over a plain parapet. On a wall parallel to an axis the row has one s, and nothing changes.
     */
    private static Feature hoardingRow(final Cote w, final Feature[] features, final double s, final double d)
    {
        final Feature f = featureAt(features, s);
        if (!w.outer || f == Feature.GATE || f == Feature.TURRET)
        {
            return f;
        }
        final Direction o = w.out();
        final double along = w.tx * o.getStepX() + w.tz * o.getStepZ();
        final double across = w.nx * o.getStepX() + w.nz * o.getStepZ();
        final Feature row = featureAt(features, s - d * along / across);
        if (row == Feature.HOURD)
        {
            return row;
        }
        if (f == Feature.HOURD)
        {
            return row == Feature.GATE || row == Feature.TURRET ? Feature.NONE : row;
        }
        return f;
    }

    private static boolean onPath(final Rempart r, final int x, final int z)
    {
        return r.plan != null && r.plan.clearance().reserved(x, z);
    }

    private static void body(final Canvas c, final Rempart r, final Cote w, final Feature f, final Feature[] features, final boolean[] covered, final Opening o,
      final List<Escaliers.Run> runs, final int x, final int z, final double s, final int k, final int g, final int walk, final Direction out, final long seed)
    {
        final int t = w.thickness;
        final boolean outerEdge = k == t - 1;
        final boolean innerEdge = k == 0;
        final boolean mach = f == Feature.MACH && w.outer;
        // The passage through the wall at this column, measured from the middle of the opening
        int arch = -1;
        boolean jamb = false;
        if (o != null)
        {
            final double off = Math.abs(s - o.s());
            final double clear = o.half() - 1.5;
            if (off <= clear)
            {
                // A lintel always stays under the walk, so the walk crosses the passage
                arch = Math.min(walk - g - 2, o.height() - (int) Math.round(2.5 * (off / clear) * (off / clear)));
            }
            else
            {
                jamb = true;
            }
        }
        // A blind arcade in the countryside face: the outer course is set back between two jambs, under an arch of dressed stone
        final int q = o == null && f == Feature.NONE && walk - g >= 13 && k >= t - 2 ? arcadeCell(w, features, s) : -1;
        final int arcTop = q > 0 && q < ARCADE ? arcadeTop(q, walk) : Integer.MIN_VALUE;
        for (int y = g - 3; y <= walk; y++)
        {
            final int rel = walk - y;
            final BlockState state;
            if (outerEdge && arcTop != Integer.MIN_VALUE && y >= g + 3 && y <= arcTop)
            {
                state = (q == 1 || q == ARCADE - 1) && y == arcTop ? stairTop(q == 1 ? along(w).getOpposite() : along(w)) : AIR;
            }
            else if (outerEdge && q >= 0 && (q == 0 || q == ARCADE || y == arcTop + 1) && y >= g + 3 && y <= arcadeTop(ARCADE / 2, walk) + 1)
            {
                state = q == ARCADE / 2 ? Blocks.CHISELED_STONE_BRICKS.defaultBlockState() : Pierre.course();
            }
            else if (k == t - 2 && arcTop != Integer.MIN_VALUE && y >= g + 3 && y <= arcTop)
            {
                // The back of the bay
                state = Pierre.face(seed, x, y, z, y - g);
            }
            else if (arch > 0 && y > g && y <= g + arch)
            {
                state = AIR;
            }
            else if (arch > 0 && y == g + arch + 1)
            {
                state = outerEdge || innerEdge ? Pierre.course() : Pierre.face(seed, x, y, z, y - g);
            }
            else if (y == walk)
            {
                state = floor(x, z, k, t, s);
            }
            else if (outerEdge || innerEdge || jamb)
            {
                state = faceBlock(seed, x, y, z, y - g, rel, outerEdge && w.outer);
            }
            else if (o != null && arch >= 0)
            {
                state = Pierre.face(seed, x, y, z, y - g);
            }
            else
            {
                state = Pierre.core();
            }
            c.set(x, y, z, state);
        }
        if (arch > 0)
        {
            // Pavement of the passage; the street layer repaves it later
            c.set(x, g, z, Palettes.PAVE.get());
        }
        // Arrow slits in the countryside face, two deep
        if (w.outer && k >= t - 2 && o == null && Math.floorMod((int) Math.floor(s), 10) == 5 && f != Feature.BUTTRESS)
        {
            for (int y = walk - 6; y <= walk - 5; y++)
            {
                c.set(x, y, z, AIR);
            }
        }
        if (arch > 0)
        {
            passageDressing(c, r, w, o, x, z, s, k, g, arch);
        }
        final Escaliers.Run run = Escaliers.at(runs, s);
        final boolean stair = run != null && arch <= 0 && Escaliers.carve(c, w, run, x, z, s, k, walk);
        // Parapets
        final boolean wallPoint = !(arch > 0);
        if (!wallPoint)
        {
            clearAbove(c, x, z, walk, 3);
            return;
        }
        if (w.outer)
        {
            if (innerEdge)
            {
                innerParapet(c, x, z, s, walk, out);
            }
            else if (outerEdge && !mach)
            {
                outerParapet(c, w, f, x, z, s, walk, out, seed);
            }
            else
            {
                clearAbove(c, x, z, walk, 3);
                if (!stair)
                {
                    lane(c, r, w, x, z, s, k, walk, f);
                }
            }
            final int si = (int) Math.round(s);
            if (si >= 0 && si < covered.length && covered[si] && !stair)
            {
                coveredWalk(c, w, x, z, s, k, walk, seed);
            }
        }
        else
        {
            if (innerEdge || outerEdge)
            {
                final Direction side = innerEdge ? out.getOpposite() : out;
                outerParapet(c, w, f, x, z, s, walk, side, seed);
                if (f == Feature.BUTTRESS && c.isAir(x, walk + 2, z))
                {
                    // Where the two sides are tied, a flower on the stone
                    c.set(x, walk + 2, z, Brush.pottedFlower(seed, x, walk + 2, z));
                }
            }
            else
            {
                clearAbove(c, x, z, walk, 3);
                if (!stair)
                {
                    lane(c, r, w, x, z, s, k, walk, f);
                }
            }
        }
    }

    /** Width of a blind arcade, jamb to jamb: two of them in each bay between buttresses (every 22 blocks). */
    private static final int ARCADE = 8;

    /** The main direction of the wall, from its start to its end. */
    static Direction along(final Cote w)
    {
        return Math.abs(w.tx) >= Math.abs(w.tz) ? (w.tx > 0 ? Direction.EAST : Direction.WEST) : (w.tz > 0 ? Direction.SOUTH : Direction.NORTH);
    }

    /**
     * The place of {@code s} along a blind arcade of the countryside face: 0 and {@link #ARCADE} are its jambs, the cells between
     * its opening; -1 outside an arcade, or where the arcade would not be whole (a buttress, a gate, machicolations next to it).
     */
    static int arcadeCell(final Cote w, final Feature[] features, final double s)
    {
        if (!w.outer)
        {
            return -1;
        }
        final int i = (int) Math.round(s);
        final int p = Math.floorMod(i, 22);
        final int q = p >= 3 && p <= 3 + ARCADE ? p - 3 : p >= 13 && p <= 13 + ARCADE ? p - 13 : -1;
        if (q < 0)
        {
            return -1;
        }
        for (int k = i - q; k <= i - q + ARCADE; k++)
        {
            if (k < 0 || k >= features.length || features[k] != Feature.NONE || w.opening(k) != null)
            {
                return -1;
            }
        }
        return q;
    }

    /** The highest open block of the arcade at its cell q: a round head, six blocks under the walk at the crown. */
    static int arcadeTop(final int q, final int walk)
    {
        final int off = q - ARCADE / 2;
        return walk - 6 - (int) Math.round(off * off / 4.5);
    }

    /** Banners in the middle of the blind arcades, a lantern hung under each shoulder of their arch. */
    private static void arcadeDressing(final Canvas c, final Rempart r, final Cote w, final Feature[] features, final BiPredicate<Integer, Integer> keep, final int x0,
      final int z0, final int x1, final int z1)
    {
        final int t = w.thickness;
        for (int x = x0; x <= x1; x++)
        {
            for (int z = z0; z <= z1; z++)
            {
                if (keep != null && !keep.test(x, z))
                {
                    continue;
                }
                final double s = w.s(x + 0.5, z + 0.5);
                final int k = (int) Math.floor(w.d(x + 0.5, z + 0.5) + t / 2.0);
                if (k != t - 1 || s < 0 || s > w.seg.length || r.roundAt(x, z, 0.5) != null)
                {
                    continue;
                }
                final int q = arcadeCell(w, features, s);
                final int walk = w.walkAt(s);
                final int g = r.ground.applyAsInt(x, z);
                if (q <= 0 || q >= ARCADE || walk - g < 13 || featureAt(features, s) != Feature.NONE)
                {
                    continue;
                }
                final Direction out = w.out(x, z);
                final int top = arcadeTop(q, walk);
                if (q == ARCADE / 2 && Math.floorMod((int) Math.round(s), 44) < 22)
                {
                    // A banner in every other arcade, hung on the back of the bay
                    for (final int y : new int[] {top - 1, top - 2})
                    {
                        if (c.isAir(x, y, z) && !c.isAir(x - out.getStepX(), y, z - out.getStepZ()))
                        {
                            c.set(x, y, z, Pierre.BANNIERE.facing(out));
                        }
                    }
                }
                else if ((q == 2 || q == ARCADE - 2) && c.isAir(x, top, z) && !c.isAir(x, top + 1, z))
                {
                    c.set(x, top, z, Blocks.LANTERN.defaultBlockState().setValue(LanternBlock.HANGING, true));
                }
            }
        }
    }

    /**
     * The stretches of a side wall whose walk is roofed (one 30-block stretch in three): a lean-to of brown tiles on timber
     * posts, as on the walls of Rothenburg (conception cite-b2a, R2). Only where the walk is flat and nothing else stands on it:
     * no hoarding, gate, turret, machicolation, stair, guard post or tower.
     */
    static boolean[] covered(final Rempart r, final Cote w, final Feature[] features, final List<Escaliers.Run> runs, final List<Integer> posts)
    {
        final boolean[] out = new boolean[features.length];
        if (!w.outer || !linksCorners(r, w))
        {
            return out;
        }
        for (int b = 0; b * 30 < features.length; b++)
        {
            if (Math.floorMod(b + w.index, 3) != 0)
            {
                continue;
            }
            final int s0 = b * 30 + 2;
            final int s1 = Math.min(features.length - 1, b * 30 + 27);
            boolean ok = s1 - s0 >= 15;
            for (int s = s0 - 3; s <= s1 + 3 && ok; s++)
            {
                if (s < 0 || s >= features.length)
                {
                    ok = false;
                    break;
                }
                final Feature f = features[s];
                final double[] p = w.at(s, 0);
                ok = (f == Feature.NONE || f == Feature.BUTTRESS) && w.walkAt(s) == w.walkAt(s0) && Escaliers.at(runs, s) == null && w.opening(s) == null
                       && r.roundAt(p[0], p[1], 4) == null && !Rempart.inGate(p[0], p[1], 10);
            }
            for (final int post : posts)
            {
                ok &= post < s0 - 6 || post > s1 + 6;
            }
            if (ok)
            {
                for (int s = s0; s <= s1; s++)
                {
                    out[s] = true;
                }
            }
        }
        return out;
    }

    /**
     * The roof over the walk, across the wall: a gentle lean-to rising half a block a block from posts on the city parapet to a
     * timber screen raised on the countryside one, so the walk keeps two and a half blocks of headroom at its lowest.
     */
    private static void coveredWalk(final Canvas c, final Cote w, final int x, final int z, final double s, final int k, final int walk, final long seed)
    {
        final int t = w.thickness;
        final int roofY = walk + 3 + k / 2;
        final BlockState tile = Palettes.TUILE_BRUNE.slab().slab(k % 2 == 1);
        final int cell = Math.floorMod((int) Math.floor(s), 12);
        if (k == 0)
        {
            final boolean post = Math.floorMod((int) Math.floor(s), 3) == 0;
            c.set(x, walk + 1, z, post ? Blocks.DARK_OAK_FENCE.defaultBlockState() : Blocks.STONE_BRICK_WALL.defaultBlockState());
            c.set(x, walk + 2, z, post ? Blocks.DARK_OAK_FENCE.defaultBlockState()
                                    : cell == 6 ? Blocks.LANTERN.defaultBlockState().setValue(LanternBlock.HANGING, true) : AIR);
        }
        else if (k == t - 1)
        {
            // The countryside parapet, raised into a timber screen with loopholes
            c.set(x, walk + 1, z, Pierre.face(seed, x, walk + 1, z, 12));
            c.set(x, walk + 2, z, Pierre.face(seed, x, walk + 2, z, 12));
            for (int y = walk + 3; y < roofY; y++)
            {
                c.set(x, y, z, y == walk + 3 && Math.floorMod((int) Math.floor(s), 4) == 2 ? AIR : Blocks.DARK_OAK_PLANKS.defaultBlockState());
            }
            c.set(x, roofY + 1, z, AIR);
        }
        c.set(x, roofY, z, tile);
    }

    private static void clearAbove(final Canvas c, final int x, final int z, final int y, final int n)
    {
        for (int i = 1; i <= n; i++)
        {
            c.set(x, y + i, z, AIR);
        }
    }

    private static BlockState floor(final int x, final int z, final int k, final int t, final double s)
    {
        final boolean edge = k == 0 || k == t - 1;
        if (edge)
        {
            return Blocks.STONE_BRICKS.defaultBlockState();
        }
        // Slabs of the cité's paving, a band of dressed stone every few blocks
        return Math.floorMod((int) Math.floor(s), 8) == 0 ? Pierre.course() : Palettes.PAVE.get();
    }

    private static BlockState faceBlock(final long seed, final int x, final int y, final int z, final int above, final int rel, final boolean countryside)
    {
        // Plinth and two cordons, so the height reads in storeys
        if (above <= 1)
        {
            return Pierre.socle();
        }
        if (countryside && (rel == 9 || rel == 1))
        {
            return Pierre.cordon();
        }
        if (rel == 1 || rel == 9 || rel == 14)
        {
            return Pierre.course();
        }
        return Pierre.face(seed, x, y, z, above);
    }

    /** A step on the walk where it climbs, so the walkway is never more than one block from block to block. */
    private static void lane(final Canvas c, final Rempart r, final Cote w, final int x, final int z, final double s, final int k, final int walk, final Feature f)
    {
        final Direction along = Math.abs(w.tx) >= Math.abs(w.tz) ? (w.tx > 0 ? Direction.EAST : Direction.WEST) : (w.tz > 0 ? Direction.SOUTH : Direction.NORTH);
        for (final Direction dir : new Direction[] {along, along.getOpposite()})
        {
            final double sn = w.s(x + 0.5 + dir.getStepX(), z + 0.5 + dir.getStepZ());
            if (sn >= 0 && sn <= w.seg.length && w.walkAt(sn) == walk + 1)
            {
                c.set(x, walk + 1, z, Blocks.STONE_BRICK_STAIRS.defaultBlockState().setValue(BlockStateProperties.HORIZONTAL_FACING, dir));
                return;
            }
        }
        // Little life on the walk: a barrel, a bench, a flowering pot, in places
        final int cell = Math.floorMod((int) Math.floor(s), 46);
        if (k == 1 && cell == 20 && f == Feature.NONE)
        {
            c.set(x, walk + 1, z, Blocks.BARREL.defaultBlockState());
        }
        else if (k == 1 && cell == 21 && f == Feature.NONE)
        {
            c.set(x, walk + 1, z, Blocks.BARREL.defaultBlockState());
            c.set(x, walk + 2, z, Brush.pottedFlower(7, x, walk + 2, z));
        }
        else if (k == w.thickness - 2 && cell == 33 && f == Feature.NONE)
        {
            c.set(x, walk + 1, z, Blocks.HAY_BLOCK.defaultBlockState());
        }
        else if (k == 2 && (cell == 8 || cell == 31) && f == Feature.NONE)
        {
            // A brazier for the night watch
            c.set(x, walk + 1, z, Blocks.CAMPFIRE.defaultBlockState());
        }
        else if (k == 1 && cell == 28 && f == Feature.NONE && Math.floorMod(w.index + (int) Math.floor(s / 46), 4) == 0)
        {
            // The watch's cat, asleep in the sun
            c.marker(fr.kodistan.interregne.cite.build.Marker.animal(x, walk + 1, z, "minecraft:cat", "mur_chat_" + w.index + "_" + (int) Math.floor(s / 46)));
        }
        else if (k == 3 && cell == 14 && f == Feature.NONE)
        {
            // A weapon rack: a stand of spears against the parapet
            c.set(x, walk + 1, z, Blocks.DARK_OAK_FENCE.defaultBlockState());
            c.set(x, walk + 2, z, Blocks.DARK_OAK_FENCE.defaultBlockState());
            c.set(x, walk + 3, z, Blocks.LIGHTNING_ROD.defaultBlockState());
        }
    }

    private static void innerParapet(final Canvas c, final int x, final int z, final double s, final int walk, final Direction out)
    {
        c.set(x, walk + 1, z, Blocks.STONE_BRICK_WALL.defaultBlockState());
        final int cell = Math.floorMod((int) Math.floor(s), 12);
        if (cell == 0)
        {
            c.set(x, walk + 2, z, Blocks.STONE_BRICK_WALL.defaultBlockState());
            c.set(x, walk + 3, z, Blocks.LANTERN.defaultBlockState());
        }
        else if (cell == 6)
        {
            c.set(x, walk + 2, z, Brush.pottedFlower(x * 3L + z, x, walk + 2, z));
        }
        else
        {
            c.set(x, walk + 2, z, AIR);
        }
        c.set(x, walk + 3, z, cell == 0 ? Blocks.LANTERN.defaultBlockState() : AIR);
    }

    /** Parapet toward {@code side} on the walk at {@code walk}: a high wall and merlons with their loopholes. */
    private static void outerParapet(final Canvas c, final Cote w, final Feature f, final int x, final int z, final double s, final int walk, final Direction side,
      final long seed)
    {
        if (f == Feature.HOURD && w.outer)
        {
            // Behind a hoarding the parapet is its back wall: timber above the stone, a doorway every few blocks
            final boolean door = Math.floorMod((int) Math.floor(s), 6) < 2;
            c.set(x, walk + 1, z, door ? AIR : Pierre.face(seed, x, walk + 1, z, 12));
            c.set(x, walk + 2, z, door ? AIR : Blocks.DARK_OAK_PLANKS.defaultBlockState());
            c.set(x, walk + 3, z, Blocks.DARK_OAK_PLANKS.defaultBlockState());
            c.set(x, walk + 4, z, Blocks.DARK_OAK_PLANKS.defaultBlockState());
            return;
        }
        c.set(x, walk + 1, z, Pierre.face(seed, x, walk + 1, z, 12));
        if (Math.floorMod((int) Math.floor(s), 8) == 4)
        {
            // A lantern on a post between the merlons: the outer face is lit for whoever approaches at night
            c.set(x, walk + 2, z, Blocks.STONE_BRICK_WALL.defaultBlockState());
            c.set(x, walk + 3, z, Blocks.LANTERN.defaultBlockState());
            return;
        }
        final int si = (int) Math.floor(s);
        c.set(x, walk + 3, z, AIR);
        if (Math.floorMod(si, 2) == 0)
        {
            if (Math.floorMod(si, 6) == 0 && Math.floorMod(si, 24) != 0)
            {
                // One merlon in three stands a block higher, a loophole cut in its foot: the line of the battlements is broken
                c.set(x, walk + 2, z, Blocks.CHISELED_STONE_BRICKS.defaultBlockState());
                c.set(x, walk + 3, z, Pierre.MERLON.facing(side));
            }
            else
            {
                c.set(x, walk + 2, z, Pierre.MERLON.facing(side));
            }
        }
        else
        {
            // The sill of the embrasure: a coping slab
            c.set(x, walk + 2, z, Blocks.STONE_BRICK_SLAB.defaultBlockState().setValue(BlockStateProperties.SLAB_TYPE, SlabType.BOTTOM));
        }
        if (w.outer && Math.floorMod((int) Math.floor(s), 24) == 0 && Math.floorMod((int) Math.floor(s), 2) == 0)
        {
            // A pennant on a pole above a merlon, every few dozen blocks
            for (int y = 3; y <= 5; y++)
            {
                c.set(x, walk + y, z, Blocks.DARK_OAK_FENCE.defaultBlockState());
            }
            c.set(x, walk + 6, z, Blocks.RED_BANNER.defaultBlockState());
        }
    }

    // ---------------------------------------------------------------------------------------------------------------
    // Passage through the wall

    private static void passageDressing(final Canvas c, final Rempart r, final Cote w, final Opening o, final int x, final int z, final double s, final int k,
      final int g, final int arch)
    {
        if (!w.outer && r.cityGateAt(x, z) != null)
        {
            // The gate tower astride this passage dresses it (PortesDeVille), and draws over the curtain in its box
            return;
        }
        final double off = s - o.s();
        final int t = w.thickness;
        final double clear = o.half() - 1.5;
        // The portcullis, raised: bars under the arch at the countryside end, with teeth
        if (k == t - 2 && w.outer)
        {
            c.set(x, g + arch, z, Blocks.IRON_BARS.defaultBlockState());
            c.set(x, g + arch - 1, z, Blocks.IRON_BARS.defaultBlockState());
            if (Math.floorMod((int) Math.round(off), 2) == 0)
            {
                c.set(x, g + arch - 2, z, Blocks.IRON_BARS.defaultBlockState());
            }
        }
        // A lantern under the vault every few blocks
        if (k == t / 2 && Math.floorMod((int) Math.round(off), 4) == 0 && Math.abs(off) <= clear - 1)
        {
            Brush.hangingLantern(c, x, g + arch, z);
        }
    }

    // ---------------------------------------------------------------------------------------------------------------
    // Outside the wall, and the city side

    private static void ring(final Canvas c, final Cote w, final Feature f, final Opening o, final int x, final int z, final double s, final int k, final int g,
      final int walk, final Direction out, final long seed)
    {
        final int t = w.thickness;
        final int depth = k - t;
        if (depth > 3 || depth < 0)
        {
            return;
        }
        final Direction toWall = out.getOpposite();
        if (depth >= 2)
        {
            if (f != Feature.GATE && f != Feature.TURRET && o == null)
            {
                Tour.strip(c, x, z, g, seed, depth == 2 ? 0.5 : 0.3);
            }
            return;
        }
        if (f == Feature.GATE)
        {
            gateRing(c, w, o, x, z, s, depth, g, walk, toWall, seed);
            return;
        }
        if (f == Feature.TURRET)
        {
            batter(c, w, x, z, depth, g, toWall, seed, 0);
            return;
        }
        if (!w.outer)
        {
            if (depth == 0)
            {
                batter(c, w, x, z, depth, g, toWall, seed, 1);
            }
            return;
        }
        switch (f)
        {
            case BUTTRESS ->
            {
                // Stepped: three blocks wide at the foot, two from two thirds of the height, the outer step stops at a third;
                // a weathering of stairs on each set-off, the last capped under the walk
                final int h = walk - g;
                final int cell = Math.floorMod((int) Math.round(s), 22);
                final int top = depth == 1 ? g + h / 3 : cell == 2 ? g + 2 * h / 3 : walk - 2;
                column(c, x, z, g - 3, top, seed, g, 0);
                c.set(x, top + 1, z, stair(toWall));
                if (depth == 0)
                {
                    coping(c, x, z, walk, toWall);
                }
            }
            case MACH ->
            {
                batter(c, w, x, z, depth, g, toWall, seed, 2);
                if (depth == 0)
                {
                    // Corbels carry the walk out over the foot of the wall: a trapdoor in the floor every third block is the machicolation
                    for (int y = Math.max(g + 4, walk - 2); y <= walk - 2; y++)
                    {
                        c.set(x, y, z, AIR);
                    }
                    c.set(x, walk - 1, z, Blocks.STONE_BRICK_STAIRS.defaultBlockState().setValue(BlockStateProperties.HORIZONTAL_FACING, toWall)
                                           .setValue(BlockStateProperties.HALF, Half.TOP));
                    final boolean hole = Math.floorMod((int) Math.floor(s), 3) == 1;
                    c.set(x, walk, z, hole ? Blocks.SPRUCE_TRAPDOOR.defaultBlockState().setValue(BlockStateProperties.HORIZONTAL_FACING, out) : Pierre.face(seed, x, walk, z, 12));
                    outerParapet(c, w, f, x, z, s, walk, out, seed);
                }
            }
            case HOURD -> hourd(c, w, x, z, s, depth, g, walk, out, seed);
            default ->
            {
                batter(c, w, x, z, depth, g, toWall, seed, 2);
                if (depth == 0)
                {
                    coping(c, x, z, walk, toWall);
                }
            }
        }
        // Vines in patches on the face, above the foot
        if (f != Feature.GATE && depth == 0)
        {
            vines(c, x, z, s, g, walk, toWall, seed);
        }
        // Banner under the walk, now and then, hung on the face
        if (f == Feature.NONE && depth == 0 && Math.floorMod((int) Math.floor(s), 30) == 15)
        {
            if (!c.isAir(x - out.getStepX(), walk - 4, z - out.getStepZ()))
            {
                c.set(x, walk - 4, z, Pierre.BANNIERE.facing(out));
            }
        }
    }

    /** The string course that stands out half a block under the parapet, on the countryside face. */
    private static void coping(final Canvas c, final int x, final int z, final int walk, final Direction toWall)
    {
        if (c.isAir(x, walk, z))
        {
            c.set(x, walk, z, stairTop(toWall));
        }
    }

    private static void vines(final Canvas c, final int x, final int z, final double s, final int g, final int walk, final Direction toWall, final long seed)
    {
        final double patch = Brush.noise(seed + 9, (int) Math.floor(s / 5), 0, 0);
        if (patch > 0.55)
        {
            return;
        }
        // Each patch hangs from a different height, a few blocks long
        final int from = walk - 6 - (int) (Brush.noise(seed + 11, (int) Math.floor(s / 5), 0, 1) * 6);
        final int len = 4 + (int) (Brush.noise(seed + 13, (int) Math.floor(s), 0, 0) * 8);
        for (int y = from; y > from - len && y > g + 4; y--)
        {
            if (c.isAir(x, y, z) && !c.isAir(x + toWall.getStepX(), y, z + toWall.getStepZ()))
            {
                c.set(x, y, z, Pierre.vine(toWall));
            }
        }
    }

    private static BlockState stair(final Direction toWall)
    {
        return Blocks.STONE_BRICK_STAIRS.defaultBlockState().setValue(BlockStateProperties.HORIZONTAL_FACING, toWall);
    }

    private static BlockState stairTop(final Direction facing)
    {
        return stair(facing).setValue(BlockStateProperties.HALF, Half.TOP);
    }

    /** The sloping foot: two steps outside on the countryside face, one on the city face. */
    private static void batter(final Canvas c, final Cote w, final int x, final int z, final int depth, final int g, final Direction toWall, final long seed,
      final int steps)
    {
        final int top = steps == 2 ? (depth == 0 ? g + 2 : g) : steps == 1 ? g : g + 2;
        if (steps == 0 && depth > 0)
        {
            return;
        }
        column(c, x, z, g - 3, top, seed, g, 0);
        c.set(x, top + 1, z, stair(toWall));
    }

    private static void column(final Canvas c, final int x, final int z, final int y0, final int y1, final long seed, final int g, final int unused)
    {
        for (int y = y0; y <= y1; y++)
        {
            c.set(x, y, z, y <= g + 1 && y > g - 1 ? Pierre.socle() : Pierre.face(seed, x, y, z, y - g));
        }
    }

    /** The city side of the wall: one step at its foot, then a bed of flowers along it. */
    private static void foot(final Canvas c, final Cote w, final Feature f, final Opening o, final boolean door, final int x, final int z, final int k, final int g, final Direction toWall,
      final long seed)
    {
        if (o != null || f == Feature.GATE || door)
        {
            return;
        }
        if (k == -1)
        {
            column(c, x, z, g - 3, g, seed, g, 0);
            c.set(x, g + 1, z, stair(toWall));
        }
        else if (f != Feature.TURRET)
        {
            Tour.strip(c, x, z, g, seed, k == -2 ? 0.55 : 0.3);
        }
    }

    private static void gateRing(final Canvas c, final Cote w, final Opening o, final int x, final int z, final double s, final int depth, final int g, final int walk,
      final Direction toWall, final long seed)
    {
        if (o == null)
        {
            // Outside the passage proper: a pilaster on each side of the gate, banner on its face
            final Opening near = nearest(w, s);
            if (near == null)
            {
                return;
            }
            final double off = Math.abs(s - near.s());
            if (off > near.half() && off <= near.half() + 2.5 && depth <= 1)
            {
                final int top = depth == 0 ? walk - 1 : walk - 4;
                column(c, x, z, g - 3, top, seed, g, 0);
                c.set(x, top + 1, z, stair(toWall));
                if (depth == 1 && Math.floorMod((int) Math.round(off), 2) == 1)
                {
                    c.set(x, top + 2, z, Blocks.AIR.defaultBlockState());
                }
            }
            return;
        }
    }

    private static Opening nearest(final Cote w, final double s)
    {
        Opening best = null;
        for (final Opening o : w.seg.openings)
        {
            if (best == null || Math.abs(s - o.s()) < Math.abs(s - best.s()))
            {
                best = o;
            }
        }
        return best;
    }

    // ---------------------------------------------------------------------------------------------------------------
    // Timber hoarding

    private static void hourd(final Canvas c, final Cote w, final int x, final int z, final double s, final int depth, final int g, final int walk, final Direction out,
      final long seed)
    {
        final Direction toWall = out.getOpposite();
        batter(c, w, x, z, depth, g, toWall, seed, 2);
        final int cell = Math.floorMod((int) Math.floor(s), 3);
        final int wallA = depth == 0 ? 0 : 1;
        // Beams under the floor, every third block, and a post under the outer one
        for (int y = Math.max(g + 4, walk - 2); y <= walk - 2; y++)
        {
            c.set(x, y, z, AIR);
        }
        c.set(x, walk - 1, z, cell == 0 ? Blocks.DARK_OAK_LOG.defaultBlockState().setValue(BlockStateProperties.AXIS, out.getAxis())
                                  : Blocks.DARK_OAK_PLANKS.defaultBlockState());
        c.set(x, walk, z, Blocks.SPRUCE_PLANKS.defaultBlockState());
        if (depth == 1 && cell == 0)
        {
            c.set(x, walk - 2, z, Blocks.DARK_OAK_FENCE.defaultBlockState());
        }
        // Outer wall of the gallery with loopholes, a clear floor behind it
        if (depth == 1)
        {
            c.set(x, walk + 1, z, Blocks.SPRUCE_PLANKS.defaultBlockState());
            c.set(x, walk + 2, z, cell == 1 ? Blocks.AIR.defaultBlockState() : Blocks.SPRUCE_PLANKS.defaultBlockState());
            c.set(x, walk + 3, z, Palettes.TUILE_BRUNE.stairs().stairs(toWall, false));
        }
        else
        {
            c.set(x, walk + 1, z, AIR);
            c.set(x, walk + 2, z, AIR);
            c.set(x, walk + 3, z, Blocks.DARK_OAK_PLANKS.defaultBlockState());
            c.set(x, walk + 4, z, Palettes.TUILE_BRUNE.stairs().stairs(toWall, false));
        }
        c.set(x, walk + 5, z, depth == 0 ? Palettes.TUILE_BRUNE.stairs().stairs(toWall, false) : AIR);
        if (depth == 0)
        {
            c.set(x, walk + 5, z, AIR);
        }
        if (wallA == 0)
        {
            return;
        }
    }

    // ---------------------------------------------------------------------------------------------------------------
    // Guard posts: a roofed bay over the walk where the watch shelters; the walk goes through it

    /** Where the guard posts stand along the wall: every 48 blocks or more, on a flat stretch where nothing else is. */
    private static List<Integer> guardPostSpots(final Rempart r, final Cote w, final Feature[] features, final List<Escaliers.Run> runs, final BiPredicate<Integer, Integer> keep)
    {
        final List<Integer> spots = new java.util.ArrayList<>();
        final int n = features.length;
        int last = -100;
        for (int s0 = 20; s0 < n - 20; s0++)
        {
            if (s0 - last < 48)
            {
                continue;
            }
            boolean ok = true;
            final int walk = w.walkAt(s0);
            for (int s = s0 - 7; s <= s0 + 7 && ok; s++)
            {
                ok = (features[s] == Feature.NONE || features[s] == Feature.BUTTRESS || features[s] == Feature.MACH) && w.walkAt(s) == walk && Escaliers.at(runs, s) == null && w.opening(s) == null;
                final double[] p = w.at(s, 0);
                ok = ok && r.roundAt(p[0], p[1], 4) == null && !Rempart.inGate(p[0], p[1], 10);
            }
            final double[] mid = w.at(s0, 0);
            if (!ok || keep != null && !keep.test((int) Math.floor(mid[0]), (int) Math.floor(mid[1])))
            {
                continue;
            }
            last = s0;
            spots.add(s0);
        }
        return spots;
    }

    private static void guardPost(final Canvas c, final Cote w, final int s0, final int cx, final int cz, final int walk)
    {
        final BlockState trim = Blocks.DARK_OAK_SLAB.defaultBlockState().setValue(BlockStateProperties.SLAB_TYPE, SlabType.BOTTOM);
        final BlockState tile = Blocks.BRICK_SLAB.defaultBlockState().setValue(BlockStateProperties.SLAB_TYPE, SlabType.BOTTOM);
        final int t = w.thickness;
        for (int x = cx - 8; x <= cx + 8; x++)
        {
            for (int z = cz - 8; z <= cz + 8; z++)
            {
                final double s = w.s(x + 0.5, z + 0.5) - s0;
                final int k = (int) Math.floor(w.d(x + 0.5, z + 0.5) + t / 2.0);
                if (k < 0 || k >= t || Math.abs(s) > 3.5)
                {
                    continue;
                }
                final boolean end = Math.abs(s) > 2.5;
                final boolean side = k == 0 || k == t - 1;
                // Corner posts stand on the parapet; the roof overhangs nothing, so it is carried by them alone
                if (end && side)
                {
                    for (int y = 1; y <= 3; y++)
                    {
                        c.set(x, walk + y, z, Blocks.DARK_OAK_FENCE.defaultBlockState());
                    }
                }
                c.set(x, walk + 4, z, side || end ? trim : tile);
                // What the watch keeps there, along the sides and never in the middle of the walk
                final int sc = (int) Math.round(s);
                if (k == 1 && sc == -1)
                {
                    c.set(x, walk + 1, z, Blocks.BARREL.defaultBlockState());
                }
                else if (k == 1 && sc == 1)
                {
                    c.set(x, walk + 1, z, Blocks.CRAFTING_TABLE.defaultBlockState());
                }
                else if (k == t - 2 && sc == 0)
                {
                    c.set(x, walk + 1, z, Blocks.CAMPFIRE.defaultBlockState());
                }
                else if (k == t - 2 && Math.abs(sc) == 2)
                {
                    c.set(x, walk + 1, z, Blocks.HAY_BLOCK.defaultBlockState());
                }
                if (k == 2 && sc == 0)
                {
                    c.set(x, walk + 3, z, Blocks.LANTERN.defaultBlockState().setValue(LanternBlock.HANGING, true));
                }
            }
        }
    }

    // ---------------------------------------------------------------------------------------------------------------
    // Hanging turrets (échauguettes)

    private static void turrets(final Canvas c, final Rempart r, final Cote w, final Feature[] features, final BiPredicate<Integer, Integer> keep)
    {
        for (final double s : turretSpots(r, w))
        {
            final double[] p = w.at(s, 3.5);
            final int cx = (int) Math.floor(p[0]);
            final int cz = (int) Math.floor(p[1]);
            if (keep != null && !keep.test(cx, cz))
            {
                continue;
            }
            turret(c, r, w, s, cx, cz);
        }
    }

    private static void turret(final Canvas c, final Rempart r, final Cote w, final double s0, final int cx, final int cz)
    {
        final int walk = w.walkAt(s0);
        final double radius = 2.6;
        final Direction out = w.out();
        for (int dx = -4; dx <= 4; dx++)
        {
            for (int dz = -4; dz <= 4; dz++)
            {
                final int x = cx + dx;
                final int z = cz + dz;
                final double rd = Math.hypot(dx, dz);
                final double d = w.d(x + 0.5, z + 0.5);
                final int g = r.ground.applyAsInt(x, z);
                if (rd > radius + 0.4)
                {
                    continue;
                }
                final long seed = x * 31L + z;
                // Under the floor: a stone cone narrowing downward
                for (int lvl = 1; lvl <= 4; lvl++)
                {
                    final double rr = radius - 0.6 * lvl;
                    if (rd <= rr && d > 3)
                    {
                        c.set(x, walk - lvl, z, lvl == 1 ? Pierre.course() : Pierre.face(seed, x, walk - lvl, z, 12));
                    }
                }
                if (d <= 3 && rd > radius - 1.0)
                {
                    // The side that opens on the walk stays open
                    continue;
                }
                c.set(x, walk, z, Pierre.face(seed, x, walk, z, 12));
                final boolean rim = rd > radius - 1.1 && d > 2.2;
                for (int y = 1; y <= 3; y++)
                {
                    if (rim)
                    {
                        final boolean slit = y == 2 && Math.floorMod(dx * 3 + dz * 5, 3) == 0;
                        c.set(x, walk + y, z, slit ? AIR : Pierre.face(seed, x, walk + y, z, 12));
                    }
                    else
                    {
                        c.set(x, walk + y, z, AIR);
                    }
                }
            }
        }
        final fr.kodistan.interregne.cite.build.Palette.Roof roof = Math.floorMod(cx + cz, 2) == 0 ? Palettes.TUILE_ROUGE : Palettes.ARDOISE;
        final int peak = Brush.cone(c, cx, cz, radius, walk + 4, 1.4, roof);
        Tour.cap(c, cx, cz, radius, walk + 4, peak, roof);
        c.set(cx, peak, cz, Pierre.GIROUETTE.get());
    }
}
