package fr.kodistan.interregne.cite.decor;

import fr.kodistan.interregne.cite.build.Brush;
import fr.kodistan.interregne.cite.build.Canvas;
import fr.kodistan.interregne.cite.build.CiteStructure;
import fr.kodistan.interregne.cite.build.Site;
import net.minecraft.core.Direction;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;

/**
 * A decorative corner of the city: a square plot levelled by the plan (kind "parcelle"), odd in size, drawn around its
 * centre block, facing south. It has no function: it is there to be pretty, to rest in, to look at. The plot is lawn
 * before the corner draws on it; nothing may leave the plot.
 */
public abstract class Coin implements CiteStructure
{
    @Override
    public final boolean needsDoor()
    {
        return false;
    }

    @Override
    public final int clearHeight()
    {
        return 0;
    }

    @Override
    public final void build(final Site site)
    {
        final Canvas c = site.canvas();
        final int w = site.width();
        final int g = site.ground(w / 2, site.depth() / 2);
        for (int x = 0; x < w; x++)
        {
            for (int z = 0; z < site.depth(); z++)
            {
                if (site.inside(x, z))
                {
                    c.set(x, g, z, Blocks.GRASS_BLOCK.defaultBlockState());
                }
            }
        }
        draw(site, c, g, w / 2, site.seed());
    }

    /**
     * Draws the corner: {@code g} is the ground block's Y (things stand on g + 1), {@code m} the centre block (x = z = m).
     */
    protected abstract void draw(Site site, Canvas c, int g, int m, long seed);

    protected static double dist(final int x, final int z, final int m)
    {
        return Math.hypot(x - m, z - m);
    }

    /**
     * The side a point at (x, z) is on, seen from the centre m: the direction it faces to look back at the centre.
     */
    protected static Direction toward(final int x, final int z, final int m)
    {
        final int dx = x - m;
        final int dz = z - m;
        return Math.abs(dx) >= Math.abs(dz) ? (dx > 0 ? Direction.WEST : Direction.EAST) : (dz > 0 ? Direction.NORTH : Direction.SOUTH);
    }

    protected static BlockState s(final net.minecraft.world.level.block.Block b)
    {
        return b.defaultBlockState();
    }

    /**
     * A flower on the lawn here, one time in {@code oneIn}.
     */
    protected static void flower(final Canvas c, final int x, final int g, final int z, final long seed, final int oneIn)
    {
        if (Brush.noise(seed + 11, x, g, z) * oneIn < 1 && c.isAir(x, g + 1, z))
        {
            c.set(x, g + 1, z, Brush.flower(seed, x, g + 1, z));
        }
    }
}
