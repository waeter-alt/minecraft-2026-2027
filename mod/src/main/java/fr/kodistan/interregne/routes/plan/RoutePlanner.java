package fr.kodistan.interregne.routes.plan;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

/**
 * Plans a route between two points of a surveyed relief: {@link LatticeSearch} picks the line, the corners are eased,
 * {@link ProfileSolver} sets the heights. Pure computation on a {@link HeightField}: safe on a worker thread.
 */
public final class RoutePlanner
{
    private static final int WINDOW = 10;
    private static final int EASE = 3;
    private static final float[] GREEDS = {1.0F, 2.2F};

    private RoutePlanner()
    {
    }

    /**
     * @return null when either end lies outside the field or no route was found
     */
    public static RoutePlan plan(final HeightField field, final int ax, final int az, final int bx, final int bz)
    {
        return plan(field, ax, az, bx, bz, 4000);
    }

    /**
     * @param budgetMillis how long the search may keep refining its first answer
     */
    public static RoutePlan plan(final HeightField field, final int ax, final int az, final int bx, final int bz, final long budgetMillis)
    {
        return plan(field, ax, az, bx, bz, budgetMillis, null, null);
    }

    /**
     * @param leadA when given, the route starts at its threshold and runs straight out along it first ({@code ax},
     *              {@code az} are then ignored); same for {@code leadB} at the other end
     */
    public static RoutePlan plan(final HeightField field, int ax, int az, int bx, int bz, final long budgetMillis, final Lead leadA, final Lead leadB)
    {
        return plan(field, ax, az, bx, bz, budgetMillis, leadA, leadB, null);
    }

    /**
     * @param join over the field, the centre cells of roads already built that the route may end on instead of
     *             reaching b ({@link #joinMask}); null for none
     */
    public static RoutePlan plan(final HeightField field, int ax, int az, int bx, int bz, final long budgetMillis, final Lead leadA, Lead leadB,
      final byte[] join)
    {
        if (leadA != null)
        {
            ax = leadA.outX();
            az = leadA.outZ();
        }
        if (leadB != null)
        {
            bx = leadB.outX();
            bz = leadB.outZ();
        }
        if (!usable(field, ax, az) || !usable(field, bx, bz) || (ax == bx && az == bz))
        {
            return null;
        }
        final LatticeSearch search = new LatticeSearch(field);
        // The exact search while the time budget lasts (it always does on a route between neighbours); past it, a
        // greedy one that answers fast whatever the distance.
        final long deadline = System.nanoTime() + budgetMillis * 1_000_000L;
        List<int[]> line = null;
        for (final float greed : GREEDS)
        {
            line = search.search(ax, az, bx, bz, greed, greed == 1.0F ? deadline : Long.MAX_VALUE, join);
            if (line != null)
            {
                break;
            }
        }
        if (line == null)
        {
            return null;
        }
        line = new ArrayList<>(line);
        final boolean joined = search.joined;
        if (joined)
        {
            // The road it ends on already leads to B: no lead into B's gate, and it meets that road at its level
            leadB = null;
            bx = line.getLast()[0];
            bz = line.getLast()[1];
        }
        if (leadA != null)
        {
            line.addAll(0, stub(leadA));
            junction(line, leadA.length());
        }
        if (leadB != null)
        {
            final List<int[]> tail = stub(leadB);
            Collections.reverse(tail);
            final int at = line.size() - 1;
            line.addAll(tail);
            junction(line, at);
        }
        final List<int[]> eased = ease(line);
        final int n = eased.size();
        final int[] xs = new int[n];
        final int[] zs = new int[n];
        final int[] guide = new int[n];
        for (int i = 0; i < n; i++)
        {
            xs[i] = eased.get(i)[0];
            zs[i] = eased.get(i)[1];
            guide[i] = eased.get(i)[2];
        }
        final boolean[] bend = bends(xs, zs);
        final byte[] half = new byte[n];
        for (int i = 0; i < n; i++)
        {
            half[i] = 3;
            if (leadA != null)
            {
                half[i] = (byte) Math.min(half[i], narrowing(i));
            }
            if (leadB != null)
            {
                half[i] = (byte) Math.min(half[i], narrowing(n - 1 - i));
            }
        }
        final Footprint footprint = new Footprint(xs, zs, half, field);
        final ProfileSolver solver = new ProfileSolver(field, footprint, xs, zs);
        final int startY = leadA != null ? leadA.y() : field.ground(ax, az);
        final int endY = leadB != null ? leadB.y() : field.ground(bx, bz);
        ProfileSolver.Result profile = solver.solve(guide, bend, WINDOW, startY, endY);
        if (profile == null)
        {
            profile = solver.solve(guide, new boolean[n], WINDOW, startY, endY);
        }
        if (profile == null)
        {
            profile = solver.solve(guide, new boolean[n], WINDOW * 3, startY, endY);
        }
        if (profile == null)
        {
            return null;
        }
        return new RoutePlan(xs, zs, profile.y(), profile.mode(), bend, footprint, profile.cost(), joined);
    }

