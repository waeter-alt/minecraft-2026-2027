package fr.kodistan.interregne.cite.palais;

import fr.kodistan.interregne.cite.build.Palettes;
import net.minecraft.core.Direction;
import net.minecraft.world.level.block.AbstractFurnaceBlock;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;

/**
 * The rest of the rooms: the music salon, chapel, armoury and library on the west; the kitchen, banquet hall, imperial
 * bedroom, cabinet of curiosities and guest chambers on the east; the terraces on top of the annexes. Each is a few lines:
 * enough furniture to look lived in, nothing that needs to work.
 */
final class Pieces
{
    private Pieces()
    {
    }

    static void build(final PalaisBuild b)
    {
        final int a = b.fl + 1;
        final int u = b.f1 + 1;
        salonMusique(b, a);
        chapelle(b, a);
        armurerie(b, a);
        bibliotheque(b, u);
        cuisine(b, a);
        banquet(b, a);
        chambre(b, a);
        curiosites(b, a);
        invites(b, u);
        terrasses(b);
    }

    private static void salonMusique(final PalaisBuild b, final int a)
    {
        Meubles.carpets(b, 28, 15, 32, 22, a, Blocks.BLUE_CARPET);
        Meubles.carpets(b, 29, 16, 31, 21, a, Blocks.LIGHT_BLUE_CARPET);
        b.c.set(33, a, 16, Blocks.JUKEBOX.defaultBlockState());
        for (int z = 18; z <= 20; z++)
        {
            b.c.set(33, a, z, Blocks.NOTE_BLOCK.defaultBlockState());
        }
        Meubles.bookshelves(b, 27, 14, 33, 14, a, a + 2);
        for (final int x : new int[] {29, 31})
        {
            b.c.set(x, a, 23, Pen.BANC.facing(Direction.NORTH));
        }
        b.p.chandelier(30, b.f1, 18, 3);
        b.p.chandelier(30, b.f1, 28, 3);
        Meubles.grandEmblem(b, 24, a + 4, 20, Direction.EAST);
        Vie.animal(b.site, 28, a, 20, "minecraft:cat", "chat-du-salon");
        Vie.figurant(b.site, 30, a, 22, Direction.WEST, "courtisan", "bibliotheque");
    }

    private static void chapelle(final PalaisBuild b, final int a)
    {
        Meubles.carpets(b, 16, 15, 17, 22, a, Blocks.RED_CARPET);
        b.p.box(15, a, 14, 18, a, 14, Pen.QUARTZ);
        b.p.box(16, a + 1, 14, 17, a + 1, 14, Pen.GOLD);
        Meubles.candle(b, 15, a + 1, 14, Blocks.WHITE_CANDLE, 3);
        Meubles.candle(b, 18, a + 1, 14, Blocks.WHITE_CANDLE, 3);
        for (int z = 17; z <= 21; z += 2)
        {
            for (final int x : new int[] {13, 14, 15, 18, 19, 20})
            {
                Meubles.chair(b, x, a, z, Direction.NORTH);
            }
        }
        Meubles.grandEmblem(b, 12, a + 4, 15, Direction.EAST);
        Meubles.grandEmblem(b, 21, a + 4, 15, Direction.WEST);
        b.p.chandelier(16, b.f1, 18, 3);
        b.p.chandelier(17, b.f1, 18, 3);
    }

    private static void armurerie(final PalaisBuild b, final int a)
    {
        for (final int x : new int[] {13, 15, 17, 19, 21})
        {
            b.c.set(x, a, 55, Pen.MANNEQUIN.facing(Direction.NORTH));
        }
        b.c.set(13, a, 49, Blocks.ANVIL.defaultBlockState());
        b.c.set(17, a, 49, Blocks.GRINDSTONE.defaultBlockState());
        b.c.set(19, a, 49, Blocks.SMITHING_TABLE.defaultBlockState());
        for (int z = 50; z <= 52; z++)
        {
            b.c.set(12, a, z, Blocks.BARREL.defaultBlockState());
        }
        Meubles.grandEmblem(b, 21, a + 4, 52, Direction.WEST);
        b.p.chandelier(16, b.f1, 52, 3);
    }

    private static void bibliotheque(final PalaisBuild b, final int u)
    {
        Meubles.carpets(b, 4, 27, 19, 42, u, Blocks.RED_CARPET);
        Meubles.bookshelves(b, 2, 25, 21, 25, u, u + 3);
        Meubles.bookshelves(b, 2, 44, 21, 44, u, u + 3);
        for (final int x : new int[] {6, 13})
        {
            Meubles.table(b, x, 30, x + 1, 38, u, null);
            Meubles.carpets(b, x, 30, x + 1, 38, u + 1, Blocks.WHITE_CARPET);
            for (int z = 31; z <= 37; z += 3)
            {
                Meubles.chair(b, x - 1, u, z, Direction.EAST);
                Meubles.chair(b, x + 2, u, z, Direction.WEST);
                Meubles.candle(b, x, u + 2, z, Blocks.CANDLE, 2);
            }
        }
        for (final int z : new int[] {30, 37})
        {
            for (final int x : new int[] {6, 13, 19})
            {
                b.p.chandelier(x, b.f2, z, 3);
            }
        }
        Meubles.put(b, 20, u, 33, Blocks.LECTERN, Direction.WEST);
        Vie.animal(b.site, 14, u + 1, 34, "minecraft:cat", "chat-de-la-bibliotheque");
    }

