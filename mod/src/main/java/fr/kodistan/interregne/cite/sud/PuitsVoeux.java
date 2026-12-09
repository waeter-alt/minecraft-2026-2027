package fr.kodistan.interregne.cite.sud;

import fr.kodistan.interregne.cite.build.Brush;
import fr.kodistan.interregne.cite.build.Brush.RoofKind;
import fr.kodistan.interregne.cite.build.Canvas;
import fr.kodistan.interregne.cite.build.CiteStructure;
import fr.kodistan.interregne.cite.build.Palettes;
import fr.kodistan.interregne.cite.build.Site;
import net.minecraft.core.Direction;
import net.minecraft.world.level.block.Blocks;

import java.util.List;

import static fr.kodistan.interregne.cite.sud.Bati.st;

/**
 * Another corner that is only pretty: a little wishing well under a red hip roof, a lantern hanging over the water, a
 * gold block shining at the bottom. Flower pots at the corners of its paving.
 * <p>
 * Plot frame: 5 × 5 or more; the well is in the middle.
 */
public final class PuitsVoeux implements CiteStructure
{
    public static final String ID = "sud_puits_voeux";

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
        return List.of(new Sample("puits", 5, 5, 32));
    }

    @Override
    public void build(final Site site)
    {
        final Canvas c = site.canvas();
        final long seed = site.seed();
        final int cx = site.width() / 2;
        final int cz = site.depth() / 2;
        final int g = site.ground(cx, cz);

        for (int x = 0; x < site.width(); x++)
        {
            for (int z = 0; z < site.depth(); z++)
            {
                if (site.inside(x, z))
                {
                    c.set(x, site.ground(x, z), z, Brush.noise(seed, x, g, z) < 0.5 ? Bati.PAVE_A.get() : Bati.PAVE_B.get());
                }
            }
        }
        // Ring of stone round the water, two high with a slab on top
        for (int dx = -1; dx <= 1; dx++)
        {
            for (int dz = -1; dz <= 1; dz++)
            {
                final int x = cx + dx;
                final int z = cz + dz;
                if (dx == 0 && dz == 0)
                {
                    c.set(x, g - 1, z, st(Blocks.GOLD_BLOCK));
                    c.set(x, g, z, st(Blocks.WATER));
                    continue;
                }
                c.set(x, g, z, st(Blocks.STONE_BRICKS));
                c.set(x, g + 1, z, Brush.noise(seed, x, g, z) < 0.3 ? st(Blocks.MOSSY_STONE_BRICKS) : st(Blocks.STONE_BRICKS));
                final boolean corner = dx != 0 && dz != 0;
                c.set(x, g + 2, z, corner ? Bati.log(Blocks.SPRUCE_LOG, Direction.Axis.Y) : Bati.slab(Blocks.STONE_BRICK_SLAB, false));
                if (corner)
                {
                    c.set(x, g + 3, z, Bati.log(Blocks.SPRUCE_LOG, Direction.Axis.Y));
                    c.set(x, g + 4, z, Bati.log(Blocks.SPRUCE_LOG, Direction.Axis.Y));
                }
            }
        }
        // The beam over the water and the lantern on its chain
        for (int dx = -1; dx <= 1; dx++)
        {
            c.set(cx + dx, g + 4, cz, Bati.log(Blocks.STRIPPED_SPRUCE_LOG, Direction.Axis.X));
        }
        c.set(cx, g + 3, cz, Bati.chain());
        c.set(cx, g + 2, cz, Bati.lantern(Blocks.LANTERN, true));
        Brush.roof(c, cx - 1, cz - 1, cx + 1, cz + 1, g + 5, RoofKind.CROUPE, 1, 1, Palettes.TUILE_ROUGE, null);
        // Pots and a bench on the paving
        for (final int[] pot : new int[][] {{0, 0}, {site.width() - 1, 0}, {0, site.depth() - 1}, {site.width() - 1, site.depth() - 1}})
        {
            if (site.inside(pot[0], pot[1]))
            {
                Bati.pot(c, pot[0], site.ground(pot[0], pot[1]) + 1, pot[1], seed);
            }
        }
    }
}