    /**
     * A tunnel along a line already drawn: down from its first cell, under every cell marked {@code sous}, up again to its last.
     *
     * @param sous       the cells where nothing but a tunnel may run
     * @param profondeur how far under the lowest ground there its floor stays, at least
     * @return null when the ground does not allow it
     */
    public static RoutePlan tunnel(final HeightField field, final int[] xs, final int[] zs, final boolean[] sous, final int profondeur, final int startY, final int endY)
    {
        final int n = xs.length;
        final int[] sol = new int[n];
        for (int i = 0; i < n; i++)
        {
            // What a player built says nothing of the ground under it: the cells next to it do
            sol[i] = Integer.MAX_VALUE;
            for (int dz = -4; dz <= 4; dz++)
            {
                for (int dx = -4; dx <= 4; dx++)
                {
                    if ((field.flags(xs[i] + dx, zs[i] + dz) & (HeightField.BLOCKED | HeightField.UNKNOWN)) == 0)
                    {
                        sol[i] = Math.min(sol[i], field.ground(xs[i] + dx, zs[i] + dz));
                    }
                }
            }
        }
        final int[] connu = sol.clone();
        for (int i = 0; i < n; i++)
        {
            for (int k = 1; connu[i] == Integer.MAX_VALUE && k < n; k++)
            {
                sol[i] = Math.min(i - k >= 0 ? connu[i - k] : Integer.MAX_VALUE, i + k < n ? connu[i + k] : Integer.MAX_VALUE);
                if (sol[i] != Integer.MAX_VALUE)
                {
                    break;
                }
            }
            if (sol[i] == Integer.MAX_VALUE)
            {
                return null;
            }
        }
        final int[] plafond = new int[n];
        final int[] guide = new int[n];
        for (int i = 0; i < n; i++)
        {
            plafond[i] = sous[i] ? sol[i] - profondeur : Integer.MAX_VALUE;
            guide[i] = i == 0 ? startY : i == n - 1 ? endY : sous[i] ? plafond[i] : sol[i];
        }
        // One level every other cell on the way down and up
        for (int i = 0; i < n; i++)
        {
            for (int k = i + 1; k < n && !sous[i]; k++)
            {
                if (sous[k])
                {
                    guide[i] = Math.min(guide[i], plafond[k] + (k - i) / 2);
                    break;
                }
            }
            for (int k = i - 1; k >= 0 && !sous[i]; k--)
            {
                if (sous[k])
                {
                    guide[i] = Math.min(guide[i], plafond[k] + (i - k) / 2);
                    break;
                }
            }
        }
        final boolean[] bend = bends(xs, zs);
        final byte[] half = new byte[n];
        java.util.Arrays.fill(half, (byte) 3);
        final Footprint footprint = new Footprint(xs, zs, half, null);
        final ProfileSolver solver = new ProfileSolver(field, footprint, xs, zs, plafond);
        ProfileSolver.Result profile = solver.solve(guide, bend, WINDOW, startY, endY);
        if (profile == null)
        {
            profile = solver.solve(guide, new boolean[n], WINDOW, startY, endY);
        }
        return profile == null ? null : new RoutePlan(xs, zs, profile.y(), profile.mode(), bend, footprint, profile.cost(), false);
    }

    /**
     * A join mask for {@link #plan}: each road's centre cells, marked with the way the road runs there. Cells in a
     * bend, a diagonal or next to a gap (a tunnel) are left out: a road is only met square on a straight run.
     *
     * @param roads per road, its centre line as {xs, zs}
     */
    public static byte[] joinMask(final HeightField field, final List<int[][]> roads)
    {
        final byte[] mask = new byte[field.w * field.h];
        for (final int[][] road : roads)
        {
            final int[] x = road[0];
            final int[] z = road[1];
            for (int i = 1; i < x.length - 1; i++)
            {
                if (!field.inside(x[i], z[i]))
                {
                    continue;
                }
                final int dx = x[i + 1] - x[i - 1];
                final int dz = z[i + 1] - z[i - 1];
                final byte along = dz == 0 && Math.abs(dx) == 2 ? LatticeSearch.ALONG_X : dx == 0 && Math.abs(dz) == 2 ? LatticeSearch.ALONG_Z : 0;
                if (along != 0)
                {
                    mask[field.index(x[i], z[i])] = along;
                }
            }
        }
        return mask;
    }