    private static void cuisine(final PalaisBuild b, final int a)
    {
        for (int x = 66; x <= 71; x++)
        {
            final Block stove = x % 3 == 0 ? Blocks.SMOKER : Blocks.FURNACE;
            b.c.set(x, a, 14, Meubles.turned(stove, Direction.SOUTH).setValue(AbstractFurnaceBlock.LIT, true));
        }
        b.c.set(72, a, 14, Blocks.CRAFTING_TABLE.defaultBlockState());
        b.c.set(72, a, 15, Blocks.CAULDRON.defaultBlockState());
        for (int z = 16; z <= 20; z++)
        {
            b.c.set(66, a, z, Blocks.BARREL.defaultBlockState());
        }
        b.c.set(66, a + 1, 17, Blocks.BARREL.defaultBlockState());
        b.c.set(67, a, 20, Blocks.HAY_BLOCK.defaultBlockState());
        b.c.set(67, a, 19, Blocks.HAY_BLOCK.defaultBlockState());
        b.c.set(68, a, 20, Blocks.COMPOSTER.defaultBlockState());
        Meubles.table(b, 69, 17, 71, 19, a, null);
        Meubles.candle(b, 70, a + 1, 18, Blocks.ORANGE_CANDLE, 2);
        b.c.set(69, a + 1, 17, Blocks.CAKE.defaultBlockState());
        b.p.chandelier(69, b.f1, 21, 3);
        b.p.chandelier(70, b.f1, 28, 3);
    }

    private static void banquet(final PalaisBuild b, final int a)
    {
        Meubles.carpets(b, 80, 27, 95, 42, a, Blocks.RED_CARPET);
        Meubles.table(b, 82, 34, 93, 36, a, Blocks.WHITE_CARPET);
        for (int x = 82; x <= 93; x++)
        {
            Meubles.chair(b, x, a, 33, Direction.SOUTH);
            Meubles.chair(b, x, a, 37, Direction.NORTH);
        }
        Meubles.chair(b, 81, a, 35, Direction.EAST);
        Meubles.chair(b, 94, a, 35, Direction.WEST);
        for (int x = 83; x <= 92; x += 3)
        {
            Meubles.candle(b, x, a + 2, 35, Blocks.RED_CANDLE, 3);
            b.c.set(x + 1, a + 2, 34, Blocks.CAKE.defaultBlockState());
        }
        b.c.set(87, a + 2, 36, Blocks.POTTED_RED_TULIP.defaultBlockState());
        // The hearth, in the north wall
        for (int x = 85; x <= 90; x++)
        {
            for (int y = a; y <= a + 4; y++)
            {
                b.c.set(x, y, 25, Pen.TRIM.get());
            }
        }
        for (final int x : new int[] {87, 88})
        {
            b.p.air(x, a, 25, x, a + 1, 25);
            b.c.set(x, a - 1, 25, Pen.OLD.get());
            b.c.set(x, a, 25, Blocks.CAMPFIRE.defaultBlockState());
        }
        for (final int z : new int[] {26})
        {
            for (int x = 85; x <= 90; x++)
            {
                b.p.setIfAir(x, a + 3, z, Pen.QUARTZ_S.stairs(Direction.NORTH, true));
            }
        }
        Meubles.grandEmblem(b, 84, a + 4, 25, Direction.SOUTH);
        Meubles.grandEmblem(b, 91, a + 4, 25, Direction.SOUTH);
        for (final int x : new int[] {82, 87, 92})
        {
            b.p.chandelier(x, b.f1, 35, 4);
        }
        for (final int z : new int[] {28, 42})
        {
            Meubles.carpets(b, 79, z, 79, z, a, Blocks.PURPLE_CARPET);
            b.c.set(78, a, z, Pen.BANC.facing(Direction.EAST));
        }
        Vie.animal(b.site, 80, a, 41, "minecraft:cat", "chat-du-banquet");
        Vie.figurant(b.site, 84, a, 36, Direction.EAST, "pretre", "chapelle");
        Vie.figurant(b.site, 86, a, 33, Direction.WEST, "courtisan", "banquet");
    }

