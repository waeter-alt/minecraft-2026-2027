package fr.kodistan.interregne.cite.sud;

import fr.kodistan.interregne.cite.build.Brush;
import fr.kodistan.interregne.cite.build.Devanture;
import fr.kodistan.interregne.cite.build.Brush.RoofKind;
import fr.kodistan.interregne.cite.build.Canvas;
import fr.kodistan.interregne.cite.build.CiteStructure;
import fr.kodistan.interregne.cite.build.Mat;
import fr.kodistan.interregne.cite.build.Palette;
import fr.kodistan.interregne.cite.build.Palettes;
import fr.kodistan.interregne.cite.build.Site;
import fr.kodistan.interregne.cite.build.Spots;
import net.minecraft.core.Direction;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;

import java.util.List;

import static fr.kodistan.interregne.cite.sud.Bati.st;

/**
 * The jeweller's (n° 23): a small refined house of pale plaster and quartz with gilded details and a blue-grey roof; big
 * display windows on the street, a giant gem on a bracket over the door and two more on pedestals in the yard. Inside, a
 * chequered floor, glass cases of gems along a long counter, a chandelier of crystals; upstairs, the goldsmith's bench.
 * <p>
 * Plot frame: 15 × 15, the door toward +z.
 */
public final class Bijouterie implements CiteStructure
{
    public static final String ID = "sud_bijouterie";

    private static final int X0 = 1;
    private static final int X1 = 13;
    private static final int ZB = 2;
    private static final int ZF = 11;

    private static final Block[] GEMS = {Blocks.DIAMOND_BLOCK, Blocks.EMERALD_BLOCK, Blocks.LAPIS_BLOCK, Blocks.AMETHYST_BLOCK, Blocks.GOLD_BLOCK, Blocks.REDSTONE_BLOCK};

    @Override
    public int clearHeight()
    {
        return 28;
    }

    @Override
    public List<Sample> samples()
    {
        return List.of(new Sample("bijouterie", 15, 15, 23));
    }

