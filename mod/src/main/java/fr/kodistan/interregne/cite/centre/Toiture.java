package fr.kodistan.interregne.cite.centre;

import fr.kodistan.interregne.cite.build.Brush;
import fr.kodistan.interregne.cite.build.Brush.RoofKind;
import fr.kodistan.interregne.cite.build.Canvas;
import fr.kodistan.interregne.cite.build.Mat;
import fr.kodistan.interregne.cite.build.Palette;
import net.minecraft.core.Direction;
import net.minecraft.world.level.block.state.BlockState;
import org.jetbrains.annotations.Nullable;

import java.util.Arrays;
import java.util.List;

/**
 * A roof made of several wings that cross: each wing is a gable or hip roof over its own wall box, and each column takes
 * the highest of the wings that cover it, climbing the way that wing climbs. Cross gables, valleys and dormers come
 * out of it without special cases. Every stair is reported with {@link Canvas#roof}, so the checks verify it climbs toward
 * a ridge. Walls end at {@code yBase} like {@link Brush#roof}.
 */
final class Toiture
{
    /**
     * One wing: the outer box of its walls, its kind, the Y of its eave course, how far it overhangs, blocks gained per block.
     */
    record Aile(int x0, int z0, int x1, int z1, RoofKind kind, int yBase, int over, int pitch)
    {
        int ax()
        {
            return x0 - over;
        }

        int bx()
        {
            return x1 + over;
        }

        int az()
        {
            return z0 - over;
        }

        int bz()
        {
            return z1 + over;
        }

        boolean covers(final int x, final int z)
        {
            return x >= ax() && x <= bx() && z >= az() && z <= bz();
        }

        int height(final int x, final int z)
        {
            final int dx = Math.min(x - ax(), bx() - x);
            final int dz = Math.min(z - az(), bz() - z);
            final int d = switch (kind)
            {
                case PIGNON_X -> dz;
                case PIGNON_Z -> dx;
                case CROUPE -> Math.min(dx, dz);
            };
            return yBase + d * pitch;
        }

        /**
         * Which way this wing climbs at a column; null on the ridge of an odd-width roof.
         */
        @Nullable
        Direction climb(final int x, final int z)
        {
            final int nx = bx() - ax() + 1;
            final int nz = bz() - az() + 1;
            final int i = x - ax();
            final int k = z - az();
            final int dx = Math.min(i, nx - 1 - i);
            final int dz = Math.min(k, nz - 1 - k);
            final boolean alongX = switch (kind)
            {
                case PIGNON_Z -> true;
                case PIGNON_X -> false;
                case CROUPE -> dx < dz || (dx == dz && !(nx % 2 == 1 && i == nx / 2));
            };
            if (alongX)
            {
                if (nx % 2 == 1 && i == nx / 2)
                {
                    return null;
                }
                return i < nx / 2 ? Direction.EAST : Direction.WEST;
            }
            if (nz % 2 == 1 && k == nz / 2)
            {
                return null;
            }
            return k < nz / 2 ? Direction.SOUTH : Direction.NORTH;
        }
    }

    /**
     * What was built: the roof's surface height per column (Integer.MIN_VALUE where there is none) and its top.
     */
    static final class Result
    {
        final int   ax;
        final int   az;
        final int[][] top;
        final int   max;

        Result(final int ax, final int az, final int[][] top, final int max)
        {
            this.ax = ax;
            this.az = az;
            this.top = top;
            this.max = max;
        }

        int surface(final int x, final int z)
        {
            final int i = x - ax;
            final int k = z - az;
            return i < 0 || k < 0 || i >= top.length || k >= top[0].length ? Integer.MIN_VALUE : top[i][k];
        }
    }

    private Toiture()
    {
    }

