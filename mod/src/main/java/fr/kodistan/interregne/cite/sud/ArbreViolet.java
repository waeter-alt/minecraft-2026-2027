package fr.kodistan.interregne.cite.sud;

import fr.kodistan.interregne.cite.build.Brush;
import fr.kodistan.interregne.cite.build.Canvas;
import fr.kodistan.interregne.cite.build.CiteStructure;
import fr.kodistan.interregne.cite.build.Site;
import net.minecraft.core.Direction;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.LeavesBlock;
import net.minecraft.world.level.block.state.BlockState;

import java.util.List;

import static fr.kodistan.interregne.cite.sud.Bati.st;

/**
 * A corner that is only pretty (decor, no function): the mage's tree, an old dark-oak with a round crown of flowering
 * azalea, from whose boughs hang chains ending in weeping obsidian and soul lanterns, so that it drips violet light at
 * night. Benches ring its foot, amethyst grows in the moss. Meant to stand beside the mage's tower.
 * <p>
 * Plot frame: any size from 11 × 11; the tree stands in the middle.
 */
public final class ArbreViolet implements CiteStructure
{
    public static final String ID = "sud_arbre_violet";

    private static final BlockState LEAVES  = st(Blocks.FLOWERING_AZALEA_LEAVES).setValue(LeavesBlock.PERSISTENT, true);
    private static final BlockState LEAVES2 = st(Blocks.AZALEA_LEAVES).setValue(LeavesBlock.PERSISTENT, true);

    @Override
    public boolean needsDoor()
    {
        return false;
    }

    @Override
    public int clearHeight()
    {
        return 0;
    }

    @Override
    public List<Sample> samples()
    {
        return List.of(new Sample("arbre", 13, 13, 31));
    }

