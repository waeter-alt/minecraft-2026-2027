package fr.kodistan.interregne.cite.palais;

import net.minecraft.core.Direction;
import net.minecraft.world.level.block.Blocks;

/**
 * The throne hall: two storeys under a plank ceiling, a colonnade down each side with a gallery behind it, a dais of three
 * tiers at the back with the imperial throne in front of the tall stained-glass windows, a red runner leading to it, suits
 * of armour between the columns and chandeliers over all.
 */
final class Hall
{
    private Hall()
    {
    }

    static void build(final PalaisBuild b)
    {
        final int a = b.fl + 1;
        columns(b, a);
        dais(b, a);
        // The runner, edged in gold, from the doors to the dais
        Meubles.carpets(b, 48, 11, 51, 34, a, Blocks.RED_CARPET);
        Meubles.carpets(b, 47, 11, 47, 34, a, Blocks.YELLOW_CARPET);
        Meubles.carpets(b, 52, 11, 52, 34, a, Blocks.YELLOW_CARPET);
        // Between the columns, suits of armour turned toward the nave
        for (int z = 10; z <= 35; z += 5)
        {
            b.c.set(41, a, z, Pen.MANNEQUIN.facing(Direction.EAST));
            b.c.set(58, a, z, Pen.MANNEQUIN.facing(Direction.WEST));
        }
        // Light: chandeliers over the nave and lanterns along the galleries
        for (final int z : new int[] {10, 17, 24, 31})
        {
            for (final int x : new int[] {44, 55})
            {
                b.p.chandelier(x, b.f2, z, 4);
            }
        }
        b.p.chandelier(49, b.f2, 20, 6);
        b.p.chandelier(50, b.f2, 20, 6);
        // Banners along the side walls above the galleries, and the emblem behind the throne
        for (final int z : new int[] {14, 18, 22, 27})
        {
            Meubles.grandeBanniere(b, 36, b.f1 + 4, z, Direction.EAST);
            Meubles.grandeBanniere(b, 63, b.f1 + 4, z, Direction.WEST);
        }
        // One big banner where a pair of red ones hung, either side of the throne (a big one is centred on its block:
        // 44 and 54 sit as far from the hall's middle)
        for (final int x : new int[] {44, 54})
        {
            if (!b.p.grandeBanniere(x, a + 8, 4, Direction.SOUTH))
            {
                Meubles.banner(b, x, a + 8, 4, Direction.SOUTH);
                Meubles.banner(b, x + 1, a + 8, 4, Direction.SOUTH);
            }
        }
        // Facing the throne, either side of the doors, the imperial banner at the scale of a wall seventeen high (Duncan's
        // point 21): the cloth one, 5 wide, hung just under the end wall's stained glass (from f1 + 2) so its cloth stops
        // under two blocks over the floor; 44 and 55 sit as far from the hall's middle (49.5). Everywhere else the hall's
        // walls have a two-wide window every four blocks over the rows a cloth one would take: there the 2 × 3 one stays
        for (final int x : new int[] {44, 55})
        {
            b.p.banniereTissu(x, a + 10, a + 10, 37, Direction.NORTH);
        }
        // The throne and its companions
        b.c.set(49, a + 3, 4, Pen.TRONE.facing(Direction.SOUTH));
        Meubles.pedestal(b, 44, a + 2, 5, Pen.GEMME.get());
        Meubles.pedestal(b, 55, a + 2, 5, Pen.LIVRE.get());
        b.p.lamp(46, a + 3, 4);
        b.p.lamp(53, a + 3, 4);
        // A cat that has found the warmest step of the empire
        Vie.animal(b.site, 51, a + 3, 5, "minecraft:cat", "chat-du-trone");
        Vie.animal(b.site, 40, a + 1, 30, "minecraft:cat", "chat-des-colonnes");
        // The throne's guard and the court that waits for an audience
        Vie.figurant(b.site, 46, a + 1, 7, Direction.SOUTH, "garde_imperial", "trone-o");
        Vie.figurant(b.site, 53, a + 1, 7, Direction.SOUTH, "garde_imperial", "trone-e");
        Vie.figurant(b.site, 43, a + 1, 17, Direction.EAST, "courtisan", "salle-1");
        Vie.figurant(b.site, 45, a + 1, 17, Direction.WEST, "courtisan", "salle-2");
        Vie.figurant(b.site, 56, a + 1, 22, Direction.NORTH, "courtisan", "salle-3");
        Vie.figurant(b.site, 42, a + 1, 26, Direction.NORTH, "bourgeois", "salle-4");
        Vie.figurant(b.site, 49, a + 1, 33, Direction.NORTH, "garde_imperial", "porte-salle");
        Vie.figurant(b.site, 50, a + 1, 33, Direction.NORTH, "garde_imperial", "porte-salle-b");
    }

    private static void columns(final PalaisBuild b, final int a)
    {
        for (final int x : new int[] {40, 59})
        {
            for (int z = 8; z <= 33; z += 5)
            {
                b.c.set(x, a, z, Pen.QUARTZ.get());
                b.p.box(x, a + 1, z, x, b.f2 - 2, z, Pen.PILLAR);
                b.c.set(x, b.f2 - 1, z, Pen.QUARTZ.get());
                for (final Direction d : Direction.Plane.HORIZONTAL)
                {
                    b.p.setIfAir(x + d.getStepX(), a, z + d.getStepZ(), Pen.QUARTZ_S.stairs(d.getOpposite(), false));
                    b.p.setIfAir(x + d.getStepX(), b.f2 - 1, z + d.getStepZ(), Pen.QUARTZ_S.stairs(d.getOpposite(), true));
                }
            }
        }
    }

    private static void dais(final PalaisBuild b, final int a)
    {
        b.p.box(40, a, 4, 59, a, 9, Pen.QUARTZ);
        b.p.box(43, a + 1, 4, 56, a + 1, 7, Pen.QUARTZ);
        b.p.box(46, a + 2, 4, 53, a + 2, 5, Pen.GOLD);
        for (int x = 40; x <= 59; x++)
        {
            b.c.set(x, a, 10, Pen.QUARTZ_S.stairs(Direction.NORTH, false));
        }
        for (int x = 43; x <= 56; x++)
        {
            b.c.set(x, a + 1, 8, Pen.QUARTZ_S.stairs(Direction.NORTH, false));
        }
        for (int x = 46; x <= 53; x++)
        {
            b.c.set(x, a + 2, 6, Pen.QUARTZ_S.stairs(Direction.NORTH, false));
        }
        Meubles.carpets(b, 44, 4, 55, 7, a + 2, Blocks.RED_CARPET);
        Meubles.carpets(b, 47, 4, 52, 5, a + 3, Blocks.RED_CARPET);
        Meubles.carpets(b, 41, 4, 58, 9, a + 1, Blocks.PURPLE_CARPET);
        b.c.set(49, a + 3, 4, Pen.AIR);
    }
}
