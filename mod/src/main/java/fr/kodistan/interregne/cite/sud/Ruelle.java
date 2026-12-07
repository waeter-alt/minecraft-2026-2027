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
 * The narrow gap between two buildings turned into a lane: paved with a gutter, pots and barrels along the walls, a
 * covered gallery bridging the walls on two posts, a lantern under it, a cat. Runs along the plot's depth.
 */
public final class Ruelle implements CiteStructure
{
    public static final String ID = "sud_ruelle";

    @Override
    public boolean needsDoor()
    {
        return false;
    }

    @Override
    public int clearHeight()
    {
        return 12;
    }

    @Override
    public List<Sample> samples()
    {
        return List.of(new Sample("ruelle", 5, 16, 3));
    }

    @Override
    public void build(final Site site)
    {
        lane(site, 0, site.width() - 1, 0);
    }

    /**
     * A lane between two houses: paved with a gutter, flower pots and barrels along the walls, a covered gallery bridging
     * the walls at the height of the first floor on two timber posts that reach the ground, a lantern under it.
     */
    private static void lane(final Site site, final int x0, final int x1, final int idx)
    {
        final Canvas c = site.canvas();
        final long seed = site.seed() + idx * 59L;
        final int zFront = site.depth() - 1;
        final int mid = (x0 + x1) / 2;
        for (int z = 0; z <= zFront; z++)
        {
            final int g = site.ground(mid, z);
            for (int x = x0; x <= x1; x++)
            {
                c.set(x, g, z, x == mid ? st(Blocks.STONE_BRICK_SLAB) : Brush.noise(seed, x, g, z) < 0.5 ? Bati.PAVE_A.get() : Bati.PAVE_B.get());
                c.clear(x, g + 1, z, x, g + 4, z);
            }
        }
        for (int z = 1; z < zFront - 1; z += 3)
        {
            final int g = site.ground(mid, z);
            c.set(x0, g + 1, z, Brush.noise(seed, x0, g, z) < 0.5 ? st(Blocks.BARREL) : Brush.pottedFlower(seed, x0, g, z));
            c.set(x1, g + 1, z + 1, Brush.pottedFlower(seed + 1, x1, g, z + 1));
        }
        final int zg = Math.max(3, zFront / 2 - 1);
        final int y0 = site.ground(mid, zg) + 5;
        for (int z = zg; z <= zg + 1; z++)
        {
            for (int x = x0; x <= x1; x++)
            {
                final boolean post = x == x0 || x == x1;
                c.set(x, y0, z, Palettes.PLANCHER.get());
                c.set(x, y0 + 1, z, post ? Palettes.COLOMBAGE.axis(Direction.Axis.Y) : Palettes.CREPI_CREME.get());
                c.set(x, y0 + 2, z, post ? Palettes.COLOMBAGE.axis(Direction.Axis.Y) : z == zg ? Palettes.VITRE.get() : Palettes.CREPI_CREME.get());
                c.set(x, y0 + 3, z, Palettes.COLOMBAGE.axis(Direction.Axis.X));
            }
            for (final int x : new int[] {x0, x1})
            {
                for (int y = site.ground(x, z) + 1; y < y0; y++)
                {
                    c.set(x, y, z, Palettes.COLOMBAGE.axis(Direction.Axis.Y));
                }
            }
        }
        Brush.roof(c, x0, zg, x1, zg + 1, y0 + 4, RoofKind.PIGNON_Z, 0, 1, Palettes.TUILE_SOMBRE, Palettes.CREPI_CREME);
        c.set(mid, y0 - 1, zg, Bati.lantern(Blocks.LANTERN, true));
        c.set(mid, y0 - 1, zg + 1, Bati.lantern(Blocks.LANTERN, true));
        if (zg + 3 < zFront - 1)
        {
            site.animal(x0, site.ground(x0, zg + 3) + 1, zg + 3, "minecraft:cat", "chat-de-ruelle");
        }
    }
}
