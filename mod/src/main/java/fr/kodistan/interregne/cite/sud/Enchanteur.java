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
 * The enchanter's house (n° 20): a narrow gothic house of dark stone with buttresses, a very steep slate roof and a
 * slim spire over its entrance tower, tall stained-glass windows and a great eye of glass on the tower. Ground floor: the
 * shop and, at the back, a chapel where an enchanting table stands in a ring of bookcases laid out so that it reaches
 * full power (usable by anyone); upstairs, the reading hall with a second table, lecterns and floating grimoires.
 * <p>
 * Plot frame: 14 × 18, door toward +z.
 */
public final class Enchanteur implements CiteStructure
{
    public static final String ID = "sud_enchanteur";

    private static final int X0 = 2;
    private static final int X1 = 11;
    private static final int ZB = 1;
    private static final int ZF = 10;
    private static final int TX0 = 5;
    private static final int TX1 = 8;
    private static final int TZ0 = 11;
    private static final int TZ1 = 14;

    private static final Block[] GLASS = {Blocks.BLUE_STAINED_GLASS_PANE, Blocks.PURPLE_STAINED_GLASS_PANE, Blocks.CYAN_STAINED_GLASS_PANE,
      Blocks.MAGENTA_STAINED_GLASS_PANE, Blocks.LIGHT_BLUE_STAINED_GLASS_PANE};

    @Override
    public int clearHeight()
    {
        return 44;
    }

    @Override
    public List<Sample> samples()
    {
        return List.of(new Sample("maison", 14, 18, 20));
    }

    @Override
    public void build(final Site site)
    {
        // Turned by the logical plan, the plot is 18 wide and 14 deep: the 14 x 18 house is centred on it and moved forward
        // so that its door is on the plot's edge, where the plan declares it; its yard and back garden fall off the plot
        final boolean declared = Portail.declared(site);
        final int dx = declared ? (site.width() - 14) / 2 : 0;
        final int dz = declared ? site.depth() - 1 - TZ1 : 0;
        final Canvas c = dx == 0 && dz == 0 ? site.canvas() : new Decale(site.canvas(), dx, dz, site.width(), site.depth(), Integer.MAX_VALUE);
        final long seed = site.seed();
        final int yg = site.ground(7 + dx, Math.min(17 + dz, site.depth() - 1));
        final int f1 = yg + 6;
        final int f2 = yg + 11;
        final Palette p = Palettes.PIERRE_NOBLE.withRoof(Palettes.ARDOISE).withDoor(Palettes.PORTE_SOMBRE);

        Bati.yard(c, 0, 0, 13, 17, yg, seed);
        garden(c, yg, seed);

        // Nave: dark stone, a timber band at each floor, buttresses along the flanks
        c.fill(X0, yg, ZB, X1, yg, ZF, Bati.PAVE_PLACE.get());
        for (final int[] w : new int[][] {{X0, ZF, X1, ZF}, {X0, ZB, X1, ZB}, {X0, ZB, X0, ZF}, {X1, ZB, X1, ZF}})
        {
            Brush.stoneWall(c, w[0], w[1], w[2], w[3], yg + 1, f2, p, seed);
            for (final int y : new int[] {f1, f2})
            {
                Brush.wall(c, w[0], w[1], w[2], w[3], y, y, p.timber().axis(w[0] == w[2] ? Direction.Axis.Z : Direction.Axis.X));
            }
        }
        for (final int y : new int[] {f1, f2})
        {
            c.fill(X0 + 1, y, ZB + 1, X1 - 1, y, ZF - 1, p.floor().get());
        }
        c.clear(X0 + 1, yg + 1, ZB + 1, X1 - 1, f1 - 1, ZF - 1);
        c.clear(X0 + 1, f1 + 1, ZB + 1, X1 - 1, f2 - 1, ZF - 1);
        for (final int z : new int[] {3, 6, 9})
        {
            buttress(c, X0 - 1, z, Direction.WEST, yg, f1);
            buttress(c, X1 + 1, z, Direction.EAST, yg, f1);
        }
        // Windows: tall pointed, in colours, two storeys
        for (final int z : new int[] {3, 6})
        {
            pointed(c, X0, z, Direction.WEST, yg + 2, 3, z);
            pointed(c, X1, z, Direction.EAST, yg + 2, 3, z + 1);
            pointed(c, X0, z, Direction.WEST, f1 + 2, 3, z + 2);
            pointed(c, X1, z, Direction.EAST, f1 + 2, 3, z + 3);
        }
        pointed(c, 5, ZB, Direction.NORTH, f1 + 2, 3, 2);
        pointed(c, 8, ZB, Direction.NORTH, f1 + 2, 3, 0);
        pointed(c, 5, ZB, Direction.NORTH, yg + 2, 3, 1);
        pointed(c, 8, ZB, Direction.NORTH, yg + 2, 3, 3);

        // The steep slate roof, its gables of stone
        Brush.roof(c, X0, ZB, X1, ZF, f2, RoofKind.PIGNON_Z, 1, 2, p.roof(), p.base());
        // Gable windows
        for (final int z : new int[] {ZB, ZF})
        {
            for (int y = f2 + 2; y <= f2 + 6; y++)
            {
                if (c.get(6, y, z).is(p.base().get().getBlock()) && c.get(7, y, z).is(p.base().get().getBlock()))
                {
                    c.set(6, y, z, st(y == f2 + 6 ? Blocks.PURPLE_STAINED_GLASS_PANE : Blocks.CYAN_STAINED_GLASS_PANE));
                    c.set(7, y, z, st(y == f2 + 6 ? Blocks.PURPLE_STAINED_GLASS_PANE : Blocks.BLUE_STAINED_GLASS_PANE));
                }
            }
        }
        // Rooftop chimney
        for (int y = f2 + 1; y <= f2 + 13; y++)
        {
            c.set(X0 + 1, y, ZB + 2, Palettes.PIERRE.get());
        }
        c.set(X0 + 1, f2 + 14, ZB + 2, st(Blocks.CAMPFIRE).setValue(net.minecraft.world.level.block.CampfireBlock.LIT, true)
                                         .setValue(net.minecraft.world.level.block.CampfireBlock.SIGNAL_FIRE, false));

        tower(c, site, yg, f1, f2, p, seed);
        if (dz < 0)
        {
            // The sign in front of the tower would hang over the street: it goes on the nave's front, beside the tower
            Devanture.put(c, X0 + 1, yg + 5, ZF + 1, Direction.SOUTH, "enchanteur");
        }
        interior(c, site, yg, f1, f2, seed, dx, dz);
        // The plot's own retaining wall and steps, in the plot's frame
        Bati.retain(site.canvas(), site, yg, seed);
        Bati.ramp(site.canvas(), site, 5 + dx, 8 + dx, yg, seed);
    }

