package fr.kodistan.interregne.cite.murailles;

import fr.kodistan.interregne.cite.build.Canvas;
import fr.kodistan.interregne.cite.build.Marker;
import fr.kodistan.interregne.cite.murailles.Rempart.Round;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.level.EmptyBlockGetter;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.DoorBlock;
import net.minecraft.world.level.block.LadderBlock;
import net.minecraft.world.level.block.StairBlock;
import net.minecraft.world.level.block.state.BlockState;

import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;

/**
 * The open terraces of the towers (the gardens of the corner towers and of the north bastion, the lookouts of some flank
 * towers), once every tower is drawn: lamp posts until no cell where a monster could stand is left without block light
 * (reliquat B2 R12: about 390 such cells on the corner terraces), then the terrace's cat, set on a full floor under the
 * open sky (reliquat B2 R13: it was put inside the turret, in its floor).
 * <p>
 * The light is worked out as the game does, from what the tower pass drew alone, on the safe side: a shaped block counts as
 * a wall, and the lights of the other structures (curtains, gates) do not count.
 */
public final class Terrasses
{
    /** How high over the deck the terrace's things stand (the turret, its roof and the lamp posts included). */
    private static final int ABOVE = 16;

    private Terrasses()
    {
    }

    /** Lights the terrace of the tower, then sets its cat. Returns the number of lamp posts put up. */
    public static int amenager(final Canvas c, final Round t, final int deck)
    {
        final int posts = eclairer(c, t, deck);
        final int[] cat = chat(c, t, deck);
        if (cat != null)
        {
            c.marker(Marker.animal(cat[0], cat[1], cat[2], "minecraft:cat", "mur_chat_tour_" + t.id()));
        }
        return posts;
    }

    /** The dark cells of the terrace where a monster could stand, as {x, y, z}: the survey {@link #eclairer} brings to zero. */
    public static List<int[]> relever(final Canvas c, final Round t, final int deck)
    {
        final List<int[]> out = new ArrayList<>();
        for (final long k : new Lumiere(c, t, deck).dark())
        {
            out.add(new int[] {BlockPos.getX(k), BlockPos.getY(k), BlockPos.getZ(k)});
        }
        return out;
    }

    static int eclairer(final Canvas c, final Round t, final int deck)
    {
        int placed = 0;
        for (int guard = 0; guard < 80; guard++)
        {
            final List<Long> dark = new Lumiere(c, t, deck).dark();
            if (dark.isEmpty())
            {
                break;
            }
            final List<Long> zone = zone(dark.get(0), new HashSet<>(dark));
            double sx = 0;
            double sz = 0;
            for (final long k : zone)
            {
                sx += BlockPos.getX(k);
                sz += BlockPos.getZ(k);
            }
            final double cx = sx / zone.size();
            final double cz = sz / zone.size();
            zone.sort((a, b) -> Double.compare(d2(a, cx, cz), d2(b, cx, cz)));
            long post = Long.MIN_VALUE;
            for (final long k : zone)
            {
                if (roomForPost(c, t, BlockPos.getX(k), BlockPos.getY(k), BlockPos.getZ(k)))
                {
                    post = k;
                    break;
                }
            }
            if (post != Long.MIN_VALUE)
            {
                final int x = BlockPos.getX(post);
                final int y = BlockPos.getY(post);
                final int z = BlockPos.getZ(post);
                c.set(x, y, z, Blocks.STONE_BRICK_WALL.defaultBlockState());
                c.set(x, y + 1, z, Blocks.STONE_BRICK_WALL.defaultBlockState());
                c.set(x, y + 2, z, Blocks.LANTERN.defaultBlockState());
            }
            else
            {
                // No room for a post (a corner of the turret, under a low ceiling): a lantern on the floor, in the middle of the dark
                final long k = zone.get(0);
                c.set(BlockPos.getX(k), BlockPos.getY(k), BlockPos.getZ(k), Blocks.LANTERN.defaultBlockState());
            }
            placed++;
        }
        return placed;
    }

    private static double d2(final long k, final double cx, final double cz)
    {
        final double dx = BlockPos.getX(k) - cx;
        final double dz = BlockPos.getZ(k) - cz;
        return dx * dx + dz * dz;
    }

    /** The dark cells joined to {@code from} by their sides or a step of one. */
    private static List<Long> zone(final long from, final Set<Long> dark)
    {
        final List<Long> out = new ArrayList<>();
        final Set<Long> seen = new HashSet<>();
        final ArrayDeque<Long> queue = new ArrayDeque<>();
        queue.add(from);
        seen.add(from);
        while (!queue.isEmpty())
        {
            final long k = queue.poll();
            out.add(k);
            for (final Direction d : Direction.Plane.HORIZONTAL)
            {
                for (int dy = -1; dy <= 1; dy++)
                {
                    final long n = BlockPos.asLong(BlockPos.getX(k) + d.getStepX(), BlockPos.getY(k) + dy, BlockPos.getZ(k) + d.getStepZ());
                    if (dark.contains(n) && seen.add(n))
                    {
                        queue.add(n);
                    }
                }
            }
        }
        return out;
    }