    @Override
    public void build(final Site site)
    {
        final Canvas c = site.canvas();
        final long seed = site.seed();
        final int yg = site.ground(7, ZF);
        final int f1 = yg + 6;
        final int f2 = yg + 10;
        final Palette p = Palettes.PIERRE_NOBLE.withPlaster(Palettes.CREPI_BLANC).withRoof(Palettes.ARDOISE).withTimber(Palettes.COLOMBAGE)
                            .withDoor(Palettes.PORTE_SOMBRE).withShutter(Palettes.VOLET_BLEU);

        Bati.yard(c, 0, 0, 14, 14, yg, seed);
        for (int x = 0; x < 15; x++)
        {
            for (int z = 0; z < ZB; z++)
            {
                if (Brush.noise(seed + 4, x, yg, z) < 0.6)
                {
                    Bati.flowerPatch(c, x, yg, z, seed);
                }
            }
        }

        // Walls: plaster over a quartz plinth, quartz pilasters at the corners and between the windows, gold beams
        c.fill(X0, yg, ZB, X1, yg, ZF, Bati.PAVE_PLACE.get());
        for (final int[] w : new int[][] {{X0, ZF, X1, ZF}, {X0, ZB, X1, ZB}, {X0, ZB, X0, ZF}, {X1, ZB, X1, ZF}})
        {
            Brush.wall(c, w[0], w[1], w[2], w[3], yg + 1, f2, p.plaster().get());
            for (final int y : new int[] {f1, f2})
            {
                Brush.wall(c, w[0], w[1], w[2], w[3], y, y, st(Blocks.SMOOTH_QUARTZ));
            }
            Brush.wall(c, w[0], w[1], w[2], w[3], yg + 1, yg + 1, st(Blocks.QUARTZ_BRICKS));
        }
        for (final int x : new int[] {X0, 4, 7 - 1, 7 + 1, 10, X1})
        {
            for (int y = yg + 1; y < f2; y++)
            {
                c.set(x, y, ZF, st(Blocks.QUARTZ_PILLAR));
            }
        }
        for (final int z : new int[] {ZB, 6, ZF})
        {
            for (int y = yg + 1; y < f2; y++)
            {
                c.set(X0, y, z, st(Blocks.QUARTZ_PILLAR));
                c.set(X1, y, z, st(Blocks.QUARTZ_PILLAR));
            }
        }
        for (final int y : new int[] {yg, f1, f2})
        {
            c.fill(X0 + 1, y, ZB + 1, X1 - 1, y, ZF - 1, y == yg ? st(Blocks.AIR) : p.floor().get());
        }
        for (int x = X0 + 1; x < X1; x++)
        {
            for (int z = ZB + 1; z < ZF; z++)
            {
                c.set(x, yg, z, (x + z) % 2 == 0 ? st(Blocks.QUARTZ_BLOCK) : st(Blocks.POLISHED_BLACKSTONE));
            }
        }
        c.clear(X0 + 1, yg + 1, ZB + 1, X1 - 1, f1 - 1, ZF - 1);
        c.clear(X0 + 1, f1 + 1, ZB + 1, X1 - 1, f2 - 1, ZF - 1);

        // Display windows either side of the door: big panes, a quartz sill, a gold lintel
        for (final int[] v : new int[][] {{2, 2}, {5, 1}, {9, 1}, {11, 2}})
        {
            vitrine(c, v[0], v[1], yg, p);
        }
        Brush.door(c, 7, yg + 1, ZF, Direction.SOUTH, p.door(), false);
        c.set(7, yg + 3, ZF, st(Blocks.GOLD_BLOCK));
        c.set(6, yg + 3, ZF, st(Blocks.CHISELED_QUARTZ_BLOCK));
        c.set(8, yg + 3, ZF, st(Blocks.CHISELED_QUARTZ_BLOCK));
        // Upper storey windows with shutters and flower boxes, lanterns by the door
        for (final int x : new int[] {2, 5, 8, 11})
        {
            Brush.window(c, x, f1 + 1, ZF, 2, 2, Direction.SOUTH, p, true, true);
        }
        for (final int z : new int[] {4, 7})
        {
            Brush.window(c, X0, f1 + 1, z, 2, 2, Direction.WEST, p, true, false);
            Brush.window(c, X1, f1 + 1, z, 2, 2, Direction.EAST, p, true, false);
            Brush.window(c, X0, yg + 2, z, 2, 2, Direction.WEST, p, false, false);
            Brush.window(c, X1, yg + 2, z, 2, 2, Direction.EAST, p, false, false);
        }
        Brush.wallLantern(c, 5, yg + 3, ZF, Direction.SOUTH, p);
        Brush.wallLantern(c, 9, yg + 3, ZF, Direction.SOUTH, p);

        // Roof: a hip, a golden cap on the ridge ends, a gem on the front peak
        final int top = Brush.roof(c, X0, ZB, X1, ZF, f2, RoofKind.CROUPE, 1, 1, p.roof(), null);
        for (final int x : new int[] {5, 9})
        {
            c.set(x, top + 1, 6, st(Blocks.GOLD_BLOCK));
        }
        Bati.kit(c, 7, top + 1, 6, Direction.SOUTH, "gemme_geante", Blocks.AMETHYST_BLOCK);
        for (int y = f2; y <= f2 + 6; y++)
        {
            c.set(X1 - 2, y, ZB + 1, Palettes.PIERRE.get());
        }
        c.set(X1 - 2, f2 + 7, ZB + 1, st(Blocks.CAMPFIRE).setValue(net.minecraft.world.level.block.CampfireBlock.LIT, true)
                                        .setValue(net.minecraft.world.level.block.CampfireBlock.SIGNAL_FIRE, false));
        // Over the door: the hanging gem sign and, on brackets, the gem
        Devanture.put(c, 7, yg + 5, ZF + 1, Direction.SOUTH, "joaillier");
        // Gems on quartz pedestals in the yard
        for (final int x : new int[] {3, 11})
        {
            c.set(x, yg + 1, ZF + 1, st(Blocks.QUARTZ_PILLAR));
            c.set(x, yg + 2, ZF + 1, st(Blocks.CHISELED_QUARTZ_BLOCK));
            Bati.kit(c, x, yg + 3, ZF + 1, Direction.SOUTH, "gemme_geante", Blocks.AMETHYST_BLOCK);
            Bati.streetLamp(c, x == 3 ? 1 : 13, yg + 1, ZF + 2);
        }
        for (final int[] pot : new int[][] {{5, ZF + 1}, {9, ZF + 1}, {5, ZF + 2}, {9, ZF + 2}})
        {
            Bati.pot(c, pot[0], yg + 1, pot[1], seed);
        }

        interior(c, site, yg, f1, f2, seed);
        Bati.retain(c, site, yg, seed);
        Bati.ramp(c, site, 6, 8, yg, seed);
        // The plot's gate on its edge, where the logical plan declares the door (the building stands back behind its yard)
        if (Portail.declared(site))
        {
            Portail.gate(site, c, Bati.near(7, Portail.declaredX(site)), 1, yg, p.door(), st(Blocks.STONE_BRICKS), Bati.PAVE_A.get(), st(Blocks.STONE_BRICK_WALL));
        }
    }