    /**
     * Builds the roof. With {@code gable}, the end walls of gable wings are walled up to the roof.
     */
    static Result build(final Canvas c, final List<Aile> ailes, final Palette.Roof m, @Nullable final Mat gable)
    {
        int ax = Integer.MAX_VALUE;
        int az = Integer.MAX_VALUE;
        int bx = Integer.MIN_VALUE;
        int bz = Integer.MIN_VALUE;
        for (final Aile a : ailes)
        {
            ax = Math.min(ax, a.ax());
            az = Math.min(az, a.az());
            bx = Math.max(bx, a.bx());
            bz = Math.max(bz, a.bz());
        }
        final int nx = bx - ax + 1;
        final int nz = bz - az + 1;
        final int[][] top = new int[nx][nz];
        final int[][] base = new int[nx][nz];
        final Aile[][] win = new Aile[nx][nz];
        int max = Integer.MIN_VALUE;
        for (int i = 0; i < nx; i++)
        {
            for (int k = 0; k < nz; k++)
            {
                top[i][k] = Integer.MIN_VALUE;
                base[i][k] = Integer.MAX_VALUE;
                for (final Aile a : ailes)
                {
                    if (!a.covers(ax + i, az + k))
                    {
                        continue;
                    }
                    final int h = a.height(ax + i, az + k);
                    if (insideWalls(ailes, a, ax + i, az + k, h))
                    {
                        continue;
                    }
                    base[i][k] = Math.min(base[i][k], a.yBase());
                    if (h > top[i][k])
                    {
                        top[i][k] = h;
                        win[i][k] = a;
                    }
                }
                max = Math.max(max, top[i][k]);
            }
        }
        for (int i = 0; i < nx; i++)
        {
            for (int k = 0; k < nz; k++)
            {
                final Aile a = win[i][k];
                if (a == null)
                {
                    continue;
                }
                final int t = top[i][k];
                int lowest = Integer.MAX_VALUE;
                for (final Direction d : Direction.Plane.HORIZONTAL)
                {
                    final int ni = i + d.getStepX();
                    final int nk = k + d.getStepZ();
                    final boolean out = ni < 0 || nk < 0 || ni >= nx || nk >= nz || win[ni][nk] == null;
                    lowest = Math.min(lowest, out ? base[i][k] - 1 : top[ni][nk]);
                }
                final int x = ax + i;
                final int z = az + k;
                for (int y = Math.max(base[i][k], t - lowest >= 2 ? lowest : lowest + 1); y < t; y++)
                {
                    c.set(x, y, z, m.full().get());
                }
                final Direction up = a.climb(x, z);
                if (up != null)
                {
                    c.set(x, t, z, m.stairs().stairs(up, false));
                    c.roof(x, t, z);
                    if (c.isAir(x, t - 1, z) && t - 1 >= base[i][k])
                    {
                        c.set(x, t - 1, z, m.stairs().stairs(up.getOpposite(), true));
                    }
                }
                else
                {
                    c.set(x, t - 1, z, m.full().get());
                    c.set(x, t, z, m.slab().slab(false));
                }
            }
        }
        if (gable != null)
        {
            for (final Aile a : ailes)
            {
                fillGables(c, a, gable.get());
            }
        }
        return new Result(ax, az, top, max);
    }

    /**
     * Whether a column of {@code a}'s roof at height {@code h} lies inside the walls of another wing that rise higher: the
     * overhang of a lower wing that leans on a taller one would otherwise cut into its rooms.
     */
    private static boolean insideWalls(final List<Aile> ailes, final Aile a, final int x, final int z, final int h)
    {
        for (final Aile o : ailes)
        {
            if (o != a && x >= o.x0() && x <= o.x1() && z >= o.z0() && z <= o.z1() && h < o.yBase())
            {
                return true;
            }
        }
        return false;
    }

