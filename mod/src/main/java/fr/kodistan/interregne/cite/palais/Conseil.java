package fr.kodistan.interregne.cite.palais;

import net.minecraft.core.Direction;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;

/**
 * The Intendants' council room (n° 5), above the throne hall: a great map table whose surface is a coloured relief of a
 * made-up empire (carpets for land and sea, candles for the cities), lecterns on all four sides, floating tomes and gems
 * on pedestals at its corners, shelves along the walls and a balcony door over the portico. At its foot stands the Intendants' dashboard
 * (a block, see {@code IntendantBoardBlock}): the live ranking of the colonies.
 */
final class Conseil
{
    static final int X0 = 42;
    static final int Z0 = 10;
    static final int X1 = 57;
    static final int Z1 = 23;
    static final int BOARD_X = 52;
    static final int BOARD_Z = 27;

    private Conseil()
    {
    }

    static void build(final PalaisBuild b)
    {
        final int a = b.f2 + 1;
        carpets(b, a);
        table(b, a);
        // Lecterns on the four sides, each turned toward the table
        for (int x = 44; x <= 55; x += 3)
        {
            Meubles.put(b, x, a, Z0 - 1, Blocks.LECTERN, Direction.NORTH);
            Meubles.put(b, x, a, Z1 + 1, Blocks.LECTERN, Direction.SOUTH);
        }
        for (int z = 12; z <= 21; z += 3)
        {
            Meubles.put(b, X0 - 1, a, z, Blocks.LECTERN, Direction.WEST);
            Meubles.put(b, X1 + 1, a, z, Blocks.LECTERN, Direction.EAST);
        }
        // Pedestals at the corners: tomes that hover, gems that glow
        Meubles.pedestal(b, X0 - 1, a, Z0 - 1, Pen.LIVRE.get());
        Meubles.pedestal(b, X1 + 1, a, Z0 - 1, Pen.GEMME.get());
        Meubles.pedestal(b, X0 - 1, a, Z1 + 1, Pen.GEMME.get());
        Meubles.pedestal(b, X1 + 1, a, Z1 + 1, Pen.LIVRE.get());
        // Shelves low along both side walls (the windows are above), cartography tables at the foot of the map
        Meubles.bookshelves(b, 36, 7, 36, 34, a, a);
        Meubles.bookshelves(b, 63, 7, 63, 34, a, a);
        b.c.set(45, a, 27, Blocks.CARTOGRAPHY_TABLE.defaultBlockState());
        b.c.set(54, a, 27, Blocks.CARTOGRAPHY_TABLE.defaultBlockState());
        // The dashboard, at the foot of the map: a lectern in the offline drawings, the real block once the "pnj" layer runs
        Meubles.put(b, BOARD_X, a, BOARD_Z, Blocks.LECTERN, Direction.NORTH);
        b.site.counter(BOARD_X, a, BOARD_Z, Direction.NORTH, "interregne:tableau_intendants");
        b.c.set(49, a, 27, Pen.MANNEQUIN.facing(Direction.NORTH));
        b.c.set(50, a, 27, Pen.MANNEQUIN.facing(Direction.NORTH));
        // The north wall: a row of the empire's big banners, two blocks wide with a block between them (the two red hanging
        // banners that stood under the row would have filled the gaps the big ones need)
        for (int x = 40; x <= 59; x += 3)
        {
            Meubles.grandEmblem(b, x, a + 4, 4, Direction.SOUTH);
        }
        // Chandeliers hung from the beams
        for (final int z : new int[] {8, 16, 24, 32})
        {
            for (final int x : new int[] {40, 59})
            {
                b.p.chandelier(x, b.f3, z, 3);
            }
        }
        b.p.chandelier(45, b.f3, 16, 3);
        b.p.chandelier(54, b.f3, 16, 3);
        b.p.chandelier(49, b.f3, 16, 3);
        b.p.chandelier(50, b.f3, 16, 3);
        // Benches under the balcony windows
        for (final int x : new int[] {39, 43, 56, 60})
        {
            b.c.set(x, a, 36, Pen.BANC.facing(Direction.NORTH));
        }
        Vie.animal(b.site, 60, a, 30, "minecraft:cat", "chat-des-intendants");
        Vie.figurant(b.site, 44, a, 24, Direction.EAST, "courtisan", "conseil-1");
        Vie.figurant(b.site, 55, a, 24, Direction.WEST, "courtisan", "conseil-2");
    }

    private static void carpets(final PalaisBuild b, final int a)
    {
        // A rug under and round the table, red with a gold border
        Meubles.carpets(b, 39, 7, 60, 26, a, Blocks.YELLOW_CARPET);
        Meubles.carpets(b, 40, 8, 59, 25, a, Blocks.RED_CARPET);
        Meubles.carpets(b, 46, 29, 53, 36, a, Blocks.RED_CARPET);
    }

    /** The table itself: a frame of dark planks, a rim, and a map of carpets. */
    private static void table(final PalaisBuild b, final int a)
    {
        for (int x = X0; x <= X1; x++)
        {
            for (int z = Z0; z <= Z1; z++)
            {
                b.c.set(x, a, z, Pen.PLANKS.get());
                final boolean rim = x == X0 || x == X1 || z == Z0 || z == Z1;
                if (rim)
                {
                    b.c.set(x, a + 1, z, Pen.PLANKS_B.slab(false));
                    continue;
                }
                final double n = Meubles.smooth(b.seed, x - X0, z - Z0);
                final Block carpet;
                if (n < 0.42)
                {
                    carpet = n < 0.34 ? Blocks.BLUE_CARPET : Blocks.LIGHT_BLUE_CARPET;
                }
                else if (n < 0.47)
                {
                    carpet = Blocks.YELLOW_CARPET;
                }
                else if (n < 0.66)
                {
                    carpet = Blocks.LIME_CARPET;
                }
                else if (n < 0.78)
                {
                    carpet = Blocks.GREEN_CARPET;
                }
                else
                {
                    carpet = n < 0.88 ? Blocks.BROWN_CARPET : Blocks.GRAY_CARPET;
                }
                b.c.set(x, a + 1, z, carpet.defaultBlockState());
            }
        }
        // The cities: coloured candles on the land, the capital in the middle
        final int[][] cities = {{45, 13}, {53, 12}, {48, 20}, {55, 19}, {44, 18}, {50, 15}};
        final Block[] colours = {Blocks.RED_CANDLE, Blocks.BLUE_CANDLE, Blocks.YELLOW_CANDLE, Blocks.GREEN_CANDLE, Blocks.PURPLE_CANDLE, Blocks.ORANGE_CANDLE};
        for (int i = 0; i < cities.length; i++)
        {
            Meubles.candle(b, cities[i][0], a + 1, cities[i][1], colours[i], 1 + (i % 3));
        }
        Meubles.candle(b, 49, a + 1, 16, Blocks.WHITE_CANDLE, 4);
    }
}
