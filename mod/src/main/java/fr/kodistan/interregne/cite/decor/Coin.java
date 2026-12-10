package fr.kodistan.interregne.cite.decor;

import fr.kodistan.interregne.cite.build.Brush;
import fr.kodistan.interregne.cite.build.Canvas;
import fr.kodistan.interregne.cite.build.CiteStructure;
import fr.kodistan.interregne.cite.build.Palettes;
import fr.kodistan.interregne.cite.build.Site;
import net.minecraft.core.Direction;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;

/**
 * A decorative corner of the city: a square plot levelled by the plan (kind "parcelle"), odd in size, drawn around its
 * centre block, facing south. It has no function: it is there to be pretty, to rest in, to look at. The plot is lawn
 * before the corner draws on it; nothing may leave the plot, and nothing stands where a path of the logical plan comes in.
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
        final int w = site.width();
        final int g = site.ground(w / 2, site.depth() / 2);
        // The footpath that ends at the plot reaches over its edge: that edge stays open, nothing stands on it
        final Canvas c = MaskedCanvas.of(site, g);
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
        if (lush())
        {
            dress(site, c, g, w / 2, site.seed());
        }
    }

    /**
     * True for the corners whose lawn is dressed after they are drawn: flower masses, a hedge along the three closed sides (open in the middle for a path),
     * lamp posts at the corners and a flowering arch over the way in. A plain lawn round a small work reads as a gap.
     */
    protected boolean lush()
    {
        return false;
    }

    private static final BlockState[] MASSES = {Blocks.POPPY.defaultBlockState(), Blocks.DANDELION.defaultBlockState(), Blocks.OXEYE_DAISY.defaultBlockState(),
      Blocks.CORNFLOWER.defaultBlockState(), Blocks.ALLIUM.defaultBlockState(), Blocks.AZURE_BLUET.defaultBlockState(), Blocks.RED_TULIP.defaultBlockState(),
      Blocks.PINK_TULIP.defaultBlockState(), Blocks.ORANGE_TULIP.defaultBlockState(), Blocks.FLOWERING_AZALEA.defaultBlockState()};

    private void dress(final Site site, final Canvas c, final int g, final int m, final long seed)
    {
        final int w = site.width();
        // Masses: each 3 x 3 patch of lawn has its own flower, dense in a third of the patches, so the colour comes in blocks
        for (int x = 1; x < w - 1; x++)
        {
            for (int z = 1; z < w - 1; z++)
            {
                if (!site.inside(x, z) || !c.get(x, g, z).is(Blocks.GRASS_BLOCK) || !c.isAir(x, g + 1, z))
                {
                    continue;
                }
                final int px = Math.floorDiv(x, 3);
                final int pz = Math.floorDiv(z, 3);
                final boolean patch = Brush.noise(seed + 5, px, g, pz) < 0.38;
                if (patch ? Brush.noise(seed + 9, x, g, z) < 0.8 : Brush.noise(seed + 11, x, g, z) < 0.06)
                {
                    c.set(x, g + 1, z, MASSES[(int) (Brush.noise(seed + 3, px, g, pz) * MASSES.length)]);
                }
            }
        }
        // A low hedge along the closed sides, a flowering bush every fourth block
        for (int i = 0; i < w; i++)
        {
            for (final int[] e : new int[][] {{i, 0}, {0, i}, {w - 1, i}})
            {
                if (Math.abs(i - m) > 1 && site.inside(e[0], e[1]) && c.isAir(e[0], g + 1, e[1]))
                {
                    c.set(e[0], g + 1, e[1], i % 4 == 2 ? Mats.FEUILLES_AZALEE.get() : Mats.HAIE.get());
                }
            }
        }
        // Lamp posts at the four corners
        for (final int[] p : new int[][] {{1, 1}, {w - 2, 1}, {1, w - 2}, {w - 2, w - 2}})
        {
            if (c.isAir(p[0], g + 1, p[1]))
            {
                c.set(p[0], g, p[1], Palettes.PIERRE_CHAINE.get());
                for (int y = g + 1; y <= g + 3; y++)
                {
                    c.set(p[0], y, p[1], Palettes.RAMBARDE.get());
                }
                c.set(p[0], g + 4, p[1], s(Blocks.LANTERN));
            }
        }
        // The flowering arch over the way in, on the south side, with a lantern hanging from it
        for (final int side : new int[] {m - 2, m + 2})
        {
            for (int y = g + 1; y <= g + 3; y++)
            {
                if (c.isAir(side, y, w - 2))
                {
                    c.set(side, y, w - 2, Palettes.RAMBARDE.get());
                }
            }
        }
        for (int x = m - 2; x <= m + 2; x++)
        {
            if (c.isAir(x, g + 4, w - 2))
            {
                c.set(x, g + 4, w - 2, Mats.FEUILLES_AZALEE.get());
            }
        }
        if (c.isAir(m, g + 3, w - 2))
        {
            c.set(m, g + 3, w - 2, s(Blocks.LANTERN).setValue(net.minecraft.world.level.block.LanternBlock.HANGING, true));
        }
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
