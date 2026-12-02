package fr.kodistan.interregne.cite.eglise;

import fr.kodistan.interregne.cite.build.Brush;
import fr.kodistan.interregne.cite.build.Canvas;
import fr.kodistan.interregne.cite.build.Mat;
import fr.kodistan.interregne.cite.build.Palette.Roof;
import fr.kodistan.interregne.cite.build.Palettes;
import net.minecraft.core.Direction;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;

import java.util.HashMap;
import java.util.Map;

/**
 * The pieces of gothic architecture the church is made of, drawn on any canvas: pointed arches of any span, a wall seen
 * as a flat grid (so an opening is drawn the same in a north wall and an east one), the rosace, stone with a little
 * variety, and a conical spire around any centre (a tower with an even width has its centre on a block's edge).
 */
final class Gothique
{
    private Gothique()
    {
    }

    /**
     * How high above its springing line a pointed arch of {@code span} blocks reaches over its cell {@code i} (0 on the
     * left spring): the meeting of two circles of radius {@code span}, each centred on the opposite spring.
     */
    static int og(final int span, final int i)
    {
        final double u = i + 0.5;
        final double left = Math.sqrt(Math.max(0, span * span - (span - u) * (span - u)));
        final double right = Math.sqrt(Math.max(0, span * span - u * u));
        return (int) Math.floor(Math.min(left, right));
    }

    /**
     * Stone of a wall, a few blocks worn or dressed so it is never flat.
     */
    static BlockState stone(final long seed, final int x, final int y, final int z)
    {
        final double n = Brush.noise(seed, x, y, z);
        return n < 0.16 ? Palettes.PIERRE_USEE.get() : n < 0.26 ? Palettes.PIERRE_CHAINE.get() : Palettes.PIERRE.get();
    }

    /**
     * A wall as a grid: {@code u} runs along it, {@code y} is height and {@code t} goes into the wall from its outer face
     * (t = 0), which sits on the line {@code fixed} of the other axis and looks toward {@code out}.
     */
    record Wall(Canvas c, boolean alongX, int fixed, Direction out)
    {
        int x(final int u, final int t)
        {
            return alongX ? u : fixed - out.getStepX() * t;
        }

        int z(final int u, final int t)
        {
            return alongX ? fixed - out.getStepZ() * t : u;
        }

        void set(final int u, final int y, final int t, final BlockState s)
        {
            c.set(x(u, t), y, z(u, t), s);
        }

        void setIfAir(final int u, final int y, final int t, final BlockState s)
        {
            c.setIfAir(x(u, t), y, z(u, t), s);
        }

        BlockState get(final int u, final int y, final int t)
        {
            return c.get(x(u, t), y, z(u, t));
        }
    }

    /**
     * Whether the cell (u, y) is in a pointed opening {@code span} wide starting at {@code u0}, from {@code yBottom} up
     * to the arch springing at {@code ySpring}.
     */
    static boolean inOpening(final int u0, final int span, final int yBottom, final int ySpring, final int u, final int y)
    {
        return u >= u0 && u < u0 + span && y >= yBottom && y <= ySpring + og(span, u - u0);
    }

    /**
     * Cuts a pointed opening through layers t0…t1 of the wall.
     */
    static void cutOpening(final Wall w, final int u0, final int span, final int yBottom, final int ySpring, final int t0, final int t1)
    {
        for (int u = u0; u < u0 + span; u++)
        {
            for (int y = yBottom; y <= ySpring + og(span, u - u0); y++)
            {
                for (int t = t0; t <= t1; t++)
                {
                    w.set(u, y, t, Blocks.AIR.defaultBlockState());
                }
            }
        }
    }

    /**
     * Fills an opening's cells in layer t with a material, e.g. the glass of a window.
     */
    static void fillOpening(final Wall w, final int u0, final int span, final int yBottom, final int ySpring, final int t, final Mat mat)
    {
        for (int u = u0; u < u0 + span; u++)
        {
            for (int y = yBottom; y <= ySpring + og(span, u - u0); y++)
            {
                w.set(u, y, t, mat.get());
            }
        }
    }

    /**
     * A moulding of {@code width} blocks around an opening, on layer t (the sill below is left alone).
     */
    static void archRing(final Wall w, final int u0, final int span, final int yBottom, final int ySpring, final int t, final int width, final Mat mat)
    {
        final int top = ySpring + og(span, span / 2);
        for (int u = u0 - width; u < u0 + span + width; u++)
        {
            for (int y = yBottom; y <= top + width; y++)
            {
                if (inOpening(u0, span, yBottom, ySpring, u, y))
                {
                    continue;
                }
                boolean near = false;
                for (int du = -width; du <= width && !near; du++)
                {
                    for (int dy = -width; dy <= width && !near; dy++)
                    {
                        near = Math.abs(du) + Math.abs(dy) <= width && inOpening(u0, span, yBottom, ySpring, u + du, y + dy);
                    }
                }
                if (near)
                {
                    w.set(u, y, t, mat.get());
                }
            }
        }
    }

