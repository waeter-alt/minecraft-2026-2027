package fr.kodistan.interregne.cite.palais;

import fr.kodistan.interregne.cite.build.Brush;
import fr.kodistan.interregne.cite.build.Palettes;
import fr.kodistan.interregne.cite.build.Mat;
import net.minecraft.core.Direction;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.DoorBlock;
import net.minecraft.world.level.block.LeavesBlock;
import net.minecraft.world.level.block.state.BlockState;

/**
 * The court of honour between the gate wall and the keep, and what leads in and out of it: the gate arch, the steps and
 * portico of the keep, the balcony above them, fountains, trees and benches.
 */
final class Cour
{
    static final int X0 = 24;
    static final int X1 = 75;
    static final int Z0 = 40;
    static final int Z1 = 55;

    private Cour()
    {
    }

    static void pave(final PalaisBuild b)
    {
        // The whole plot is paved first: what no wall or garden claims is a terrace
        for (int x = 0; x < PalaisBuild.W; x++)
        {
            for (int z = 0; z < PalaisBuild.D; z++)
            {
                b.c.set(x, b.g, z, Brush.noise(b.seed, x, 1, z) < 0.1 ? Pen.PAVE_B.get() : Pen.PAVE_PLACE.get());
            }
        }
        rear(b, 0, 27);
        rear(b, 72, 99);
        for (int x = X0; x <= X1; x++)
        {
            for (int z = Z0; z <= Z1; z++)
            {
                final boolean path = x >= 46 && x <= 53 && z >= 46;
                final boolean edge = x == 45 || x == 54;
                final boolean ring = x == X0 + 1 || x == X1 - 1 || z == Z1 - 1 || z == Z0 + 1 && (x < 40 || x > 59);
                final BlockState s;
                if (path && z % 6 == 0)
                {
                    s = Pen.QUARTZ.get();
                }
                else if (path)
                {
                    s = Pen.PAVE_A.get();
                }
                else if (edge && z >= 46 || ring)
                {
                    s = Pen.QUARTZ.get();
                }
                else
                {
                    s = Brush.noise(b.seed, x, 0, z) < 0.08 ? Pen.PAVE_B.get() : Pen.PAVE_PLACE.get();
                }
                b.c.set(x, b.g, z, s);
            }
        }
    }

    /** The strip behind a wing: lawn, flowers, a hedge on the wing's side, two orange trees, a bench and a lamp. */
    private static void rear(final PalaisBuild b, final int x0, final int x1)
    {
        for (int x = x0; x <= x1; x++)
        {
            for (int z = 0; z <= 10; z++)
            {
                b.c.set(x, b.g, z, Blocks.GRASS_BLOCK.defaultBlockState());
                final double n = Brush.noise(b.seed, x, 2, z);
                if (n < 0.18)
                {
                    b.c.set(x, b.g + 1, z, Brush.flower(b.seed, x, 2, z));
                }
            }
        }
        for (int x = x0; x <= x1; x++)
        {
            Decor.hedge(b.p, x, b.g, 10, 1);
        }
        final int mid = (x0 + x1) / 2;
        Decor.planted(b.p, b.seed, mid - 8, b.g, 4, Decor.Tree.ORANGER);
        Decor.planted(b.p, b.seed, mid + 8, b.g, 4, Decor.Tree.CERISIER);
        Decor.bench(b.p, mid, b.g, 7, Direction.NORTH);
        b.p.set(mid - 3, b.g + 1, 7, Pen.LAMPE.get());
        b.p.set(mid + 3, b.g + 1, 7, Pen.LAMPE.get());
    }

    static void build(final PalaisBuild b)
    {
        gateArch(b);
        gateArcades(b);
        gateDeck(b);
        portico(b);
        fountains(b);
        trees(b);
        benches(b);
        gate(b);
    }