    /** A display window w wide from x, three high, with a gem set on a velvet plinth behind the pane. */
    private static void vitrine(final Canvas c, final int x, final int w, final int yg, final Palette p)
    {
        for (int i = 0; i < w; i++)
        {
            c.set(x + i, yg + 2, ZF, st(Blocks.GLASS));
            c.set(x + i, yg + 3, ZF, st(Blocks.GLASS));
            c.set(x + i, yg + 1, ZF, st(Blocks.QUARTZ_SLAB).setValue(net.minecraft.world.level.block.SlabBlock.TYPE, net.minecraft.world.level.block.state.properties.SlabType.TOP));
        }
        c.set(x, yg + 4, ZF, st(Blocks.GOLD_BLOCK));
        c.set(x + w - 1, yg + 4, ZF, st(Blocks.GOLD_BLOCK));
        for (int i = 0; i < w; i++)
        {
            c.set(x + i, yg + 1, ZF - 1, st(Blocks.RED_WOOL));
            c.set(x + i, yg + 2, ZF - 1, GEMS[(x + i) % GEMS.length].defaultBlockState());
        }
    }

    // ---------------------------------------------------------------- Interior

    private static void interior(final Canvas c, final Site site, final int yg, final int f1, final int f2, final long seed)
    {
        final int y = yg + 1;
        // The long glass counter: a case of gems under glass, the jeweller behind
        for (int x = 4; x <= 10; x++)
        {
            c.set(x, y, 6, st(Blocks.QUARTZ_BLOCK));
            // The jeweller's window stays open: a case two blocks high would hide him from every customer
            if (x < 6 || x > 8)
            {
                c.set(x, y + 1, 6, GEMS[x % GEMS.length].defaultBlockState());
                c.set(x, y + 2, 6, st(Blocks.GLASS));
            }
        }
        c.set(4, y + 1, 7, st(Blocks.RED_CARPET));
        site.vendor(7, y, 5, Direction.SOUTH, "joaillier");
        Spots.figurant(site, 7, y, 8, Direction.NORTH, "courtisan", "client-1");
        site.animal(9, y + 3, 6, "minecraft:cat", "chat");
        // The back wall: shelves of treasures in niches, a safe of iron
        for (int x = 3; x <= 11; x += 2)
        {
            c.set(x, y, ZB + 1, st(Blocks.QUARTZ_PILLAR));
            c.set(x, y + 1, ZB + 1, st(Blocks.SMOOTH_QUARTZ));
            c.set(x, y + 2, ZB + 1, GEMS[(x / 2) % GEMS.length].defaultBlockState());
            c.set(x, y + 3, ZB + 1, st(Blocks.GLASS));
        }
        c.set(2, y, 4, st(Blocks.IRON_BLOCK));
        c.set(2, y + 1, 4, st(Blocks.IRON_BLOCK));
        c.set(2, y, 5, st(Blocks.IRON_BLOCK));
        c.set(2, y + 1, 5, st(Blocks.IRON_BARS));
        // A red velvet carpet from the door to the counter and two armchairs
        for (int z = 7; z <= ZF - 1; z++)
        {
            if (z == ZF - 1)
            {
                continue;
            }
            for (int x = 6; x <= 8; x++)
            {
                c.set(x, y, z, st(Blocks.RED_CARPET));
            }
        }
        c.set(3, y, 9, Bati.stairs(Blocks.QUARTZ_STAIRS, Direction.WEST, false));
        c.set(11, y, 9, Bati.stairs(Blocks.QUARTZ_STAIRS, Direction.EAST, false));
        c.set(3, y, 10, st(Blocks.POTTED_BLUE_ORCHID));
        // Chandelier of crystals: amethyst on chains, candles
        Bati.hangLamp(c, 7, y + 3, 8, 1, Blocks.SOUL_LANTERN);
        c.set(7, y + 4, 8, st(Blocks.AMETHYST_BLOCK));
        for (final int x : new int[] {5, 9})
        {
            Bati.hangLamp(c, x, y + 3, 8, 1, Blocks.LANTERN);
        }
        // Stairs up along the west wall
        Brush.flight(c, X0 + 1, ZB + 1, yg, f1, Direction.SOUTH, Mat.of(Blocks.QUARTZ_STAIRS));
        // Upstairs: the goldsmith's bench, a table of tools, a bed
        final int u = f1 + 1;
        for (int x = 5; x <= 9; x++)
        {
            c.set(x, u, ZB + 1, st(Blocks.SPRUCE_PLANKS));
        }
        c.set(5, u + 1, ZB + 1, st(Blocks.ANVIL).setValue(net.minecraft.world.level.block.AnvilBlock.FACING, Direction.SOUTH));
        c.set(6, u + 1, ZB + 1, Bati.candle(Blocks.CANDLE, 2));
        c.set(7, u + 1, ZB + 1, st(Blocks.GOLD_BLOCK));
        c.set(8, u + 1, ZB + 1, st(Blocks.DIAMOND_BLOCK));
        c.set(9, u + 1, ZB + 1, st(Blocks.GRINDSTONE).setValue(net.minecraft.world.level.block.GrindstoneBlock.FACE,
          net.minecraft.world.level.block.state.properties.AttachFace.FLOOR));
        c.set(11, u, 4, st(Blocks.SMITHING_TABLE));
        c.set(11, u, 5, st(Blocks.FURNACE).setValue(net.minecraft.world.level.block.FurnaceBlock.FACING, Direction.WEST));
        Bati.table(c, 6, u, 8);
        Bati.chair(c, 5, u, 8, Direction.WEST);
        Bati.chair(c, 7, u, 8, Direction.EAST);
        c.set(11, u, 9, Bati.face(Blocks.RED_BED, Direction.NORTH).setValue(net.minecraft.world.level.block.BedBlock.PART,
          net.minecraft.world.level.block.state.properties.BedPart.FOOT));
        c.set(11, u, 8, Bati.face(Blocks.RED_BED, Direction.NORTH).setValue(net.minecraft.world.level.block.BedBlock.PART,
          net.minecraft.world.level.block.state.properties.BedPart.HEAD));
        Bati.hangLamp(c, 7, f2 - 3, 6, 1, Blocks.LANTERN);
        Bati.hangLamp(c, 7, f2 - 3, 9, 1, Blocks.LANTERN);
    }
}