    private static void fillGables(final Canvas c, final Aile a, final BlockState wall)
    {
        if (a.kind() == RoofKind.CROUPE)
        {
            return;
        }
        for (int x = a.x0(); x <= a.x1(); x++)
        {
            for (int z = a.z0(); z <= a.z1(); z++)
            {
                final boolean end = a.kind() == RoofKind.PIGNON_Z ? (z == a.z0() || z == a.z1()) : (x == a.x0() || x == a.x1());
                if (!end)
                {
                    continue;
                }
                for (int y = a.yBase(); y < a.height(x, z); y++)
                {
                    c.setIfAir(x, y, z, wall);
                }
            }
        }
    }

    /**
     * Timber and a window on the plaster of a gable end that looks toward {@code out}: posts where the wall below has
     * them, a collar beam two blocks up, a window under the ridge.
     */
    static void pignon(final Canvas c, final Aile a, final Direction out, final Palette p)
    {
        final boolean alongX = out.getAxis() == Direction.Axis.Z;
        final int plane = switch (out)
        {
            case SOUTH -> a.z1();
            case NORTH -> a.z0();
            case EAST -> a.x1();
            default -> a.x0();
        };
        final int start = alongX ? a.x0() : a.z0();
        final int count = alongX ? a.x1() - a.x0() + 1 : a.z1() - a.z0() + 1;
        final int[] posts = Brush.posts(count);
        final BlockState plaster = p.plaster().get();
        for (int u = 0; u < count; u++)
        {
            final int x = alongX ? start + u : plane;
            final int z = alongX ? plane : start + u;
            final int uu = u;
            final boolean post = Arrays.stream(posts).anyMatch(q -> q == uu);
            for (int y = a.yBase(); y < a.yBase() + 40; y++)
            {
                if (!c.get(x, y, z).is(plaster.getBlock()))
                {
                    break;
                }
                if (post)
                {
                    c.set(x, y, z, p.timber().axis(Direction.Axis.Y));
                }
                else if (y == a.yBase() + 2)
                {
                    c.set(x, y, z, p.timber().axis(alongX ? Direction.Axis.X : Direction.Axis.Z));
                }
            }
        }
        final int mid = start + count / 2;
        final int wx = alongX ? mid : plane;
        final int wz = alongX ? plane : mid;
        for (int y = a.yBase() + 3; y <= a.yBase() + 5; y++)
        {
            if (c.get(wx, y, wz).is(plaster.getBlock()) && c.get(wx, y + 1, wz).is(plaster.getBlock()))
            {
                c.set(wx, y, wz, p.window().get());
                c.set(wx, y + 1, wz, p.window().get());
                return;
            }
        }
    }

    /**
     * Height of the roof of these wings at a column (Integer.MIN_VALUE where none covers it).
     */
    static int hauteur(final List<Aile> ailes, final int x, final int z)
    {
        int h = Integer.MIN_VALUE;
        for (final Aile a : ailes)
        {
            if (a.covers(x, z))
            {
                h = Math.max(h, a.height(x, z));
            }
        }
        return h;
    }

    /**
     * The wing of a dormer whose front wall stands on a slope of surface height {@code hm} at ({@code x}, {@code z}), facing
     * {@code out}: three blocks wide, running back into the roof.
     */
    static Aile lucarneAile(final int x, final int z, final Direction out, final int hm, final int pitch)
    {
        final int back = 6;
        return switch (out)
        {
            case SOUTH -> new Aile(x - 1, z - back + 1, x + 1, z, RoofKind.PIGNON_Z, hm + 3, 1, pitch);
            case NORTH -> new Aile(x - 1, z, x + 1, z + back - 1, RoofKind.PIGNON_Z, hm + 3, 1, pitch);
            case EAST -> new Aile(x - back + 1, z - 1, x, z + 1, RoofKind.PIGNON_X, hm + 3, 1, pitch);
            default -> new Aile(x, z - 1, x + back - 1, z + 1, RoofKind.PIGNON_X, hm + 3, 1, pitch);
        };
    }