    private static void garden(final Canvas c, final int yg, final long seed)
    {
        for (int x = 0; x < 14; x++)
        {
            for (int z = 0; z < 18; z++)
            {
                final boolean edge = z <= 0 || x == 0 || x == 13 || (z >= TZ0 - 1 && (x <= 3 || x >= 10));
                if (edge && Brush.noise(seed + 4, x, yg, z) < 0.6)
                {
                    c.set(x, yg, z, st(Blocks.GRASS_BLOCK));
                    c.set(x, yg + 1, z, Brush.noise(seed, x, yg, z) < 0.5 ? st(Blocks.ALLIUM) : Brush.noise(seed, x, yg, z) < 0.7 ? st(Blocks.AZURE_BLUET) : st(Blocks.SHORT_GRASS));
                }
            }
        }
        // Two dark yews by the gate, clipped into cones
        for (final int x : new int[] {2, 11})
        {
            for (int y = 1; y <= 3; y++)
            {
                final int w = y == 1 ? 1 : y == 2 ? 1 : 0;
                for (int dx = -w; dx <= w; dx++)
                {
                    for (int dz = -w; dz <= w; dz++)
                    {
                        c.set(x + dx, yg + y, 13 + dz, st(Blocks.SPRUCE_LEAVES).setValue(net.minecraft.world.level.block.LeavesBlock.PERSISTENT, true));
                    }
                }
            }
            c.set(x, yg + 4, 13, st(Blocks.SPRUCE_LEAVES).setValue(net.minecraft.world.level.block.LeavesBlock.PERSISTENT, true));
        }
    }

    /** A buttress against a flank: a pilaster of stone with a sloped cap, one block out. */
    private static void buttress(final Canvas c, final int x, final int z, final Direction out, final int yg, final int top)
    {
        for (int y = yg; y <= top; y++)
        {
            c.set(x, y, z, y < top ? st(Blocks.STONE_BRICKS) : Bati.stairs(Blocks.STONE_BRICK_STAIRS, out.getOpposite(), false));
        }
        c.set(x, yg, z, st(Blocks.MOSSY_STONE_BRICKS));
    }