    /**
     * The plot's gate on its edge, where the logical plan declares the palace's door: four leaves in front of the gate
     * arch, on the terrace row the avenue meets. No fence: the terrace stays open.
     */
    private static void gate(final PalaisBuild b)
    {
        if (!b.site.porteDeclaree())
        {
            return;
        }
        // Drawn here since sud/Portail went with the plot gates of the shops (B2b): this one is the court's own gate
        final int x = b.site.porteDeclareeX() - 1;
        final int z = b.site.depth() - 1;
        final int leaves = 4;
        final Mat door = Palettes.PORTE_SOMBRE;
        final BlockState post = Pen.TRIM.get();
        for (int i = 0; i < leaves; i++)
        {
            if (b.c.get(x + i, b.g + 1, z - 1).getBlock() instanceof DoorBlock)
            {
                b.c.clear(x + i, b.g + 1, z - 1, x + i, b.g + 2, z - 1);
            }
            b.c.set(x + i, b.g, z, Pen.PAVE_PLACE.get());
            b.c.clear(x + i, b.g + 1, z, x + i, b.g + 2, z);
            b.c.set(x + i, b.g + 3, z, post);
        }
        // Two pairs, each hinged on its outer edges, as everywhere else in the city
        for (int i = 0; i < leaves; i += 2)
        {
            Brush.doubleDoor(b.c, x + i, b.g + 1, z, Direction.SOUTH, door);
        }
        for (final int px : new int[] {x - 1, x + leaves})
        {
            for (int y = b.g + 1; y <= b.g + 3; y++)
            {
                b.c.set(px, y, z, post);
            }
        }
    }

    // ───────────────────────────────────────────────── gate

    /** Half-height of the gate arch at a column: a stepped arch, 8 blocks wide. */
    private static int archHeight(final int x)
    {
        return switch (x)
        {
            case 46, 53 -> 6;
            case 47, 52 -> 7;
            case 48, 49, 50, 51 -> 8;
            default -> 0;
        };
    }

    private static void gateArch(final PalaisBuild b)
    {
        for (int x = 45; x <= 54; x++)
        {
            final int h = archHeight(x);
            for (int z = 56; z <= 58; z++)
            {
                b.p.air(x, b.g + 1, z, x, b.g + h, z);
            }
        }
        // Dressed stone round the opening, on both faces
        for (int x = 45; x <= 54; x++)
        {
            final int need = Math.max(archHeight(x), Math.max(archHeight(x - 1), archHeight(x + 1)));
            for (final int z : new int[] {56, 58})
            {
                for (int y = b.g + 1; y <= b.g + need + 1; y++)
                {
                    final boolean opening = y <= b.g + archHeight(x);
                    if (!opening && !b.c.get(x, y, z).isAir())
                    {
                        b.c.set(x, y, z, Pen.TRIM.get());
                    }
                }
            }
        }
        // The portcullis, raised into the arch, and lanterns in the passage
        for (int x = 48; x <= 51; x++)
        {
            b.c.set(x, b.g + 8, 57, Blocks.IRON_BARS.defaultBlockState());
            b.c.set(x, b.g + 7, 57, Blocks.IRON_BARS.defaultBlockState());
        }
        b.p.chandelier(47, b.g + 9, 57, 1);
        b.p.chandelier(52, b.g + 9, 57, 1);
        b.c.set(47, b.g + 9, 57, Pen.TRIM.get());
        b.c.set(52, b.g + 9, 57, Pen.TRIM.get());
        // The gate's guard, and visitors crossing the court, on cells the court's later passes and its neighbours leave
        // free (CiteSpawnsClearTest): the east guard one block out of the pillar, the others off the basin and the steps
        Vie.figurant(b.site, 46, b.g + 1, 60, Direction.SOUTH, "garde_imperial", "grille-o");
        Vie.figurant(b.site, 54, b.g + 1, 60, Direction.SOUTH, "garde_imperial", "grille-e");
        Vie.figurant(b.site, 38, b.g + 1, 47, Direction.EAST, "passante", "cour-1");
        Vie.figurant(b.site, 60, b.g + 1, 51, Direction.WEST, "bourgeois", "cour-2");
        Vie.figurant(b.site, 49, b.g + 1, 48, Direction.NORTH, "courtisan", "cour-3");
        // Gilded studs on the keystone
        b.c.set(49, b.g + 9, 58, Pen.GOLD.get());
        b.c.set(50, b.g + 9, 58, Pen.GOLD.get());
    }

