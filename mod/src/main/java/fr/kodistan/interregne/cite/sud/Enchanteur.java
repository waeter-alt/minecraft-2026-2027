package fr.kodistan.interregne.cite.sud;

import fr.kodistan.interregne.cite.build.Brush;
import fr.kodistan.interregne.cite.build.Devanture;
import fr.kodistan.interregne.cite.build.Geant;
import fr.kodistan.interregne.cite.build.Brush.RoofKind;
import fr.kodistan.interregne.cite.build.Canvas;
import fr.kodistan.interregne.cite.build.CiteStructure;
import fr.kodistan.interregne.cite.build.Mat;
import fr.kodistan.interregne.cite.build.Palette;
import fr.kodistan.interregne.cite.build.Palettes;
import fr.kodistan.interregne.cite.build.Site;
import fr.kodistan.interregne.cite.build.Spots;
import fr.kodistan.interregne.cite.kit.FoyerBlock;
import net.minecraft.core.Direction;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;

import java.util.List;

import static fr.kodistan.interregne.cite.sud.Bati.st;

/**
 * The enchanter's house (n° 20, concept 9): a narrow, tall house of night-blue plaster under a steep slate roof, its gable
 * on the street, a gilded cornice, tall stained-glass windows. A parchment rolled top and bottom covers the top of the
 * front (in place of the giant book, Duncan 2026-12-12), enchantment glyphs rising before it; under it the shop's sign,
 * then the door of 4 × 4 in the middle. Ground floor:
 * the shop and, at the back, a chapel where an enchanting table stands in a ring of bookcases laid out so that it reaches
 * full power (usable by anyone); upstairs, the reading hall with a second table, lecterns and floating grimoires.
 * <p>
 * House frame: 14 × 18, the house x 1…12, z 1…10, its door on the front wall toward +z.
 */
public final class Enchanteur implements CiteStructure
{
    public static final String ID = "sud_enchanteur";

    private static final int X0 = 1;
    private static final int X1 = 12;
    private static final int ZB = 1;
    private static final int ZF = 10;
    /** The door's wicket: two leaves at x 6 and 7, in a bay of 4 × 4 (x 5…8). */
    private static final int DOOR_X = 6;

    private static final Block[] GLASS = {Blocks.BLUE_STAINED_GLASS_PANE, Blocks.PURPLE_STAINED_GLASS_PANE, Blocks.CYAN_STAINED_GLASS_PANE,
      Blocks.MAGENTA_STAINED_GLASS_PANE, Blocks.LIGHT_BLUE_STAINED_GLASS_PANE};

    @Override
    public int clearHeight()
    {
        return 44;
    }

    @Override
    public Baie baie()
    {
        return new Baie(4, 4);
    }

    @Override
    public List<Sample> samples()
    {
        return List.of(new Sample("maison", 14, 18, 20));
    }