    /**
     * A pointed window in a wall facing {@code out}, two wide starting at the wall cell (x, z) and the next one along the
     * wall, h tall, its head cut like an arch.
     */
    private static void pointed(final Canvas c, final int x, final int z, final Direction out, final int y, final int h, final int colour)
    {
        final int[] a = Brush.alongOf(out);
        for (int i = 0; i < 2; i++)
        {
            for (int j = 0; j < h; j++)
            {
                c.set(x + a[0] * i, y + j, z + a[1] * i, st(GLASS[(colour + j) % GLASS.length]));
            }
            // Arch head: upside-down stairs, the lower step on the outer side
            final Direction along = a[0] != 0 ? (i == 0 ? Direction.WEST : Direction.EAST) : (i == 0 ? Direction.NORTH : Direction.SOUTH);
            c.set(x + a[0] * i, y + h, z + a[1] * i, Bati.stairs(Blocks.STONE_BRICK_STAIRS, along, true));
        }
        // A sill of stone under it
        for (int i = 0; i < 2; i++)
        {
            c.setIfAir(x + a[0] * i + out.getStepX(), y - 1, z + a[1] * i + out.getStepZ(), Bati.slab(Blocks.STONE_BRICK_SLAB, true));
        }
    }

    // ---------------------------------------------------------------- Entrance tower and spire

