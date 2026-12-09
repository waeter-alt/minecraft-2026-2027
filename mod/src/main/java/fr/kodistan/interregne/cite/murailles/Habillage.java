package fr.kodistan.interregne.cite.murailles;

import fr.kodistan.interregne.cite.build.Brush;
import fr.kodistan.interregne.cite.build.Canvas;
import fr.kodistan.interregne.cite.murailles.Rempart.Cote;
import net.minecraft.core.Direction;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.LanternBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.minecraft.world.level.block.state.properties.SlabType;

import java.util.List;
import java.util.function.BiPredicate;

/**
 * What hangs on the two faces of an inner wall (the V walls and the palace walls), so that a long stretch of masonry is
 * never a bare grey page: bay by bay, a curtain of ivy, a banner between two lanterns, or a stone ledge with its flowers
 * and the vines that trail under it. Everything is attached to the wall's own blocks (the check for floating blocks
 * relies on that) and keeps away from the stairs inside the thickness, the passages and the towers.
 */
final class Habillage
{
    /** A bay of the wall: the dressing repeats, in a different order on each face. */
    private static final int BAY = 24;

    private Habillage()
    {
    }

    static void dress(final Canvas c, final Rempart r, final Cote w, final BiPredicate<Integer, Integer> keep)
    {
        final List<Escaliers.Run> runs = Escaliers.runs(r, w);
        final long seed = 6151L * (w.index + 5);
        final double half = w.thickness / 2.0;
        final double[] a = w.seg.a;
        final double[] b = w.seg.b;
        final int reach = (int) Math.ceil(half + 2);
        final int x0 = (int) Math.floor(Math.min(a[0], b[0])) - reach;
        final int x1 = (int) Math.ceil(Math.max(a[0], b[0])) + reach;
        final int z0 = (int) Math.floor(Math.min(a[1], b[1])) - reach;
        final int z1 = (int) Math.ceil(Math.max(a[1], b[1])) + reach;
        for (int x = x0; x <= x1; x++)
        {
            for (int z = z0; z <= z1; z++)
            {
                final double sd = w.s(x + 0.5, z + 0.5);
                if (sd < 0 || sd > w.seg.length)
                {
                    continue;
                }
                final int k = (int) Math.floor(w.d(x + 0.5, z + 0.5) + half);
                // An outer wall faces the countryside with its own hoardings and machicolations: only its city face is dressed here
                if (w.outer ? k != -1 : k != -1 && k != w.thickness)
                {
                    continue;
                }
                final int i = (int) Math.floor(sd);
                final int side = k < 0 ? -1 : 1;
                final int bay = Math.floorDiv(i, BAY);
                final int cell = Math.floorMod(i, BAY);
                if (cell < 3 || cell > BAY - 4 || near(runs, i) || w.opening(i) != null || nearOpening(w, i) || r.roundAt(x, z, 2.0) != null
                      || (keep != null && !keep.test(x, z)))
                {
                    continue;
                }
                final int g = r.ground.applyAsInt(x, z);
                final int walk = w.walkAt(i);
                final Direction toWall = wallSide(c, x, z, g + 4);
                if (toWall == null || walk - g < 10)
                {
                    continue;
                }
                // Every bay has a base (ledge of flowers, curtain of ivy or a low climber) and the same accents: a banner at each end, a lantern in the middle
                final double pick = Brush.noise(seed + side, bay, 3, 5);
                if (pick < 0.4)
                {
                    ledge(c, x, z, g, walk, toWall, seed, i, cell);
                }
                else if (pick < 0.8)
                {
                    ivy(c, x, z, g, walk, toWall, seed, i);
                }
                else if (cell > 5 && cell < 18)
                {
                    ivyFrom(c, x, z, g + 9, g + 3, toWall);
                }
                accent(c, x, z, walk, toWall, cell);
            }
        }
    }

