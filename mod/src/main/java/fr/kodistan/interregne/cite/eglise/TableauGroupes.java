package fr.kodistan.interregne.cite.eglise;

import fr.kodistan.interregne.cite.build.Brush;
import fr.kodistan.interregne.cite.build.Canvas;
import fr.kodistan.interregne.cite.build.CiteStructure;
import fr.kodistan.interregne.cite.build.Palettes;
import fr.kodistan.interregne.cite.build.Site;
import net.minecraft.core.Direction;
import net.minecraft.world.level.block.Blocks;

import java.util.List;
import java.util.Random;

/**
 * The group board (n° 16): a small roofed pavilion of timber against a plank wall, six panels in a row at reading
 * height, a lantern under each end of the roof, flowers and a barrel. Each panel is the same working block: a click
 * opens the announcements.
 */
public final class TableauGroupes implements CiteStructure
{
    @Override
    public void build(final Site site)
    {
        final Canvas c = site.canvas();
        final int w = site.width();
        final int d = site.depth();
        final Random random = site.random();
        final int g = site.y();
        final int back = 0;
        final int front = d - 1;

        // Paved floor under the whole pavilion, whatever the terrain did there
        for (int x = 0; x < w; x++)
        {
            for (int z = 0; z < d; z++)
            {
                c.set(x, site.ground(x, z), z, random.nextInt(4) == 0 ? Palettes.PIERRE_USEE.get() : Palettes.PAVE.get());
            }
        }

        // Plank wall at the back with a log at each end
        Brush.wall(c, 0, back, w - 1, back, g + 1, g + 4, Palettes.PLANCHER.get());
        for (final int x : new int[] {0, w - 1})
        {
            Brush.wall(c, x, back, x, back, g + 1, g + 5, Palettes.COLOMBAGE.axis(Direction.Axis.Y));
            Brush.wall(c, x, front, x, front, g + 1, g + 4, Palettes.COLOMBAGE.axis(Direction.Axis.Y));
        }
        // A rail along the wall's top
        Brush.wall(c, 1, back, w - 2, back, g + 4, g + 4, Palettes.COLOMBAGE.axis(Direction.Axis.X));

        // The panels, two high, centred
        final int boards = 6;
        final int x0 = (w - boards) / 2;
        for (int i = 0; i < boards; i++)
        {
            for (int row = 0; row < 2; row++)
            {
                c.set(x0 + i, g + 2 + row, back + 1, EgliseMats.TABLEAU.facing(Direction.SOUTH));
            }
        }
        // A bench-high ledge under them
        for (int i = 0; i < boards; i++)
        {
            c.set(x0 + i, g + 1, back + 1, Palettes.PLANCHER.get());
        }

        // Roof: one ridge along the back, two slopes
        Brush.roof(c, 0, back, w - 1, front, g + 5, Brush.RoofKind.PIGNON_X, 0, 1, Palettes.TUILE_ROUGE, Palettes.PLANCHER);

        // Lanterns under the eaves, a barrel and flower boxes at both ends
        for (final int x : new int[] {1, w - 2})
        {
            Brush.hangingLantern(c, x, g + 4, back + 1);
            c.set(x, g + 1, back + 1, Palettes.JARDINIERE.facing(Direction.SOUTH));
        }
        c.set(2, g + 1, front, Blocks.BARREL.defaultBlockState().setValue(net.minecraft.world.level.block.BarrelBlock.FACING, Direction.UP));
        c.set(w - 3, g + 1, front, Brush.pottedFlower(site.seed(), w - 3, g + 1, front));
        c.set(w - 3, g, front, Palettes.PIERRE.get());
    }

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
        return List.of(new Sample("seul", 10, 3, 1));
    }
}
