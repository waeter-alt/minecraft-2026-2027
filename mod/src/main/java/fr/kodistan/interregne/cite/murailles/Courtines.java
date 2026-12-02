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
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.minecraft.world.level.block.state.properties.Half;

import java.util.function.BiPredicate;

/**
 * Draws a stretch of wall: a battered foot, buttresses, a walk with a parapet and merlons, machicolations and timber
 * hoardings in stretches, hanging turrets, vaulted passages with a raised portcullis, flights of stairs up from the
 * city. Everything is decided from (s, d) in the frame of the stretch, so a diagonal wall gets the same details as a
 * straight one.
 */
public final class Courtines
{
    private enum Feature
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
        final double reach = w.thickness / 2.0 + (w.outer ? 6 : 3);
        final double[] a = w.seg.a;
        final double[] b = w.seg.b;
        final int x0 = (int) Math.floor(Math.min(a[0], b[0]) - reach);
        final int x1 = (int) Math.ceil(Math.max(a[0], b[0]) + reach);
        final int z0 = (int) Math.floor(Math.min(a[1], b[1]) - reach);
        final int z1 = (int) Math.ceil(Math.max(a[1], b[1]) + reach);
        final long seed = 7919L * (w.index + 3);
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
                column(c, r, w, features, x, z, s, d, seed);
            }
        }
        if (w.outer)
        {
            turrets(c, r, w, features, keep);
        }
        stairs(c, r, w, features, keep, seed);
    }

    // ---------------------------------------------------------------------------------------------------------------
    // What each stretch of the wall is doing along its length

    private static Feature[] features(final Rempart r, final Cote w)
    {
        final int n = w.top.length;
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
            if (Math.floorMod(s + 31 * w.index, 260) >= 150 && Math.floorMod(s + 31 * w.index, 260) < 176)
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

    private static void column(final Canvas c, final Rempart r, final Cote w, final Feature[] features, final int x, final int z, final double s, final double d,
      final long seed)
    {
        final int t = w.thickness;
        final double half = t / 2.0;
        final int k = (int) Math.floor(d + half);
        final int g = r.ground.applyAsInt(x, z);
        final int walk = w.walkAt(s);
        final Feature f = features[(int) Math.max(0, Math.min(features.length - 1, Math.round(s)))];
        final Opening o = w.opening(s);
        final Direction out = w.out(x, z);

        if (k >= 0 && k < t)
        {
            body(c, r, w, f, o, x, z, s, k, g, walk, out, seed);
        }
        else if (k >= t)
        {
            ring(c, w, f, o, x, z, s, k, g, walk, out, seed);
        }
        else if (k >= -3 && k < 0)
        {
            foot(c, w, f, o, x, z, k, g, out, seed);
        }
    }

    private static void body(final Canvas c, final Rempart r, final Cote w, final Feature f, final Opening o, final int x, final int z, final double s, final int k,
      final int g, final int walk, final Direction out, final long seed)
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
        for (int y = g - 3; y <= walk; y++)
        {
            final int rel = walk - y;
            final BlockState state;
            if (arch > 0 && y > g && y <= g + arch)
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
            passageDressing(c, w, o, x, z, s, k, g, arch);
        }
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
                lane(c, r, w, x, z, s, k, walk, f);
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
                lane(c, r, w, x, z, s, k, walk, f);
            }
        }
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
        if (above <= 1 || rel == 1 || (countryside && rel == 9) || rel == 14)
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
        c.set(x, walk + 1, z, Pierre.face(seed, x, walk + 1, z, 12));
        if (Math.floorMod((int) Math.floor(s), 2) == 0)
        {
            c.set(x, walk + 2, z, Pierre.MERLON.facing(side));
        }
        else
        {
            c.set(x, walk + 2, z, AIR);
        }
        c.set(x, walk + 3, z, AIR);
    }

    // ---------------------------------------------------------------------------------------------------------------
    // Passage through the wall

    private static void passageDressing(final Canvas c, final Cote w, final Opening o, final int x, final int z, final double s, final int k, final int g,
      final int arch)
    {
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
                final int top = depth == 0 ? walk - 3 : walk - 7;
                column(c, x, z, g - 3, top, seed, g, 0);
                c.set(x, top + 1, z, Blocks.STONE_BRICK_STAIRS.defaultBlockState().setValue(BlockStateProperties.HORIZONTAL_FACING, toWall));
                // A dressed stone on the toe
                c.set(x, top + 1, z, Pierre.course().getBlock() == Blocks.POLISHED_ANDESITE ? stair(toWall) : stair(toWall));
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
            default -> batter(c, w, x, z, depth, g, toWall, seed, 2);
        }
        // Vines in patches on the face, above the foot
        if (f != Feature.GATE && depth == 0)
        {
            vines(c, x, z, s, g, walk, toWall, seed);
        }
        // Banner under the walk, now and then, hung on the face
        if (f == Feature.NONE && depth == 0 && Math.floorMod((int) Math.floor(s), 30) == 15)
        {
            c.set(x, walk - 4, z, Pierre.BANNIERE.facing(out));
        }
    }

    private static void vines(final Canvas c, final int x, final int z, final double s, final int g, final int walk, final Direction toWall, final long seed)
    {
        final double patch = Brush.noise(seed + 9, (int) Math.floor(s / 5), 0, 0);
        if (patch > 0.3)
        {
            return;
        }
        // Each patch hangs from a different height, a few blocks long
        final int from = walk - 6 - (int) (Brush.noise(seed + 11, (int) Math.floor(s / 5), 0, 1) * 5);
        final int len = 3 + (int) (Brush.noise(seed + 13, (int) Math.floor(s), 0, 0) * 6);
        for (int y = from; y > from - len && y > g + 4; y--)
        {
            if (c.isAir(x, y, z))
            {
                c.set(x, y, z, Pierre.vine(toWall));
            }
        }
    }

    private static BlockState stair(final Direction toWall)
    {
        return Blocks.STONE_BRICK_STAIRS.defaultBlockState().setValue(BlockStateProperties.HORIZONTAL_FACING, toWall);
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
            c.set(x, y, z, y <= g + 1 && y > g - 1 ? Pierre.course() : Pierre.face(seed, x, y, z, y - g));
        }
    }

    /** The city side of the wall: one step at its foot, then a bed of flowers along it. */
    private static void foot(final Canvas c, final Cote w, final Feature f, final Opening o, final int x, final int z, final int k, final int g, final Direction toWall,
      final long seed)
    {
        if (o != null || f == Feature.GATE)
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

    // ---------------------------------------------------------------------------------------------------------------
    // Flights of stairs from the city up to the walk

    private static void stairs(final Canvas c, final Rempart r, final Cote w, final Feature[] features, final BiPredicate<Integer, Integer> keep, final long seed)
    {
        final CitePlan plan = r.plan;
        final double step = w.outer ? 120 : 90;
        final int count = Math.max(1, (int) Math.floor(w.seg.length / step));
        for (int i = 0; i < count; i++)
        {
            final double centre = w.seg.length * (i + 0.5) / count;
            // Look a little either way for a spot where the flight has room
            for (final double shift : new double[] {0, 7, -7, 14, -14, 21, -21})
            {
                final double s = centre + shift;
                if (s < 12 || s > w.seg.length - 12)
                {
                    continue;
                }
                if (flight(c, r, w, plan, features, s, keep))
                {
                    break;
                }
            }
        }
    }

    private static boolean flight(final Canvas c, final Rempart r, final Cote w, final CitePlan plan, final Feature[] features, final double s, final BiPredicate<Integer, Integer> keep)
    {
        if (features[(int) Math.round(s)] != Feature.NONE && features[(int) Math.round(s)] != Feature.BUTTRESS)
        {
            return false;
        }
        final double half = w.thickness / 2.0;
        final double[] p = w.at(s, -half - 0.5);
        // The flight climbs toward the wall: the cardinal direction closest to the outward normal
        final Direction climb = w.out();
        final int ex = (int) Math.floor(p[0]);
        final int ez = (int) Math.floor(p[1]);
        final int walk = w.walkAt(s);
        final int g0 = r.ground.applyAsInt(ex - climb.getStepX() * 8, ez - climb.getStepZ() * 8);
        final int steps = walk - Math.max(g0, r.ground.applyAsInt(ex, ez));
        if (steps < 4 || steps > 26)
        {
            return false;
        }
        final int sx = ex - climb.getStepX() * (steps - 1);
        final int sz = ez - climb.getStepZ() * (steps - 1);
        final int[] ground = new int[steps];
        for (int i = 0; i < steps; i++)
        {
            final int x = sx + climb.getStepX() * i;
            final int z = sz + climb.getStepZ() * i;
            if (keep != null && !keep.test(x, z))
            {
                return false;
            }
            // Room for it: not on a road, not in a plot, not in the foot of a tower
            for (int side = -1; side <= 1; side++)
            {
                final int lx = x + climb.getStepZ() * side;
                final int lz = z + climb.getStepX() * side;
                if (blocked(plan, r, lx, lz))
                {
                    return false;
                }
            }
            ground[i] = r.ground.applyAsInt(x, z);
            final int h = ground[i] - (walk - steps + 1 + i);
            if (h > 0 || h < -3)
            {
                // The ground must stay under the flight, not too far below it
                if (h > 0)
                {
                    return false;
                }
            }
        }
        final Direction left = climb.getClockWise();
        final int[][] lanterns = new int[steps * 2 + 2][];
        int n = 0;
        for (int i = 0; i < steps; i++)
        {
            final int x = sx + climb.getStepX() * i;
            final int z = sz + climb.getStepZ() * i;
            final int y = walk - steps + 1 + i;
            for (int side = -1; side <= 1; side++)
            {
                final int px = x + left.getStepX() * side;
                final int pz = z + left.getStepZ() * side;
                final int gs = r.ground.applyAsInt(px, pz);
                for (int yy = gs - 1; yy < y; yy++)
                {
                    c.set(px, yy, pz, Pierre.face(31, px, yy, pz, yy - gs));
                }
                c.set(px, y, pz, Blocks.STONE_BRICK_STAIRS.defaultBlockState().setValue(BlockStateProperties.HORIZONTAL_FACING, climb));
                for (int h = 1; h <= 3; h++)
                {
                    c.set(px, y + h, pz, AIR);
                }
            }
            // Low walls on both sides of the flight, a lantern at the foot and at the head
            for (final int side : new int[] {-2, 2})
            {
                final int px = x + left.getStepX() * side;
                final int pz = z + left.getStepZ() * side;
                final int gs = r.ground.applyAsInt(px, pz);
                for (int yy = gs - 1; yy < y; yy++)
                {
                    c.set(px, yy, pz, Pierre.face(31, px, yy, pz, yy - gs));
                }
                c.set(px, y, pz, Pierre.face(31, px, y, pz, y - ground[i]));
                c.set(px, y + 1, pz, Blocks.STONE_BRICK_WALL.defaultBlockState());
                if (i == 0 || i == steps - 1 || (i % 6 == 0))
                {
                    c.set(px, y + 2, pz, Blocks.STONE_BRICK_WALL.defaultBlockState());
                    lanterns[n++] = new int[] {px, y + 3, pz};
                }
                else
                {
                    c.set(px, y + 2, pz, AIR);
                }
            }
        }
        // The door in the parapet where the flight lands: open the wall of the city side over its width
        for (int side = -2; side <= 2; side++)
        {
            for (int j = 0; j < 3; j++)
            {
                final int x = ex + climb.getStepX() * j + left.getStepX() * side;
                final int z = ez + climb.getStepZ() * j + left.getStepZ() * side;
                final double dd = w.d(x + 0.5, z + 0.5);
                if (dd < -half + 1.0)
                {
                    for (int y = walk + 1; y <= walk + 3; y++)
                    {
                        c.set(x, y, z, AIR);
                    }
                    if (Math.abs(side) <= 1)
                    {
                        c.set(x, walk, z, Blocks.STONE_BRICKS.defaultBlockState());
                    }
                }
            }
        }
        // Lanterns last, and only on a post that is still there
        for (int i = 0; i < n; i++)
        {
            final int[] l = lanterns[i];
            if (c.get(l[0], l[1] - 1, l[2]).getBlock() == Blocks.STONE_BRICK_WALL)
            {
                c.set(l[0], l[1], l[2], Blocks.LANTERN.defaultBlockState());
            }
        }
        return true;
    }

    private static boolean blocked(final CitePlan plan, final Rempart r, final int x, final int z)
    {
        for (final Line road : plan.roads)
        {
            if (Geo.distToPolyline(road.points(), false, x + 0.5, z + 0.5) < road.width() / 2 + 2)
            {
                return true;
            }
        }
        for (final Element e : plan.elements)
        {
            if (!e.kind().equals("terrain") && e.shape().outside(x + 0.5, z + 0.5) < 2 && !e.kind().equals("porte"))
            {
                return true;
            }
        }
        return r.roundAt(x, z, 3) != null;
    }
}