    private static boolean near(final List<Escaliers.Run> runs, final int s)
    {
        for (int d = -4; d <= 4; d++)
        {
            if (Escaliers.at(runs, s + d) != null)
            {
                return true;
            }
        }
        return false;
    }

    private static boolean nearOpening(final Cote w, final int s)
    {
        return w.opening(s - 8) != null || w.opening(s + 8) != null;
    }

    /** The side of this air column on which the wall stands at height y, or null when it touches none. */
    private static Direction wallSide(final Canvas c, final int x, final int z, final int y)
    {
        for (final Direction d : Direction.Plane.HORIZONTAL)
        {
            final BlockState s = c.get(x + d.getStepX(), y, z + d.getStepZ());
            if (!s.isAir() && s.getBlock() != Blocks.VINE)
            {
                return d;
            }
        }
        return null;
    }

    private static void ivyFrom(final Canvas c, final int x, final int z, final int from, final int to, final Direction toWall)
    {
        for (int y = from; y >= to; y--)
        {
            if (c.isAir(x, y, z) && !c.isAir(x + toWall.getStepX(), y, z + toWall.getStepZ()))
            {
                c.set(x, y, z, Pierre.vine(toWall));
            }
        }
    }

    /** A curtain of ivy hung from under the parapet, in strands of different lengths. */
    private static void ivy(final Canvas c, final int x, final int z, final int g, final int walk, final Direction toWall, final long seed, final int s)
    {
        final double strand = Brush.noise(seed + 17, s, 0, 2);
        if (strand < 0.3)
        {
            return;
        }
        final int len = 4 + (int) (strand * 9);
        ivyFrom(c, x, z, walk - 3, Math.max(g + 3, walk - 3 - len), toWall);
    }

    /** A banner at each end of the bay and a lantern on a bracket in the middle. */
    private static void accent(final Canvas c, final int x, final int z, final int walk, final Direction toWall, final int cell)
    {
        final Direction away = toWall.getOpposite();
        if (cell == 6 || cell == 18)
        {
            for (final int y : new int[] {walk - 4, walk - 5, walk - 6})
            {
                if (c.isAir(x, y, z))
                {
                    c.set(x, y, z, Pierre.BANNIERE.facing(away));
                }
            }
        }
        else if (cell == 12)
        {
            final int y = walk - 4;
            if (c.isAir(x, y, z) && c.isAir(x, y - 1, z))
            {
                c.set(x, y, z, Blocks.STONE_BRICK_SLAB.defaultBlockState().setValue(BlockStateProperties.SLAB_TYPE, SlabType.TOP));
                c.set(x, y - 1, z, Blocks.LANTERN.defaultBlockState().setValue(LanternBlock.HANGING, true));
            }
        }
    }

    /** A stone ledge along the face, flowering azaleas on it, and ivy trailing under it. */
    private static void ledge(final Canvas c, final int x, final int z, final int g, final int walk, final Direction toWall, final long seed, final int s, final int cell)
    {
        if (cell < 4 || cell > 19)
        {
            return;
        }
        final int y = Math.min(g + 5, walk - 8);
        if (!c.isAir(x, y, z) || !c.isAir(x, y + 1, z))
        {
            return;
        }
        c.set(x, y, z, Blocks.STONE_BRICK_SLAB.defaultBlockState().setValue(BlockStateProperties.SLAB_TYPE, SlabType.BOTTOM));
        final double n = Brush.noise(seed + 3, s, y, 1);
        c.set(x, y + 1, z, cell % 3 == 0 ? Blocks.FLOWERING_AZALEA.defaultBlockState() : n < 0.5 ? Brush.pottedFlower(seed, x, y + 1, z) : Blocks.AZALEA.defaultBlockState());
        if (cell % 2 == 1)
        {
            ivyFrom(c, x, z, y - 1, Math.max(g + 3, y - 4 - (int) (n * 6)), toWall);
        }
    }
}