    private static void tower(final Canvas c, final Site site, final int yg, final int f1, final int f2, final Palette p, final long seed)
    {
        final int topShaft = f2 + 11;
        for (int x = TX0; x <= TX1; x++)
        {
            for (int z = TZ0; z <= TZ1; z++)
            {
                final boolean edge = x == TX0 || x == TX1 || z == TZ1;
                if (!edge && z != TZ0)
                {
                    continue;
                }
                if (z == TZ0 && x != TX0 && x != TX1)
                {
                    // The tower opens onto the nave: a wide arch in the nave wall
                    continue;
                }
                for (int y = yg + 1; y <= topShaft; y++)
                {
                    final boolean corner = (x == TX0 || x == TX1) && (z == TZ1);
                    c.set(x, y, z, corner && (y - yg) % 2 == 0 ? p.trim().get() : Brush.noise(seed, x, y, z) < 0.22 ? p.baseAlt().get() : p.base().get());
                }
            }
        }
        // Floors, beams at storeys, walkable inside up to the nave
        c.fill(TX0 + 1, yg, TZ0, TX1 - 1, yg, TZ1 - 1, Bati.PAVE_PLACE.get());
        c.clear(TX0 + 1, yg + 1, TZ0, TX1 - 1, yg + 6, TZ1 - 1);
        c.clear(TX0 + 1, yg + 1, ZF, TX1 - 1, yg + 5, ZF);
        c.fill(TX0 + 1, yg + 6, TZ0, TX1 - 1, yg + 6, TZ1 - 1, p.floor().get());
        for (int y = yg + 5; y <= topShaft; y += 5)
        {
            for (int x = TX0; x <= TX1; x++)
            {
                c.set(x, y, TZ1, p.timber().axis(Direction.Axis.X));
            }
        }
        // Door: double, with a pointed stone arch and a big book sign over it
        Brush.door(c, 6, yg + 1, TZ1, Direction.SOUTH, p.door(), true);
        Brush.door(c, 7, yg + 1, TZ1, Direction.SOUTH, p.door(), false);
        c.set(6, yg + 3, TZ1, Bati.stairs(Blocks.STONE_BRICK_STAIRS, Direction.WEST, true));
        c.set(7, yg + 3, TZ1, Bati.stairs(Blocks.STONE_BRICK_STAIRS, Direction.EAST, true));
        Devanture.put(c, 7, yg + 5, TZ1 + 1, Direction.SOUTH, "enchanteur");
        // The great eye: a rosette of coloured glass with a golden heart, high on the tower
        final int ey = f2 + 3;
        final Block[][] eye = {
          {Blocks.AIR, Blocks.PURPLE_STAINED_GLASS, Blocks.PURPLE_STAINED_GLASS, Blocks.AIR},
          {Blocks.PURPLE_STAINED_GLASS, Blocks.YELLOW_STAINED_GLASS, Blocks.YELLOW_STAINED_GLASS, Blocks.PURPLE_STAINED_GLASS},
          {Blocks.PURPLE_STAINED_GLASS, Blocks.YELLOW_STAINED_GLASS, Blocks.YELLOW_STAINED_GLASS, Blocks.PURPLE_STAINED_GLASS},
          {Blocks.AIR, Blocks.PURPLE_STAINED_GLASS, Blocks.PURPLE_STAINED_GLASS, Blocks.AIR}};
        for (int j = 0; j < 4; j++)
        {
            for (int i = 0; i < 4; i++)
            {
                if (eye[j][i] != Blocks.AIR)
                {
                    c.set(TX0 + i, ey + 3 - j, TZ1, st(eye[j][i]));
                }
            }
        }
        c.set(TX0, ey + 4, TZ1 + 1, st(Blocks.AIR));
        // Slit windows above and a belfry with open arches
        for (final int y : new int[] {yg + 8, f2 + 7})
        {
            c.set(6, y, TZ1, st(Blocks.CYAN_STAINED_GLASS_PANE));
            c.set(7, y, TZ1, st(Blocks.CYAN_STAINED_GLASS_PANE));
            c.set(6, y + 1, TZ1, st(Blocks.BLUE_STAINED_GLASS_PANE));
            c.set(7, y + 1, TZ1, st(Blocks.BLUE_STAINED_GLASS_PANE));
        }
        for (int z = TZ0 + 1; z <= TZ1 - 1; z++)
        {
            c.set(TX0, f2 + 8, z, st(Blocks.AIR));
            c.set(TX1, f2 + 8, z, st(Blocks.AIR));
            c.set(TX0, f2 + 9, z, st(Blocks.AIR));
            c.set(TX1, f2 + 9, z, st(Blocks.AIR));
        }
        // Gargoyles: stone brick stairs jutting from the corners under the belfry
        for (final int x : new int[] {TX0, TX1})
        {
            final Direction d = x == TX0 ? Direction.WEST : Direction.EAST;
            c.set(x + d.getStepX(), f2 + 5, TZ1, Bati.stairs(Blocks.STONE_BRICK_STAIRS, d.getOpposite(), true));
            c.set(x, f2 + 5, TZ1 + 1, Bati.stairs(Blocks.STONE_BRICK_STAIRS, Direction.NORTH, true));
        }
        // The spire: a dark slate pyramid, then a rod and a gilded weathervane
        final int top = Brush.roof(c, TX0, TZ0 + 1, TX1, TZ1, topShaft + 1, RoofKind.CROUPE, 1, 2, p.roof(), null);
        Bati.solidify(c, TX0 - 1, TZ0, TX1 + 1, TZ1 + 1, topShaft + 1, top, Palettes.ARDOISE.full().get());
        for (int y = top - 2; y <= top; y++)
        {
            c.set(6, y, TZ0 + 2, Palettes.ARDOISE.full().get());
            c.set(7, y, TZ0 + 2, Palettes.ARDOISE.full().get());
        }
        c.set(6, top + 1, TZ0 + 2, st(Blocks.GOLD_BLOCK));
        c.set(6, top + 2, TZ0 + 2, st(Blocks.LIGHTNING_ROD));
        c.set(6, top + 3, TZ0 + 2, Bati.GIROUETTE.get());
    }

    // ---------------------------------------------------------------- Interior