    /**
     * A post needs three free cells under the open sky, off the way out of the turret's door (the cells south of the tower's
     * centre, a block to each side), and no door, stair or ladder beside it.
     */
    private static boolean roomForPost(final Canvas c, final Round t, final int x, final int y, final int z)
    {
        if (Math.abs(x - t.x()) <= 1 && z > t.z())
        {
            return false;
        }
        for (int h = 0; h < 3; h++)
        {
            if (!c.isAir(x, y + h, z))
            {
                return false;
            }
        }
        if (!open(c, x, y, z))
        {
            return false;
        }
        for (final Direction d : Direction.Plane.HORIZONTAL)
        {
            final BlockState n = c.get(x + d.getStepX(), y, z + d.getStepZ());
            if (n.getBlock() instanceof DoorBlock || n.getBlock() instanceof StairBlock || n.getBlock() instanceof LadderBlock)
            {
                return false;
            }
        }
        return true;
    }

    /** Nothing drawn over the cell up to the top of the terrace's things. */
    private static boolean open(final Canvas c, final int x, final int y, final int z)
    {
        for (int k = y + 1; k <= y + ABOVE; k++)
        {
            if (!c.isAir(x, k, z))
            {
                return false;
            }
        }
        return true;
    }

    /**
     * The cat's cell: the one nearest to its old spot (three blocks south-east of the centre) where it stands on a full floor
     * at the terrace's level, with two free cells and the open sky over it, so never in the turret.
     */
    static int[] chat(final Canvas c, final Round t, final int deck)
    {
        final int y = deck + 1;
        int[] best = null;
        double bestD = Double.MAX_VALUE;
        final int rad = t.r();
        for (int dx = -rad; dx <= rad; dx++)
        {
            for (int dz = -rad; dz <= rad; dz++)
            {
                if (Math.hypot(dx, dz) > rad - 2)
                {
                    continue;
                }
                final int x = t.x() + dx;
                final int z = t.z() + dz;
                final double d = Math.hypot(dx - 3, dz - 3);
                if (d < bestD && sturdy(c.get(x, y - 1, z)) && c.isAir(x, y, z) && c.isAir(x, y + 1, z) && open(c, x, y, z))
                {
                    best = new int[] {x, y, z};
                    bestD = d;
                }
            }
        }
        return best;
    }

    private static boolean sturdy(final BlockState s)
    {
        return s.isCollisionShapeFullBlock(EmptyBlockGetter.INSTANCE, BlockPos.ZERO);
    }

    /** Block light over the box of the tower's top, from what the canvas holds. */
    private static final class Lumiere
    {
        private final Canvas c;
        private final Round  t;
        private final int    x0, y0, z0, nx, ny, nz;
        private final byte[] light;

        Lumiere(final Canvas c, final Round t, final int deck)
        {
            this.c = c;
            this.t = t;
            final int reach = t.r() + 2;
            x0 = t.x() - reach;
            z0 = t.z() - reach;
            y0 = deck - 2;
            nx = 2 * reach + 1;
            nz = 2 * reach + 1;
            ny = ABOVE + 4;
            light = new byte[nx * ny * nz];
            final ArrayDeque<Integer> queue = new ArrayDeque<>();
            for (int i = 0; i < light.length; i++)
            {
                final int e = c.get(x(i), y(i), z(i)).getLightEmission(EmptyBlockGetter.INSTANCE, BlockPos.ZERO);
                if (e > 0)
                {
                    light[i] = (byte) e;
                    queue.add(i);
                }
            }
            while (!queue.isEmpty())
            {
                final int i = queue.poll();
                for (final Direction d : Direction.values())
                {
                    final int j = index(x(i) + d.getStepX(), y(i) + d.getStepY(), z(i) + d.getStepZ());
                    if (j < 0)
                    {
                        continue;
                    }
                    final int v = light[i] - dampening(c.get(x(j), y(j), z(j)));
                    if (v > light[j])
                    {
                        light[j] = (byte) v;
                        queue.add(j);
                    }
                }
            }
        }

        private int x(final int i)
        {
            return x0 + i / (ny * nz);
        }

        private int y(final int i)
        {
            return y0 + (i / nz) % ny;
        }

        private int z(final int i)
        {
            return z0 + i % nz;
        }

        private int index(final int x, final int y, final int z)
        {
            if (x < x0 || y < y0 || z < z0 || x >= x0 + nx || y >= y0 + ny || z >= z0 + nz)
            {
                return -1;
            }
            return ((x - x0) * ny + (y - y0)) * nz + (z - z0);
        }

        private static int dampening(final BlockState s)
        {
            if (s.isAir())
            {
                return 1;
            }
            if (s.useShapeForLightOcclusion())
            {
                return 15;
            }
            return Math.max(1, s.getLightBlock(EmptyBlockGetter.INSTANCE, BlockPos.ZERO));
        }

        /** Where a monster could appear on the terrace: inside the drum, over the deck, two free cells over a full block. */
        private boolean spawnable(final int x, final int y, final int z)
        {
            return Math.hypot(x - t.x(), z - t.z()) <= t.r() + 0.4 && y > y0 + 2 && c.isAir(x, y, z) && c.isAir(x, y + 1, z) && sturdy(c.get(x, y - 1, z));
        }

        List<Long> dark()
        {
            final List<Long> out = new ArrayList<>();
            for (int i = 0; i < light.length; i++)
            {
                if (light[i] == 0 && spawnable(x(i), y(i), z(i)))
                {
                    out.add(BlockPos.asLong(x(i), y(i), z(i)));
                }
            }
            return out;
        }
    }
}