    /**
     * The walls of that dormer, on a roof built already: a window flanked by plaster, cheeks that close its sides.
     */
    static void lucarneMurs(final Canvas c, final List<Aile> main, final int x, final int z, final Direction out, final Palette p)
    {
        final int[] along = Brush.alongOf(out);
        final int hm = hauteur(main, x, z);
        for (int y = hm + 1; y <= hm + 2; y++)
        {
            for (int u = -1; u <= 1; u++)
            {
                c.set(x + along[0] * u, y, z + along[1] * u, u == 0 ? p.window().get() : p.plaster().get());
            }
        }
        for (int back = 1; back <= 5; back++)
        {
            for (final int u : new int[] {-1, 1})
            {
                final int px = x + along[0] * u - out.getStepX() * back;
                final int pz = z + along[1] * u - out.getStepZ() * back;
                final int s = hauteur(main, px, pz);
                for (int y = s + 1; y <= hm + 2; y++)
                {
                    c.setIfAir(px, y, pz, p.plaster().get());
                }
            }
        }
    }

    /**
     * A conical roof over a round tower of radius r centred on (cx, cz), like {@link Brush#cone} but every course rests on the one
     * below it: a steep roof fills down to the lower neighbour's own top, so no ring of the cone hangs by its corners.
     */
    static int cone(final Canvas c, final int cx, final int cz, final double r, final int yBase, final double pitch, final Palette.Roof m)
    {
        final double rr = r + 1;
        final int n = (int) Math.ceil(rr);
        final int size = 2 * n + 1;
        final int[][] top = new int[size][size];
        int max = yBase;
        for (int i = 0; i < size; i++)
        {
            for (int k = 0; k < size; k++)
            {
                final double d = Math.hypot(i - n, k - n);
                top[i][k] = d > rr ? Integer.MIN_VALUE : yBase + (int) Math.floor((rr - d) * pitch);
                max = Math.max(max, top[i][k]);
            }
        }
        for (int i = 0; i < size; i++)
        {
            for (int k = 0; k < size; k++)
            {
                final int t = top[i][k];
                if (t == Integer.MIN_VALUE)
                {
                    continue;
                }
                int lowest = Integer.MAX_VALUE;
                for (final Direction d : Direction.Plane.HORIZONTAL)
                {
                    final int ni = i + d.getStepX();
                    final int nk = k + d.getStepZ();
                    lowest = Math.min(lowest, ni < 0 || nk < 0 || ni >= size || nk >= size || top[ni][nk] == Integer.MIN_VALUE ? yBase - 1 : top[ni][nk]);
                }
                final int x = cx + i - n;
                final int z = cz + k - n;
                for (int y = Math.max(yBase, t - lowest >= 2 ? lowest : lowest + 1); y < t; y++)
                {
                    c.set(x, y, z, m.full().get());
                }
                if (i == n && k == n)
                {
                    c.set(x, t, z, m.full().get());
                    c.set(x, t + 1, z, net.minecraft.world.level.block.Blocks.LIGHTNING_ROD.defaultBlockState());
                    max = Math.max(max, t + 1);
                    continue;
                }
                final int ddx = n - i;
                final int ddz = n - k;
                final Direction up = Math.abs(ddx) >= Math.abs(ddz) ? (ddx > 0 ? Direction.EAST : Direction.WEST) : (ddz > 0 ? Direction.SOUTH : Direction.NORTH);
                if (top[i + up.getStepX()][k + up.getStepZ()] >= t)
                {
                    c.set(x, t, z, m.stairs().stairs(up, false));
                    c.roof(x, t, z);
                    if (c.isAir(x, t - 1, z) && t - 1 >= yBase)
                    {
                        c.set(x, t - 1, z, m.stairs().stairs(up.getOpposite(), true));
                    }
                }
                else
                {
                    c.set(x, t, z, m.full().get());
                }
            }
        }
        return max;
    }
}
