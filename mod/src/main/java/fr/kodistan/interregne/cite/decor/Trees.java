package fr.kodistan.interregne.cite.decor;

import fr.kodistan.interregne.cite.build.Brush;
import fr.kodistan.interregne.cite.build.Canvas;
import fr.kodistan.interregne.cite.build.Mat;
import net.minecraft.core.Direction;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.ChainBlock;
import net.minecraft.world.level.block.LanternBlock;
import net.minecraft.world.level.block.LeavesBlock;
import net.minecraft.world.level.block.state.BlockState;

import java.util.ArrayDeque;
import java.util.HashSet;
import java.util.Random;
import java.util.Set;

/**
 * The trees of the city, grown block by block (vanilla trees would need the world's growth rules): every leaf persists,
 * the trunk always touches the ground block {@code g} it stands on (g is the top solid block, the trunk starts at g + 1).
 */
public final class Trees
{
    private Trees()
    {
    }

    private static void leaf(final Canvas c, final int x, final int y, final int z, final Mat leaves)
    {
        if (c.isAir(x, y, z))
        {
            c.set(x, y, z, leaves.get());
        }
    }

    private static void ball(final Canvas c, final int cx, final int cy, final int cz, final double rx, final double ry, final Mat leaves, final long seed, final double hole)
    {
        for (int dx = (int) -Math.ceil(rx); dx <= Math.ceil(rx); dx++)
        {
            for (int dy = (int) -Math.ceil(ry); dy <= Math.ceil(ry); dy++)
            {
                for (int dz = (int) -Math.ceil(rx); dz <= Math.ceil(rx); dz++)
                {
                    final double d = (dx * dx + dz * dz) / (rx * rx) + (dy * dy) / (ry * ry);
                    if (d <= 1 && Brush.noise(seed, cx + dx, cy + dy, cz + dz) >= hole * d)
                    {
                        leaf(c, cx + dx, cy + dy, cz + dz, leaves);
                    }
                }
            }
        }
    }

    /**
     * Removes the leaves that, through holes in the crown, no longer touch the trunk (a tree must not leave floating
     * leaves): what is not reached from the foot of the trunk by blocks side by side goes.
     */
    private static void prune(final Canvas c, final int x, final int y0, final int z, final int rad, final int height)
    {
        final Set<Long> seen = new HashSet<>();
        final ArrayDeque<int[]> queue = new ArrayDeque<>();
        queue.add(new int[] {x, y0, z});
        seen.add(key(x, y0, z));
        while (!queue.isEmpty())
        {
            final int[] p = queue.poll();
            for (final Direction d : Direction.values())
            {
                final int nx = p[0] + d.getStepX();
                final int ny = p[1] + d.getStepY();
                final int nz = p[2] + d.getStepZ();
                if (Math.abs(nx - x) > rad || Math.abs(nz - z) > rad || ny < y0 || ny > y0 + height || c.isAir(nx, ny, nz) || !seen.add(key(nx, ny, nz)))
                {
                    continue;
                }
                queue.add(new int[] {nx, ny, nz});
            }
        }
        for (int dx = -rad; dx <= rad; dx++)
        {
            for (int dz = -rad; dz <= rad; dz++)
            {
                for (int y = y0; y <= y0 + height; y++)
                {
                    if (c.get(x + dx, y, z + dz).getBlock() instanceof LeavesBlock && !seen.contains(key(x + dx, y, z + dz)))
                    {
                        c.set(x + dx, y, z + dz, Blocks.AIR.defaultBlockState());
                    }
                }
            }
        }
    }

    private static long key(final int x, final int y, final int z)
    {
        return ((long) x & 0x3FFFFFF) << 38 | ((long) z & 0x3FFFFFF) << 12 | (y & 0xFFF);
    }

    /**
     * A tall slim tree for the avenues and canal banks (6 to 9 blocks of trunk, a column of leaves).
     */
    public static void poplar(final Canvas c, final int x, final int g, final int z, final long seed)
    {
        final int trunk = 6 + (int) (Brush.noise(seed, x, g, z) * 4);
        for (int y = g + 1; y <= g + trunk; y++)
        {
            c.set(x, y, z, Blocks.BIRCH_LOG.defaultBlockState());
        }
        ball(c, x, g + trunk + 1, z, 2.2, 3.0, Mats.FEUILLES_BOULEAU, seed, 0.25);
        ball(c, x, g + trunk - 2, z, 2.6, 2.6, Mats.FEUILLES_BOULEAU, seed + 1, 0.35);
        c.set(x, g + trunk + 1, z, Blocks.BIRCH_LOG.defaultBlockState());
        prune(c, x, g + 1, z, 5, trunk + 6);
    }

    /**
     * A round-crowned tree (plane, lime, small oak).
     */
    public static void round(final Canvas c, final int x, final int g, final int z, final long seed, final int trunk, final double radius, final Mat leaves,
      final BlockState log)
    {
        for (int y = g + 1; y <= g + trunk; y++)
        {
            c.set(x, y, z, log);
        }
        ball(c, x, g + trunk + 1, z, radius, radius * 0.85, leaves, seed, 0.3);
        ball(c, x + 1, g + trunk, z - 1, radius * 0.6, radius * 0.5, leaves, seed + 7, 0.3);
        c.set(x, g + trunk + 1, z, log);
        prune(c, x, g + 1, z, (int) Math.ceil(radius) + 2, trunk + (int) Math.ceil(radius) + 3);
    }

