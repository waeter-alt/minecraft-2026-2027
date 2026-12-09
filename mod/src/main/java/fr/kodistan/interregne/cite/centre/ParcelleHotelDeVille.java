package fr.kodistan.interregne.cite.centre;

import fr.kodistan.interregne.cite.build.Brush;
import fr.kodistan.interregne.cite.build.Canvas;
import fr.kodistan.interregne.cite.build.CiteStructure;
import fr.kodistan.interregne.cite.build.Palettes;
import fr.kodistan.interregne.cite.build.Site;
import net.minecraft.core.Direction;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.SlabBlock;
import net.minecraft.world.level.block.state.properties.SlabType;

import java.util.ArrayList;
import java.util.List;

/**
 * The town hall plot (n° 7): left empty and flat for the colony building (the player puts the MineColonies hut here), with
 * only a careful border: a low stone curb, a hedge and a flowerbed inside it, stone posts with a lantern at the corners and
 * every ten blocks, and an opening with two banners on the side that faces the street. Not one block inside the border.
 */
public final class ParcelleHotelDeVille implements CiteStructure
{
    public static final String ID = "parcelle_hotel_de_ville";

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
        return List.of(new Sample("34x41", 34, 41, 51), new Sample("20x20", 20, 20, 52));
    }

    @Override
    public void build(final Site site)
    {
        final Canvas c = site.canvas();
        final int w = site.width();
        final int d = site.depth();
        final long seed = site.seed();
        final int gate = w / 2;
        for (int x = 0; x < w; x++)
        {
            for (int z = 0; z < d; z++)
            {
                final int e = Math.min(Math.min(x, w - 1 - x), Math.min(z, d - 1 - z));
                if (e > 2)
                {
                    continue;
                }
                final int g = site.ground(x, z);
                final boolean opening = z >= d - 3 && Math.abs(x - gate + 0.5) < 3;
                if (opening)
                {
                    c.set(x, g, z, (x + z) % 2 == 0 ? Detail.PAVE_PLACE.get() : Palettes.PAVE.get());
                    continue;
                }
                switch (e)
                {
                    case 0 -> {
                        c.set(x, g, z, Blocks.STONE_BRICKS.defaultBlockState());
                        c.set(x, g + 1, z, Blocks.STONE_BRICK_SLAB.defaultBlockState().setValue(SlabBlock.TYPE, SlabType.BOTTOM));
                    }
                    case 1 -> {
                        c.set(x, g, z, Blocks.GRASS_BLOCK.defaultBlockState());
                        c.set(x, g + 1, z, Palettes.HAIE.get());
                        if (Brush.noise(seed, x, g, z) < 0.5)
                        {
                            c.set(x, g + 2, z, Brush.flower(seed, x, g, z));
                        }
                    }
                    default -> {
                        c.set(x, g, z, Blocks.GRASS_BLOCK.defaultBlockState());
                        if (Brush.noise(seed + 3, x, g, z) < 0.55)
                        {
                            c.set(x, g + 1, z, Brush.flower(seed + 3, x, g, z));
                        }
                    }
                }
            }
        }
        for (final int[] post : posts(w, d, gate))
        {
            final int g = site.ground(post[0], post[1]);
            for (int y = 1; y <= 3; y++)
            {
                c.set(post[0], g + y, post[1], y == 1 ? Blocks.STONE_BRICKS.defaultBlockState() : Blocks.STONE_BRICK_WALL.defaultBlockState());
            }
            Detail.lampadaire(c, post[0], g + 4, post[1]);
        }
        // The two banners of the opening, on tall posts
        for (final int bx : new int[] {gate - 3, gate + 2})
        {
            final int g = site.ground(bx, d - 1);
            for (int y = 1; y <= 5; y++)
            {
                c.set(bx, g + y, d - 1, y == 1 ? Blocks.STONE_BRICKS.defaultBlockState() : Blocks.STONE_BRICK_WALL.defaultBlockState());
            }
            Detail.accroche(c, bx, g + 4, d - 1, bx < gate ? Direction.EAST : Direction.WEST, Detail.BANNIERE);
            Detail.lampadaire(c, bx, g + 6, d - 1);
        }
        Detail.tapis(c, gate - 1, d - 3, gate, d - 1, site.ground(gate, d - 1) + 1, Blocks.RED_CARPET);
        // Two benches facing the street, just inside the border, one each side of the way in
        for (final int bx : new int[] {gate - 6, gate + 5})
        {
            c.setIfAir(bx, site.ground(bx, d - 4) + 1, d - 4, Detail.BANC.facing(Direction.SOUTH));
        }
    }

    private static int[][] posts(final int w, final int d, final int gate)
    {
        final List<int[]> list = new ArrayList<>();
        for (int x = 0; x < w; x += 10)
        {
            list.add(new int[] {x, 0});
            if (Math.abs(x - gate) > 4)
            {
                list.add(new int[] {x, d - 1});
            }
        }
        for (int z = 10; z < d; z += 10)
        {
            list.add(new int[] {0, z});
            list.add(new int[] {w - 1, z});
        }
        list.add(new int[] {w - 1, 0});
        list.add(new int[] {0, d - 1});
        list.add(new int[] {w - 1, d - 1});
        return list.toArray(new int[0][]);
    }
}