    @Override
    public void build(final Site site)
    {
        final Canvas c = site.canvas();
        final long seed = site.seed();
        final int w = site.width();
        final int d = site.depth();
        final int cx = w / 2;
        final int cz = d / 2;
        final int g = site.ground(cx, cz);
        final int rx = Math.min(5, (w - 2) / 2);
        final int top = g + 9;

        // The ground under the crown: moss, flowers, amethyst
        for (int x = 0; x < w; x++)
        {
            for (int z = 0; z < d; z++)
            {
                if (!site.inside(x, z))
                {
                    continue;
                }
                final int gy = site.ground(x, z);
                final double dist = Math.hypot(x - cx, z - cz);
                if (dist <= rx + 0.5)
                {
                    c.set(x, gy, z, st(dist < 2.5 ? Blocks.ROOTED_DIRT : Blocks.MOSS_BLOCK));
                    final double n = Brush.noise(seed, x, gy, z);
                    if (dist >= 2.5 && n < 0.2)
                    {
                        c.set(x, gy + 1, z, st(Blocks.MOSS_CARPET));
                    }
                    else if (dist >= 2.5 && n < 0.32)
                    {
                        c.set(x, gy + 1, z, st(Blocks.ALLIUM));
                    }
                    else if (dist >= 3.5 && n < 0.38)
                    {
                        c.set(x, gy + 1, z, st(Blocks.AMETHYST_CLUSTER).setValue(net.minecraft.world.level.block.AmethystClusterBlock.FACING, Direction.UP));
                    }
                }
                else if (Brush.noise(seed + 2, x, gy, z) < 0.3)
                {
                    Bati.flowerPatch(c, x, gy, z, seed);
                }
            }
        }

        // The trunk: a thick dark-oak, flaring at the roots, with four boughs
        for (int y = 1; y <= 9; y++)
        {
            for (int dx = 0; dx <= 1; dx++)
            {
                for (int dz = 0; dz <= 1; dz++)
                {
                    c.set(cx + dx, g + y, cz + dz, Bati.log(Blocks.DARK_OAK_LOG, Direction.Axis.Y));
                }
            }
        }
        for (final int[] r : new int[][] {{-1, 0}, {2, 0}, {-1, 1}, {2, 1}, {0, -1}, {1, -1}, {0, 2}, {1, 2}})
        {
            c.set(cx + r[0], g + 1, cz + r[1], Bati.log(Blocks.DARK_OAK_LOG, r[0] == -1 || r[0] == 2 ? Direction.Axis.X : Direction.Axis.Z));
            if (Brush.noise(seed, r[0], 0, r[1]) < 0.5)
            {
                c.set(cx + r[0] * 2 - (r[0] == 2 ? 2 : 0), g + 1, cz + r[1] * 2 - (r[1] == 2 ? 2 : 0), st(Blocks.AIR));
            }
        }
        final int[][] boughs = {{-1, 0}, {1, 0}, {0, -1}, {0, 1}};
        for (final int[] b : boughs)
        {
            for (int k = 1; k <= 3; k++)
            {
                final int bx = cx + (b[0] > 0 ? 1 : 0) + b[0] * k;
                final int bz = cz + (b[1] > 0 ? 1 : 0) + b[1] * k;
                c.set(bx, g + 7 + k / 2, bz, Bati.log(Blocks.DARK_OAK_LOG, b[0] != 0 ? Direction.Axis.X : Direction.Axis.Z));
            }
        }

        // The crown: a flattened sphere of flowering azalea, a little ragged
        final double cxm = cx + 0.5;
        final double czm = cz + 0.5;
        for (int x = 0; x < w; x++)
        {
            for (int z = 0; z < d; z++)
            {
                for (int y = top - 3; y <= top + 3; y++)
                {
                    final double dx = (x - cxm) / (rx + 0.3);
                    final double dz = (z - czm) / (rx + 0.3);
                    final double dy = (y - top) / 3.4;
                    if (dx * dx + dz * dz + dy * dy <= 1.0 && site.inside(x, z) && Brush.noise(seed + 5, x, y, z) > 0.08)
                    {
                        c.setIfAir(x, y, z, Brush.noise(seed + 6, x, y, z) < 0.35 ? LEAVES2 : LEAVES);
                    }
                }
            }
        }
        // Chains of weeping obsidian and soul lanterns hanging from the underside of the crown
        int n = 0;
        for (int x = 0; x < w; x++)
        {
            for (int z = 0; z < d; z++)
            {
                if (Math.hypot(x - cxm, z - czm) < 1.6 || Brush.noise(seed + 9, x, 0, z) > 0.2)
                {
                    continue;
                }
                int y = top - 3;
                while (y <= top + 3 && c.isAir(x, y, z))
                {
                    y++;
                }
                if (y > top + 3 || c.isAir(x, y, z))
                {
                    continue;
                }
                final int len = 2 + (int) (Brush.noise(seed + 3, x, 1, z) * 4);
                for (int k = 1; k <= len; k++)
                {
                    c.set(x, y - k, z, Bati.chain());
                }
                c.set(x, y - len - 1, z, n++ % 3 == 0 ? Bati.lantern(Blocks.SOUL_LANTERN, true) : st(Blocks.CRYING_OBSIDIAN));
            }
        }
        // Benches at the foot, round the trunk
        for (final Direction dir : Direction.Plane.HORIZONTAL)
        {
            final int bx = cx + (dir.getStepX() > 0 ? 1 : 0) + dir.getStepX() * 3;
            final int bz = cz + (dir.getStepZ() > 0 ? 1 : 0) + dir.getStepZ() * 3;
            c.set(bx, site.ground(bx, bz) + 1, bz, Bati.BANC.stairs(dir.getOpposite(), false));
        }
        for (final int[] l : new int[][] {{cx - 4, cz - 4}, {cx + 5, cz + 5}})
        {
            if (l[0] >= 0 && l[1] >= 0 && l[0] < w && l[1] < d)
            {
                Bati.streetLamp(c, l[0], site.ground(l[0], l[1]) + 1, l[1]);
            }
        }
    }
}