    @Override
    public void build(final Site site)
    {
        // Turned by the logical plan, the plot is 18 wide and 14 deep: the house is centred on it and moved so that its
        // door is where the plan declares the building's door (porte_batiment); its back garden falls off the plot
        final boolean declared = site.porteDeclaree();
        final int[] door = declared ? site.porteBatiment() : null;
        final int dx = declared ? (site.width() - 14) / 2 : 0;
        final int dz = door != null ? door[1] - ZF : declared ? site.depth() - 5 - ZF : 0;
        final Canvas c = dx == 0 && dz == 0 ? site.canvas() : new Decale(site.canvas(), dx, dz, site.width(), site.depth(), Integer.MAX_VALUE);
        final long seed = site.seed();
        final int yg = site.ground(7 + dx, Math.min(17 + dz, site.depth() - 1));
        final int f1 = yg + 7;
        final int f2 = yg + 16;
        final Palette p = Palettes.PIERRE_NOBLE.withRoof(Palettes.ARDOISE).withDoor(Palettes.PORTE_SOMBRE);
        final Mat bleu = Mat.kit("crepi_bleu_nuit", Blocks.BLUE_TERRACOTTA);
        final Mat laiton = Mat.kit("poutre_laiton", Blocks.GOLD_BLOCK);

        Bati.yard(c, 0, 0, 13, 17, yg, seed);
        garden(c, yg, seed);

        // Walls: a stone foot, night-blue plaster, a gilded cornice under the eaves
        c.fill(X0, yg, ZB, X1, yg, ZF, Bati.PAVE_PLACE.get());
        for (final int[] w : new int[][] {{X0, ZF, X1, ZF}, {X0, ZB, X1, ZB}, {X0, ZB, X0, ZF}, {X1, ZB, X1, ZF}})
        {
            Brush.wall(c, w[0], w[1], w[2], w[3], yg + 1, yg + 1, p.base().get());
            Brush.wall(c, w[0], w[1], w[2], w[3], yg + 2, f2 - 1, bleu.get());
            Brush.wall(c, w[0], w[1], w[2], w[3], f2, f2, laiton.axis(w[0] == w[2] ? Direction.Axis.Z : Direction.Axis.X));
        }
        for (final int y : new int[] {f1, f2})
        {
            c.fill(X0 + 1, y, ZB + 1, X1 - 1, y, ZF - 1, p.floor().get());
        }
        c.clear(X0 + 1, yg + 1, ZB + 1, X1 - 1, f1 - 1, ZF - 1);
        c.clear(X0 + 1, f1 + 1, ZB + 1, X1 - 1, f2 - 1, ZF - 1);
        // Windows: tall pointed, in colours, on the flanks and the back; low ones either side of the door
        for (final int z : new int[] {3, 6})
        {
            pointed(c, X0, z, Direction.WEST, yg + 2, 3, z);
            pointed(c, X1, z, Direction.EAST, yg + 2, 3, z + 1);
            pointed(c, X0, z, Direction.WEST, f1 + 2, 5, z + 2);
            pointed(c, X1, z, Direction.EAST, f1 + 2, 5, z + 3);
        }
        pointed(c, 4, ZB, Direction.NORTH, f1 + 2, 5, 2);
        pointed(c, 8, ZB, Direction.NORTH, f1 + 2, 5, 0);
        pointed(c, 4, ZB, Direction.NORTH, yg + 2, 3, 1);
        pointed(c, 8, ZB, Direction.NORTH, yg + 2, 3, 3);
        pointed(c, X0 + 1, ZF, Direction.SOUTH, yg + 2, 2, 4);
        pointed(c, X1 - 2, ZF, Direction.SOUTH, yg + 2, 2, 2);

        // The steep slate roof, its gable on the street
        Brush.roof(c, X0, ZB, X1, ZF, f2, RoofKind.PIGNON_Z, 1, 2, p.roof(), bleu);
        for (final int z : new int[] {ZB, ZF})
        {
            for (int y = f2 + 2; y <= f2 + 6; y++)
            {
                if (c.get(6, y, z).is(bleu.get().getBlock()) && c.get(7, y, z).is(bleu.get().getBlock()))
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

        front(c, p, yg);
        interior(c, site, yg, f1, f2, seed, dx, dz);
        // The plot's own retaining wall and steps, in the plot's frame
        Bati.retain(site.canvas(), site, yg, seed);
        Bati.ramp(site.canvas(), site, 5 + dx, 8 + dx, yg, seed);
    }

    /**
     * The front (concept 9): the building's only door, a bay of 4 × 4 in the middle (fixed leaves round a wicket of two
     * leaves), the shop's sign just over it, then the parchment sign over the top of the front, glyphs rising before it.
     */
    private static void front(final Canvas c, final Palette p, final int yg)
    {
        c.clear(DOOR_X - 1, yg + 1, ZF, DOOR_X + 2, yg + 4, ZF);
        Geant.put(c, "vantail_bois_4x4", DOOR_X, yg + 1, ZF, Direction.SOUTH);
        Brush.doubleDoor(c, DOOR_X, yg + 1, ZF, Direction.SOUTH, p.door());
        Devanture.put(c, DOOR_X, yg + 6, ZF + 1, Direction.SOUTH, "enchanteur");
        Geant.put(c, EnseigneEnchanteur.ID, DOOR_X, yg + 8, ZF + 1, Direction.SOUTH);
        foyer(c, 3, yg + 12, ZF + 3);
        foyer(c, 10, yg + 13, ZF + 3);
        // Lanterns either side of the door
        for (final int x : new int[] {DOOR_X - 2, DOOR_X + 3})
        {
            Brush.wallLantern(c, x, yg + 2, ZF, Direction.SOUTH, p);
        }
    }

    /** Enchantment glyphs ({@code foyer_effets}, invisible), nothing where the kit is absent. */
    private static void foyer(final Canvas c, final int x, final int y, final int z)
    {
        final BlockState s = Mat.kit(FoyerBlock.ID, Blocks.AIR).get();
        c.set(x, y, z, s.getBlock() instanceof FoyerBlock ? s.setValue(FoyerBlock.EFFET, FoyerBlock.Effet.ENCHANTEMENT) : s);
    }

    private static void garden(final Canvas c, final int yg, final long seed)
    {
        for (int x = 0; x < 14; x++)
        {
            for (int z = 0; z < 18; z++)
            {
                final boolean edge = z <= 0 || x == 0 || x == 13 || (z > ZF && (x <= 3 || x >= 10));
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
        Spots.figurant(site, 5 + dx, y, 9 + dz, Direction.NORTH, "passante", "client-1");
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
        Bati.hangLamp(c, 6, f1 - 3, 6, 2, Blocks.SOUL_LANTERN);
        Bati.hangLamp(c, 8, f1 - 3, 9, 2, Blocks.SOUL_LANTERN);
        c.set(X1 - 1, y, ZF - 1, st(Blocks.POTTED_AZURE_BLUET));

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
        Bati.hangLamp(c, 6, f2 - 3, 7, 2, Blocks.SOUL_LANTERN);
        Bati.hangLamp(c, 8, f2 - 3, 9, 2, Blocks.SOUL_LANTERN);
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