    private static void interior(final Canvas c, final Site site, final int yg, final int f1, final int f2, final long seed, final int dx, final int dz)
    {
        final int y = yg + 1;
        // The counter and the shopkeeper, between the chapel and the arch of the tower
        for (int x = 4; x <= 9; x++)
        {
            c.set(x, y, 8, st(Blocks.DARK_OAK_PLANKS));
            c.set(x, y + 1, 8, Bati.slab(Blocks.DARK_OAK_SLAB, false));
        }
        c.set(4, y + 1, 8, Bati.candle(Blocks.PURPLE_CANDLE, 3));
        c.set(9, y + 1, 8, Bati.candle(Blocks.PURPLE_CANDLE, 2));
        Bati.kit(c, 6, y + 1, 8, Direction.SOUTH, "livre_flottant", Blocks.CHISELED_BOOKSHELF);
        Bati.kit(c, 7, y + 1, 8, Direction.SOUTH, "livre_flottant", Blocks.CHISELED_BOOKSHELF);
        site.vendor(6 + dx, y, 7 + dz, Direction.SOUTH, "enchanteur");
        Spots.figurant(site, 6 + dx, y, 10 + dz, Direction.NORTH, "passante", "client-1");
        site.animal(8 + dx, y + 2, 8 + dz, "minecraft:cat", "chat");
        // The chapel: an enchanting table at (6, 4) in a ring of bookcases two cells away on two levels, open toward the shop
        chapel(c, 6, y, 4, X0 + 1, X1 - 1, ZB + 1);
        // Shelves along the west flank
        for (final int z : new int[] {6, 7, 8, 9})
        {
            c.set(X0 + 1, y, z, st(Blocks.BOOKSHELF));
            c.set(X0 + 1, y + 1, z, st(Blocks.BOOKSHELF));
            c.set(X0 + 1, y + 2, z, st(Blocks.CHISELED_BOOKSHELF));
        }
        // Stairs up along the east wall, soul-lantern light
        Brush.flight(c, X1 - 1, ZB + 1, yg, f1, Direction.SOUTH, Mat.of(Blocks.DARK_OAK_STAIRS));
        Bati.hangLamp(c, 6, yg + 4, 6, 1, Blocks.SOUL_LANTERN);
        Bati.hangLamp(c, 8, yg + 4, 9, 1, Blocks.SOUL_LANTERN);
        // The tower's ground floor: a reading corner
        c.set(TX0 + 1, y, TZ0 + 1, st(Blocks.LECTERN).setValue(net.minecraft.world.level.block.LecternBlock.FACING, Direction.NORTH));
        c.set(TX1 - 1, y, TZ0 + 1, st(Blocks.POTTED_AZURE_BLUET));

        // Upstairs: the reading hall
        final int u = f1 + 1;
        chapel(c, 6, u, 4, X0 + 1, X1 - 1, ZB + 1);
        for (final int z : new int[] {6, 7, 8, 9})
        {
            c.set(X0 + 1, u, z, st(Blocks.BOOKSHELF));
            c.set(X0 + 1, u + 1, z, st(Blocks.BOOKSHELF));
            c.set(X0 + 1, u + 2, z, st(Blocks.BOOKSHELF));
        }
        c.set(X1 - 1, u, 9, st(Blocks.LECTERN).setValue(net.minecraft.world.level.block.LecternBlock.FACING, Direction.WEST));
        Bati.kit(c, X1 - 1, u + 1, 9, Direction.WEST, "livre_flottant", Blocks.CHISELED_BOOKSHELF);
        Bati.table(c, 6, u, 8);
        Bati.table(c, 7, u, 8);
        Bati.chair(c, 6, u, 9, Direction.SOUTH);
        Bati.chair(c, 7, u, 9, Direction.SOUTH);
        Bati.hangLamp(c, 6, f2 - 3, 7, 1, Blocks.SOUL_LANTERN);
        Bati.hangLamp(c, 8, f2 - 3, 9, 1, Blocks.SOUL_LANTERN);
    }

    /**
     * An enchanting table at (x, y, z) in a ring of bookcases (two levels) at distance two, leaving the middle of the
     * south side open to walk in; only the cells inside the room are drawn.
     */
    private static void chapel(final Canvas c, final int x, final int y, final int z, final int minX, final int maxX, final int minZ)
    {
        c.set(x, y, z, st(Blocks.ENCHANTING_TABLE));
        for (int dx = -2; dx <= 2; dx++)
        {
            for (int dz = -2; dz <= 2; dz++)
            {
                if (Math.max(Math.abs(dx), Math.abs(dz)) != 2)
                {
                    continue;
                }
                if (dz == 2 && Math.abs(dx) <= 1)
                {
                    continue;
                }
                final int sx = x + dx;
                final int sz = z + dz;
                if (sx < minX || sx > maxX || sz < minZ)
                {
                    continue;
                }
                c.set(sx, y, sz, st(Blocks.BOOKSHELF));
                c.set(sx, y + 1, sz, st(Blocks.BOOKSHELF));
            }
        }
        // Candles on top of the bookcases, never inside the ring's open middle
        c.set(x - 2, y + 2, z - 2, Bati.candle(Blocks.PURPLE_CANDLE, 3));
        c.set(x + 2, y + 2, z - 2, Bati.candle(Blocks.PURPLE_CANDLE, 3));
        c.set(x, y + 2, z - 2, Bati.candle(Blocks.PURPLE_CANDLE, 2));    }
}