    /**
     * A rose window: a hub of gold, petals of red, a tracery ring, then blue, violet and green lights, spokes in stone and
     * a rim. Centred on ({@code uc}, {@code yc}) in block-edge coordinates, filling layers t0…t1.
     */
    static void rosace(final Wall w, final double uc, final double yc, final double radius, final int t0, final int t1)
    {
        final Mat[] outer = {EgliseMats.VITRAIL_BLEU, EgliseMats.VITRAIL_VIOLET, EgliseMats.VITRAIL_VERT, EgliseMats.VITRAIL_VIOLET};
        final int r = (int) Math.ceil(radius) + 1;
        for (int u = (int) Math.floor(uc) - r; u <= (int) Math.ceil(uc) + r; u++)
        {
            for (int y = (int) Math.floor(yc) - r; y <= (int) Math.ceil(yc) + r; y++)
            {
                final double du = u + 0.5 - uc;
                final double dy = y + 0.5 - yc;
                final double d = Math.hypot(du, dy);
                if (d > radius + 0.6)
                {
                    continue;
                }
                final double angle = Math.atan2(dy, du) + Math.PI;
                final boolean spoke = d > 1.4 && (Math.abs(du) < 0.55 || Math.abs(dy) < 0.55 || Math.abs(Math.abs(du) - Math.abs(dy)) < 0.55);
                final Mat mat;
                if (d > radius - 0.9)
                {
                    mat = Palettes.PIERRE_CHAINE;
                }
                else if (d < 1.4)
                {
                    mat = EgliseMats.VITRAIL_OR;
                }
                else if (spoke || (d > 2.7 && d < 3.5))
                {
                    mat = Palettes.PIERRE_CHAINE;
                }
                else if (d < 2.7)
                {
                    mat = ((int) (angle / (Math.PI / 4)) % 2 == 0) ? EgliseMats.VITRAIL_ROUGE : EgliseMats.VITRAIL_OR;
                }
                else
                {
                    mat = outer[(int) (angle / (Math.PI / 6)) % outer.length];
                }
                for (int t = t0; t <= t1; t++)
                {
                    w.set(u, y, t, mat.get());
                }
            }
        }
    }

    /**
     * A conical roof or spire around a centre given in block-edge coordinates: climbs {@code pitch} blocks per block
     * inward from {@code yBase}, one block of overhang past the radius. Like {@link Brush#cone}, but not tied to a
     * block's centre. Returns the top Y.
     */
    static int spire(final Canvas c, final double cx, final double cz, final double r, final int yBase, final double pitch, final Roof m)
    {
        final double rr = r + 1;
        final int x0 = (int) Math.floor(cx - rr) - 1;
        final int x1 = (int) Math.ceil(cx + rr) + 1;
        final int z0 = (int) Math.floor(cz - rr) - 1;
        final int z1 = (int) Math.ceil(cz + rr) + 1;
        final Map<Long, Integer> top = new HashMap<>();
        int max = yBase;
        for (int x = x0; x <= x1; x++)
        {
            for (int z = z0; z <= z1; z++)
            {
                final double d = Math.hypot(x + 0.5 - cx, z + 0.5 - cz);
                if (d <= rr)
                {
                    final int t = yBase + (int) Math.floor((rr - d) * pitch);
                    top.put(key(x, z), t);
                    max = Math.max(max, t);
                }
            }
        }
        for (final Map.Entry<Long, Integer> e : top.entrySet())
        {
            final int x = (int) (e.getKey() >> 32);
            final int z = (int) (long) e.getKey();
            final int t = e.getValue();
            int lowest = Integer.MAX_VALUE;
            for (final Direction d : Direction.Plane.HORIZONTAL)
            {
                final Integer n = top.get(key(x + d.getStepX(), z + d.getStepZ()));
                lowest = Math.min(lowest, n == null ? yBase - 1 : n);
            }
            for (int y = Math.max(yBase, lowest + 1); y < t; y++)
            {
                c.set(x, y, z, m.full().get());
            }
            final double dx = cx - (x + 0.5);
            final double dz = cz - (z + 0.5);
            final Direction up = Math.abs(dx) >= Math.abs(dz) ? (dx > 0 ? Direction.EAST : Direction.WEST) : (dz > 0 ? Direction.SOUTH : Direction.NORTH);
            final Integer ahead = top.get(key(x + up.getStepX(), z + up.getStepZ()));
            if (ahead != null && ahead >= t)
            {
                c.set(x, t, z, m.stairs().stairs(up, false));
                c.roof(x, t, z);
                if (t - 1 >= yBase && c.isAir(x, t - 1, z))
                {
                    c.set(x, t - 1, z, m.stairs().stairs(up.getOpposite(), true));
                }
            }
            else
            {
                c.set(x, t, z, m.full().get());
            }
        }
        return max;
    }

    private static long key(final int x, final int z)
    {
        return ((long) x << 32) | (z & 0xffffffffL);
    }
}