    /**
     * A weeping willow: a wide low crown and strands of leaves down to the water.
     */
    public static void willow(final Canvas c, final int x, final int g, final int z, final long seed)
    {
        final int trunk = 5;
        for (int y = g + 1; y <= g + trunk; y++)
        {
            c.set(x, y, z, Blocks.OAK_LOG.defaultBlockState());
        }
        c.set(x + 1, g + trunk, z, Blocks.OAK_LOG.defaultBlockState());
        ball(c, x, g + trunk + 1, z, 4.2, 2.2, Mats.FEUILLES_SAULE, seed, 0.2);
        for (int dx = -5; dx <= 5; dx++)
        {
            for (int dz = -5; dz <= 5; dz++)
            {
                final double d = Math.hypot(dx, dz);
                if (d >= 2.8 && d <= 4.6 && Brush.noise(seed + 3, x + dx, g, z + dz) < 0.7)
                {
                    final int len = 2 + (int) (Brush.noise(seed + 5, x + dx, g, z + dz) * 4);
                    for (int k = 0; k < len; k++)
                    {
                        leaf(c, x + dx, g + trunk - k, z + dz, Mats.FEUILLES_SAULE);
                    }
                }
            }
        }
        prune(c, x, g + 1, z, 7, trunk + 6);
    }

    /**
     * A flowering tree for the orchard: white or pink blossom.
     */
    public static void blossom(final Canvas c, final int x, final int g, final int z, final long seed)
    {
        final boolean pink = Brush.noise(seed, x, g, z) < 0.55;
        round(c, x, g, z, seed, 3, 2.7, pink ? Mats.FEUILLES_CERISIER : Mats.FEUILLES_AZALEE, pink ? Blocks.CHERRY_LOG.defaultBlockState() : Blocks.OAK_LOG.defaultBlockState());
    }

    /**
     * The great tree of the town: a trunk three blocks thick at its foot, a broad crown of 7 blocks of radius, and lanterns
     * hanging under the branches on chains. The crown leans {@code lean} blocks along x off the trunk: the tree at the foot of
     * the great stair leans away from it, so that its crown does not hang over the stair's gate (plan logique §4, line 02).
     * Returns the Y of the top of the crown.
     */
    public static int lanternTree(final Canvas c, final int x, final int g, final int z, final long seed, final int lean)
    {
        final BlockState log = Blocks.OAK_LOG.defaultBlockState();
        for (int y = g + 1; y <= g + 4; y++)
        {
            for (int dx = -1; dx <= 1; dx++)
            {
                for (int dz = -1; dz <= 1; dz++)
                {
                    if (y <= g + 2 || Math.abs(dx) + Math.abs(dz) <= 1)
                    {
                        c.set(x + dx, y, z + dz, log);
                    }
                }
            }
        }
        for (int y = g + 5; y <= g + 10; y++)
        {
            c.set(x, y, z, log);
            if (y <= g + 8)
            {
                c.set(x + 1, y, z, log);
            }
        }
        // Roots
        for (final Direction d : Direction.Plane.HORIZONTAL)
        {
            c.set(x + 2 * d.getStepX(), g + 1, z + 2 * d.getStepZ(), log);
        }
        // Branches
        final Random r = new Random(seed);
        for (final Direction d : Direction.Plane.HORIZONTAL)
        {
            final int reach = Math.max(2, 4 + lean * d.getStepX());
            for (int k = 1; k <= reach; k++)
            {
                c.set(x + k * d.getStepX(), g + 9 + Math.min(k, 4) / 2, z + k * d.getStepZ(), log);
            }
        }
        final int cy = g + 13;
        final int cx = x + lean;
        ball(c, cx, cy, z, 6.4, 4.6, Mats.FEUILLES_CHENE, seed, 0.28);
        ball(c, cx + 3, cy - 2, z + 2, 3.0, 2.6, Mats.FEUILLES_CHENE, seed + 1, 0.3);
        ball(c, cx - 3, cy - 2, z - 2, 3.0, 2.6, Mats.FEUILLES_CHENE, seed + 2, 0.3);
        prune(c, x, g + 1, z, 12, 24);
        // Lanterns on chains under the crown
        for (int i = 0; i < 26; i++)
        {
            final double a = r.nextDouble() * Math.PI * 2;
            final double rad = 1.5 + r.nextDouble() * 5.5;
            final int lx = cx + (int) Math.round(Math.cos(a) * rad);
            final int lz = z + (int) Math.round(Math.sin(a) * rad);
            int top = Integer.MIN_VALUE;
            for (int y = cy; y >= g + 9; y--)
            {
                if (!c.isAir(lx, y, lz))
                {
                    top = y;
                    break;
                }
            }
            if (top == Integer.MIN_VALUE || top <= g + 10 || !c.isAir(lx, top - 1, lz))
            {
                continue;
            }
            final int len = 1 + r.nextInt(3);
            for (int k = 1; k <= len; k++)
            {
                if (!c.isAir(lx, top - k - 1, lz))
                {
                    break;
                }
                c.set(lx, top - k, lz, Blocks.CHAIN.defaultBlockState().setValue(ChainBlock.AXIS, Direction.Axis.Y));
                if (k == len)
                {
                    c.set(lx, top - k - 1, lz, Blocks.LANTERN.defaultBlockState().setValue(LanternBlock.HANGING, true));
                }
            }
        }
        for (int i = 0; i < 8; i++)
        {
            final int lx = cx + r.nextInt(9) - 4;
            final int lz = z + r.nextInt(9) - 4;
            final int ly = cy - 2 + r.nextInt(4);
            if (!c.isAir(lx, ly, lz) && c.get(lx, ly, lz).is(Blocks.OAK_LEAVES))
            {
                c.set(lx, ly, lz, Blocks.SHROOMLIGHT.defaultBlockState());
            }
        }
        return cy + 5;
    }
}