    /** Blind arcades between the gate wall's pilasters: a niche with a hanging lantern, a banner on its back wall, flowers at its foot. */
    private static void gateArcades(final PalaisBuild b)
    {
        for (final int x0 : new int[] {30, 39, 57, 66})
        {
            for (int x = x0; x <= x0 + 3; x++)
            {
                final int top = x == x0 || x == x0 + 3 ? b.g + 7 : b.g + 8;
                b.p.air(x, b.g + 2, 58, x, top, 58);
            }
            for (int x = x0 - 1; x <= x0 + 4; x++)
            {
                for (int y = b.g + 2; y <= b.g + 9; y++)
                {
                    final boolean opening = x >= x0 && x <= x0 + 3 && y <= (x == x0 || x == x0 + 3 ? b.g + 7 : b.g + 8);
                    if (!opening && !b.c.get(x, y, 58).isAir() && (x == x0 - 1 || x == x0 + 4 || y >= b.g + 8 || y == b.g + 9))
                    {
                        b.c.set(x, y, 58, Pen.TRIM.get());
                    }
                }
            }
            b.c.set(x0 + 1, b.g + 5, 58, Pen.BANNIERE.facing(Direction.SOUTH));
            b.c.set(x0 + 2, b.g + 5, 58, Pen.BANNIERE.facing(Direction.SOUTH));
            b.c.set(x0 + 1, b.g + 2, 58, Palettes.JARDINIERE.facing(Direction.SOUTH));
            b.c.set(x0 + 2, b.g + 2, 58, Palettes.JARDINIERE.facing(Direction.SOUTH));
            b.p.chandelier(x0 + 1, b.g + 8, 58, 1);
            b.c.set(x0 + 2, b.g + 8, 58, Pen.AIR);
        }
    }

    private static void gateDeck(final PalaisBuild b)
    {
        final int y = b.f1 + 1;
        b.p.rails(24, 56, 75, 56, y);
        b.p.rails(24, 58, 75, 58, y);
        for (int x = 24; x <= 75; x += 6)
        {
            b.p.lamp(x, y + 1, 58);
            b.p.lamp(x, y + 1, 56);
        }
        // The imperial banner in cloth over the arch (Duncan's point 20). Its cloth hangs 8¼ blocks under its block and the
        // wall over the arch is 4 rows high, so the banner rises on an attic as wide as the arch, on the deck's outer edge:
        // hung at g+19, the cloth stops at g+10¾, clear of the opening (up to g+8) and of the studs on the keystone (g+9)
        final int top = b.g + 19;
        b.p.box(46, y, 58, 53, top, 58, Pen.STONE);
        b.p.box(46, y, 58, 46, top, 58, Pen.TRIM);
        b.p.box(53, y, 58, 53, top, 58, Pen.TRIM);
        b.p.box(46, top + 1, 58, 53, top + 1, 58, Pen.TRIM);
        b.c.set(49, top, 59, Pen.BANNIERE_TISSU.facing(Direction.SOUTH));
    }

    // ───────────────────────────────────────────────── portico