    /**
     * Half-width of the road this many cells from a gate's threshold: the three-wide passage, then five, then seven.
     */
    private static int narrowing(final int fromThreshold)
    {
        return fromThreshold <= 2 ? 1 : fromThreshold <= 4 ? 2 : 3;
    }

    /**
     * The straight cells of a lead, threshold first, up to (not including) the point where the search starts.
     */
    private static List<int[]> stub(final Lead lead)
    {
        final List<int[]> out = new ArrayList<>(lead.length());
        for (int k = 0; k < lead.length(); k++)
        {
            final int x = lead.x() + lead.nx() * k;
            final int z = lead.z() + lead.nz() * k;
            out.add(new int[] {x, z, lead.y(), 0});
        }
        return out;
    }

    /**
     * Marks the cell where a lead meets the searched line as a corner when the line turns there, so the turn is
     * eased like any other.
     */
    private static void junction(final List<int[]> line, final int at)
    {
        if (at <= 0 || at >= line.size() - 1)
        {
            return;
        }
        final int[] p = line.get(at - 1);
        final int[] c = line.get(at);
        final int[] q = line.get(at + 1);
        if (c[0] - p[0] != q[0] - c[0] || c[1] - p[1] != q[1] - c[1])
        {
            line.set(at, new int[] {c[0], c[1], c[2], 1});
        }
    }

    private static boolean usable(final HeightField field, final int x, final int z)
    {
        return field.inside(x, z) && (field.flags(x, z) & (HeightField.UNKNOWN | HeightField.LAVA)) == 0;
    }

    /**
     * Cuts each square corner with a short diagonal (up to {@link #EASE} cells each way, less when the straight
     * runs around it are short), so a bend reads as a curve instead of a right angle.
     */
    private static List<int[]> ease(final List<int[]> line)
    {
        final int n = line.size();
        final int[] cut = new int[n];
        int previousCorner = 0;
        final List<Integer> corners = new ArrayList<>();
        for (int i = 1; i < n - 1; i++)
        {
            if (line.get(i)[3] == 1)
            {
                corners.add(i);
            }
        }
        for (int c = 0; c < corners.size(); c++)
        {
            final int at = corners.get(c);
            final int before = at - previousCorner;
            final int after = (c + 1 < corners.size() ? corners.get(c + 1) : n - 1) - at;
            cut[at] = Math.min(EASE, Math.min(before / 2, after / 2));
            previousCorner = at;
        }
        final List<int[]> out = new ArrayList<>(n);
        int i = 0;
        while (i < n)
        {
            int corner = -1;
            for (int look = i; look <= Math.min(n - 1, i + EASE); look++)
            {
                if (cut[look] > 0 && look - cut[look] == i)
                {
                    corner = look;
                    break;
                }
            }
            if (corner < 0)
            {
                out.add(line.get(i));
                i++;
                continue;
            }
            final int m = cut[corner];
            final int[] from = line.get(corner - m);
            final int[] to = line.get(corner + m);
            final int sx = Integer.signum(to[0] - from[0]);
            final int sz = Integer.signum(to[1] - from[1]);
            out.add(from);
            for (int k = 1; k < m; k++)
            {
                out.add(new int[] {from[0] + sx * k, from[1] + sz * k, line.get(corner)[2], 0});
            }
            i = corner + m;
        }
        return out;
    }

    /**
     * Cells whose step to a neighbour is diagonal or turns, and the two cells on either side of them.
     */
    private static boolean[] bends(final int[] xs, final int[] zs)
    {
        final int n = xs.length;
        final boolean[] turning = new boolean[n];
        for (int i = 1; i < n - 1; i++)
        {
            final int inX = xs[i] - xs[i - 1];
            final int inZ = zs[i] - zs[i - 1];
            final int outX = xs[i + 1] - xs[i];
            final int outZ = zs[i + 1] - zs[i];
            turning[i] = inX != outX || inZ != outZ || (inX != 0 && inZ != 0);
        }
        final boolean[] bend = new boolean[n];
        for (int i = 0; i < n; i++)
        {
            if (turning[i])
            {
                for (int k = Math.max(0, i - 2); k <= Math.min(n - 1, i + 2); k++)
                {
                    bend[k] = true;
                }
            }
        }
        return bend;
    }
}