    private static void chambre(final PalaisBuild b, final int a)
    {
        Meubles.carpets(b, 80, 15, 85, 20, a, Blocks.PURPLE_CARPET);
        Meubles.bed(b, 82, a, 15, Direction.NORTH, Blocks.RED_BED);
        Meubles.bed(b, 83, a, 15, Direction.NORTH, Blocks.RED_BED);
        for (final int x : new int[] {81, 84})
        {
            b.c.set(x, a, 15, Blocks.BARREL.defaultBlockState());
            Meubles.candle(b, x, a + 1, 15, Blocks.WHITE_CANDLE, 2);
        }
        Meubles.bookshelves(b, 78, 17, 78, 20, a, a + 2);
        Meubles.emblem(b, 82, a + 3, 14, Direction.SOUTH);
        Meubles.emblem(b, 83, a + 3, 14, Direction.SOUTH);
        b.p.chandelier(82, b.f1, 18, 3);
    }

    private static void curiosites(final PalaisBuild b, final int a)
    {
        Meubles.carpets(b, 79, 49, 86, 54, a, Blocks.GREEN_CARPET);
        b.c.set(82, a, 51, Blocks.ENCHANTING_TABLE.defaultBlockState());
        Meubles.pedestal(b, 79, a, 50, Pen.GEMME.get());
        Meubles.pedestal(b, 86, a, 50, Pen.LIVRE.get());
        Meubles.pedestal(b, 79, a, 54, Pen.LIVRE.get());
        Meubles.pedestal(b, 86, a, 54, Pen.GEMME.get());
        Meubles.bookshelves(b, 78, 55, 87, 55, a, a + 2);
        b.p.chandelier(82, b.f1, 52, 3);
    }

    private static void invites(final PalaisBuild b, final int u)
    {
        Meubles.carpets(b, 80, 27, 95, 42, u, Blocks.LIGHT_BLUE_CARPET);
        int i = 0;
        for (final int x : new int[] {80, 84, 88, 92})
        {
            final Block bed = i % 2 == 0 ? Blocks.BLUE_BED : Blocks.WHITE_BED;
            Meubles.bed(b, x, u, 26, Direction.NORTH, bed);
            Meubles.bed(b, x, u, 43, Direction.SOUTH, bed);
            b.c.set(x + 1, u, 26, Blocks.BARREL.defaultBlockState());
            Meubles.candle(b, x + 1, u + 1, 26, Blocks.WHITE_CANDLE, 2);
            i++;
        }
        for (final int x : new int[] {84, 90})
        {
            b.p.chandelier(x, b.f2, 35, 3);
        }
        Meubles.table(b, 86, 33, 91, 36, u, Blocks.WHITE_CARPET);
        Meubles.candle(b, 88, u + 2, 34, Blocks.YELLOW_CANDLE, 3);
    }

    /** The annexes' terraces: flower tubs along the rails, benches, lanterns, a small tree on each. */
    private static void terrasses(final PalaisBuild b)
    {
        final int y = b.f1 + 1;
        for (final boolean east : new boolean[] {false, true})
        {
            final int x0 = east ? 66 : 24;
            final int x1 = east ? 75 : 33;
            for (int x = x0; x <= x1; x++)
            {
                b.p.rail(x, y, 12);
                b.p.rail(x, y, 35);
            }
            for (final int x : new int[] {x0 + 1, x1 - 1})
            {
                b.p.lamp(x, y + 1, 12);
                b.p.lamp(x, y + 1, 35);
            }
            for (int x = x0 + 1; x <= x1 - 1; x += 2)
            {
                b.c.set(x, y, 13, Palettes.JARDINIERE.facing(Direction.SOUTH));
                b.c.set(x, y, 34, Palettes.JARDINIERE.facing(Direction.NORTH));
            }
            b.c.set(east ? 71 : 28, y, 16, Pen.BANC.facing(east ? Direction.WEST : Direction.EAST));
            b.c.set(east ? 71 : 28, y, 28, Pen.BANC.facing(east ? Direction.WEST : Direction.EAST));
            final int cx = east ? 69 : 30;
            final int cz = 21;
            for (int z = cz - 1; z <= cz + 1; z++)
            {
                for (int x = cx - 1; x <= cx + 1; x++)
                {
                    final BlockState planter = x == cx && z == cz ? Blocks.GRASS_BLOCK.defaultBlockState() : Pen.STONE.get();
                    b.c.set(x, y, z, planter);
                }
            }
            b.p.box(cx, y + 1, cz, cx, y + 3, cz, Blocks.OAK_LOG.defaultBlockState());
            for (int dx = -2; dx <= 2; dx++)
            {
                for (int dz = -2; dz <= 2; dz++)
                {
                    for (int dy = 0; dy <= 2; dy++)
                    {
                        if (Math.abs(dx) + Math.abs(dz) + dy <= 3 && !(dx == 0 && dz == 0 && dy == 0))
                        {
                            b.p.setIfAir(cx + dx, y + 3 + dy, cz + dz, Blocks.FLOWERING_AZALEA_LEAVES.defaultBlockState()
                                                                         .setValue(net.minecraft.world.level.block.LeavesBlock.PERSISTENT, true));
                        }
                    }
                }
            }
        }
    }
}