    private static void portico(final PalaisBuild b)
    {
        final int fl = b.fl;
        // Perron: two courses of steps, then the portico floor
        for (int x = 38; x <= 61; x++)
        {
            b.c.set(x, b.g + 1, 47, Pen.QUARTZ_S.stairs(Direction.NORTH, false));
            b.p.box(x, b.g + 1, 48, x, b.g + 1, 48, AIR());
        }
        for (int x = 39; x <= 60; x++)
        {
            b.p.box(x, b.g + 1, 46, x, fl - 1, 46, Pen.STONE);
            b.c.set(x, fl, 46, Pen.QUARTZ_S.stairs(Direction.NORTH, false));
        }
        for (int x = 40; x <= 59; x++)
        {
            for (int z = 40; z <= 45; z++)
            {
                b.p.box(x, b.g + 1, z, x, fl - 1, z, Pen.STONE);
                b.c.set(x, fl, z, (x + z) % 2 == 0 ? Pen.QUARTZ.get() : Pen.PAVE_PLACE.get());
            }
        }
        // The deck: an entablature and the balcony above it
        for (int x = 40; x <= 59; x++)
        {
            for (int z = 40; z <= 45; z++)
            {
                b.c.set(x, b.f2 - 1, z, Pen.TRIM.get());
                b.c.set(x, b.f2, z, Pen.QUARTZ.get());
            }
        }
        for (int x = 40; x <= 59; x++)
        {
            b.c.set(x, b.f2 - 1, 46, Pen.QUARTZ_S.stairs(Direction.NORTH, true));
        }
        // Four columns: base, shaft, capital
        for (final int x : new int[] {41, 44, 55, 58})
        {
            b.c.set(x, fl + 1, 44, Pen.QUARTZ.get());
            b.p.box(x, fl + 2, 44, x, b.f2 - 3, 44, Pen.PILLAR);
            b.c.set(x, b.f2 - 2, 44, Pen.QUARTZ.get());
            for (final Direction d : Direction.Plane.HORIZONTAL)
            {
                b.p.setIfAir(x + d.getStepX(), b.f2 - 2, 44 + d.getStepZ(), Pen.QUARTZ_S.stairs(d.getOpposite(), true));
            }
            b.p.setIfAir(x, fl + 1, 44, Pen.QUARTZ.get());
        }
        b.p.rails(40, 45, 59, 45, b.f2 + 1);
        b.p.rails(40, 40, 40, 45, b.f2 + 1);
        b.p.rails(59, 40, 59, 45, b.f2 + 1);
        for (final int x : new int[] {40, 59})
        {
            b.p.lamp(x, b.f2 + 2, 45);
        }
        // Portal: a stepped arch in the outer layer, a double double-door and a transom in the inner one
        for (int x = 47; x <= 52; x++)
        {
            final int h = x == 47 || x == 52 ? 5 : 6;
            b.p.air(x, fl + 1, 39, x, fl + h, 39);
        }
        for (int x = 46; x <= 53; x++)
        {
            for (int y = fl + 1; y <= fl + 7; y++)
            {
                if (x == 46 || x == 53 || y == fl + 7 || (y == fl + 6 && (x == 47 || x == 52)))
                {
                    if (!b.c.get(x, y, 39).isAir())
                    {
                        b.c.set(x, y, 39, Pen.TRIM.get());
                    }
                }
            }
        }
        for (int x = 48; x <= 51; x++)
        {
            b.p.air(x, fl + 1, 38, x, fl + 5, 38);
            Brush.door(b.c, x, fl + 1, 38, Direction.SOUTH, Palettes.PORTE_SOMBRE, x % 2 == 1);
            b.c.set(x, fl + 3, 38, Palettes.VITRE.get());
            b.c.set(x, fl + 4, 38, Palettes.VITRE.get());
            b.c.set(x, fl + 5, 38, Pen.TRIM.get());
        }
        // Balcony door of the council room, above the portico: a double window-door with a transom
        for (int x = 48; x <= 51; x++)
        {
            b.p.air(x, b.f2 + 1, 39, x, b.f2 + 4, 39);
            b.p.air(x, b.f2 + 1, 38, x, b.f2 + 4, 38);
            Brush.door(b.c, x, b.f2 + 1, 38, Direction.SOUTH, Palettes.PORTE, x % 2 == 1);
            b.c.set(x, b.f2 + 3, 38, Palettes.VITRE.get());
            b.c.set(x, b.f2 + 4, 38, Palettes.VITRE.get());
        }
    }

    private static BlockState AIR()
    {
        return Pen.AIR;
    }

    // ───────────────────────────────────────────────── court furniture

    private static void fountains(final PalaisBuild b)
    {
        for (final int cx : new int[] {34, 65})
        {
            final int cz = 50;
            for (int x = cx - 4; x <= cx + 4; x++)
            {
                for (int z = cz - 4; z <= cz + 4; z++)
                {
                    if (Pen.outline(cx, cz, 4, x, z))
                    {
                        b.c.set(x, b.g, z, Pen.QUARTZ.get());
                        b.c.set(x, b.g + 1, z, Pen.QUARTZ_B.slab(false));
                    }
                    else if (Pen.disc(cx, cz, 4, x, z))
                    {
                        b.c.set(x, b.g, z, Blocks.WATER.defaultBlockState());
                        b.c.set(x, b.g - 1, z, Pen.STONE.get());
                    }
                }
            }
            b.c.set(cx, b.g, cz, Pen.QUARTZ.get());
            b.p.box(cx, b.g + 1, cz, cx, b.g + 2, cz, Pen.PILLAR);
            b.c.set(cx, b.g + 3, cz, Pen.GEMME.get());
            for (final Direction d : Direction.Plane.HORIZONTAL)
            {
                b.p.bec(cx + d.getStepX(), b.g + 1, cz + d.getStepZ(), d);
                b.c.set(cx + d.getStepX() * 5, b.g + 1, cz + d.getStepZ() * 5, Pen.LAMPE.get());
            }
        }
    }

    private static void trees(final PalaisBuild b)
    {
        for (final int[] t : new int[][] {{28, 44}, {71, 44}, {34, 43}, {65, 43}})
        {
            tree(b, t[0], t[1]);
        }
    }

    /** An orange tree in a stone planter. */
    static void tree(final PalaisBuild b, final int cx, final int cz)
    {
        for (int x = cx - 1; x <= cx + 1; x++)
        {
            for (int z = cz - 1; z <= cz + 1; z++)
            {
                b.c.set(x, b.g, z, Pen.STONE.get());
                b.c.set(x, b.g + 1, z, x == cx && z == cz ? Blocks.GRASS_BLOCK.defaultBlockState() : Pen.STONE.get());
            }
        }
        b.p.box(cx, b.g + 2, cz, cx, b.g + 4, cz, Blocks.OAK_LOG.defaultBlockState());
        final BlockState leaf = Blocks.OAK_LEAVES.defaultBlockState().setValue(LeavesBlock.PERSISTENT, true);
        final BlockState bloom = Blocks.FLOWERING_AZALEA_LEAVES.defaultBlockState().setValue(LeavesBlock.PERSISTENT, true);
        for (int dx = -2; dx <= 2; dx++)
        {
            for (int dz = -2; dz <= 2; dz++)
            {
                for (int dy = 0; dy <= 3; dy++)
                {
                    if (Math.abs(dx) + Math.abs(dz) + dy * 1.2 <= 3.4 && !(dx == 0 && dz == 0 && dy < 2))
                    {
                        b.c.setIfAir(cx + dx, b.g + 4 + dy, cz + dz, Brush.noise(b.seed, cx + dx, dy, cz + dz) < 0.3 ? bloom : leaf);
                    }
                }
            }
        }
    }

    private static void benches(final PalaisBuild b)
    {
        // Along the wings' walls and the gate towers' feet, backs to the stone
        for (final int z : new int[] {41, 45, 49})
        {
            b.c.set(24, b.g + 1, z, Pen.BANC.facing(Direction.EAST));
            b.c.set(75, b.g + 1, z, Pen.BANC.facing(Direction.WEST));
        }
        for (final int x : new int[] {38, 42, 57, 61})
        {
            b.c.set(x, b.g + 1, 53, Pen.BANC.facing(Direction.NORTH));
        }
        for (final int x : new int[] {45, 54})
        {
            b.c.set(x, b.g + 1, 55, Pen.LAMPE.get());
        }
    }
}
