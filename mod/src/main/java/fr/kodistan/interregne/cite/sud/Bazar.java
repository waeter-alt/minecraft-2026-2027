package fr.kodistan.interregne.cite.sud;

import fr.kodistan.interregne.cite.build.Brush;
import fr.kodistan.interregne.cite.build.Devanture;
import fr.kodistan.interregne.cite.build.Brush.RoofKind;
import fr.kodistan.interregne.cite.build.Brush.Timber;
import fr.kodistan.interregne.cite.build.Canvas;
import fr.kodistan.interregne.cite.build.CiteStructure;
import fr.kodistan.interregne.cite.build.Mat;
import fr.kodistan.interregne.cite.build.Palette;
import fr.kodistan.interregne.cite.build.Palette.Roof;
import fr.kodistan.interregne.cite.build.Palettes;
import fr.kodistan.interregne.cite.build.Site;
import fr.kodistan.interregne.cite.build.Spots;
import net.minecraft.core.Direction;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;

import java.util.List;

import static fr.kodistan.interregne.cite.sud.Bati.st;

/**
 * The bazaar (n° 22): a tall crowded house with an orange roof and a square corner tower, awnings striped red, blue and
 * green over its windows, and a front yard full of market stalls piled with crates, barrels and sacks. Inside, every
 * wall is shelved and every beam hung with goods; the merchant stands behind a heavy counter.
 * <p>
 * Plot frame: 20 × 25. The house on the left (x 1…11), the tower at the front right (x 12…16), the yard in front (z 15…24).
 */
public final class Bazar implements CiteStructure
{
    public static final String ID = "sud_bazar";

    private static final Roof ORANGE = new Roof(Mat.of(Blocks.ACACIA_STAIRS), Mat.of(Blocks.ACACIA_SLAB), Mat.of(Blocks.ACACIA_PLANKS));

    private static final int X0 = 1;
    private static final int X1 = 10;
    private static final int ZB = 3;
    private static final int ZF = 14;
    private static final int TX0 = 11;
    private static final int TX1 = 15;
    private static final int TZ0 = 10;

    private static final Block[] AWNING = {Blocks.RED_WOOL, Blocks.WHITE_WOOL};

    @Override
    public int clearHeight()
    {
        return 34;
    }

    @Override
    public List<Sample> samples()
    {
        return List.of(new Sample("bazar", 20, 25, 22));
    }

    @Override
    public void build(final Site site)
    {
        final Canvas c = site.canvas();
        final long seed = site.seed();
        final int yg = site.ground(6, ZF);
        final int f1 = yg + 5;
        final int f2 = yg + 9;
        final int f3 = yg + 13;
        final Palette p = Palettes.COLOMBAGES.withRoof(ORANGE).withPlaster(Palettes.CREPI_OCRE).withTimber(Palettes.COLOMBAGE_BRUN).withShutter(Palettes.VOLET_VERT);

        Bati.yard(c, 0, 0, 19, 24, yg, seed);
        for (int x = 0; x < 20; x++)
        {
            for (int z = 0; z < ZB; z++)
            {
                if (Brush.noise(seed + 4, x, yg, z) < 0.6)
                {
                    Bati.flowerPatch(c, x, yg, z, seed);
                }
            }
        }

        // House: a half-timbered ground floor with big shop windows, two storeys above
        c.fill(X0, yg, ZB, X1, yg, ZF, p.base().get());
        for (final int[] w : new int[][] {{X0, ZF, X1, ZF}, {X0, ZB, X1, ZB}, {X0, ZB, X0, ZF}, {X1, ZB, X1, ZF}})
        {
            Brush.stoneWall(c, w[0], w[1], w[2], w[3], yg + 1, yg + 1, p, seed);
            Brush.timberWall(c, w[0], w[1], w[2], w[3], yg + 2, f1, Timber.POTEAUX, p);
            Brush.timberWall(c, w[0], w[1], w[2], w[3], f1, f2, Timber.CHEVRONS, p);
            Brush.timberWall(c, w[0], w[1], w[2], w[3], f2, f3, Timber.CROIX, p);
        }
        for (final int y : new int[] {yg, f1, f2, f3})
        {
            c.fill(X0 + 1, y, ZB + 1, X1 - 1, y, ZF - 1, y == yg ? Bati.PAVE_PLACE.get() : p.floor().get());
        }
        c.clear(X0 + 1, yg + 1, ZB + 1, X1 - 1, f1 - 1, ZF - 1);
        c.clear(X0 + 1, f1 + 1, ZB + 1, X1 - 1, f2 - 1, ZF - 1);
        c.clear(X0 + 1, f2 + 1, ZB + 1, X1 - 1, f3 - 1, ZF - 1);

        // Openings: double door, wide shop windows with flower boxes and awnings, many windows above
        Brush.door(c, 5, yg + 1, ZF, Direction.SOUTH, p.door(), true);
        Brush.door(c, 6, yg + 1, ZF, Direction.SOUTH, p.door(), false);
        for (final int x : new int[] {2, 8})
        {
            Brush.window(c, x, yg + 2, ZF, 2, 2, Direction.SOUTH, p, true, false);
        }
        for (final int y : new int[] {f1 + 1, f2 + 1})
        {
            for (final int x : new int[] {2, 5, 8})
            {
                Brush.window(c, x, y, ZF, 2, 2, Direction.SOUTH, p, true, y == f1 + 1);
            }
            for (final int z : new int[] {6, 10})
            {
                Brush.window(c, X0, y, z, 1, 2, Direction.WEST, p, true, false);
            }
            Brush.window(c, 4, y, ZB, 2, 2, Direction.NORTH, p, true, false);
            Brush.window(c, 8, y, ZB, 2, 2, Direction.NORTH, p, true, false);
        }
        for (final int z : new int[] {6, 10})
        {
            Brush.window(c, X0, yg + 2, z, 1, 2, Direction.WEST, p, true, false);
        }
        // Awnings over the ground-floor windows and the door
        for (int x = 2; x <= 10; x++)
        {
            final String id = x < 5 ? "auvent_raye_rouge" : x > 6 ? (x < 9 ? "auvent_raye_bleu" : "auvent_raye_vert") : "auvent_raye_rouge";
            Bati.kit(c, x, yg + 4, ZF + 1, Direction.SOUTH, id, Blocks.RED_WOOL);
        }
        Devanture.put(c, 12, yg + 4, ZF + 1, Direction.SOUTH, "bazar");

        // Orange roof, ridge along the house, a cross gable of hay hoist over the door
        Brush.roof(c, X0, ZB, X1, ZF, f3, RoofKind.PIGNON_X, 1, 1, ORANGE, p.plaster());
        for (int y = f3 + 1; y < f3 + 4; y++)
        {
            for (final int gx : new int[] {X0, X1})
            {
                if (c.get(gx, y, 8).is(p.plaster().get().getBlock()))
                {
                    c.set(gx, y, 8, y == f3 + 2 ? p.window().get() : p.timber().axis(Direction.Axis.Y));
                }
            }
        }
        for (int y = f3; y <= f3 + 7; y++)
        {
            c.set(X0 + 2, y, ZB + 1, Palettes.CHEMINEE.get());
        }
        c.set(X0 + 2, f3 + 8, ZB + 1, st(Blocks.CAMPFIRE).setValue(net.minecraft.world.level.block.CampfireBlock.LIT, true)
                                        .setValue(net.minecraft.world.level.block.CampfireBlock.SIGNAL_FIRE, false));

        tower(c, yg, f1, f2, f3, p, seed);
        interior(c, site, yg, f1, f2, f3, p, seed);
        stalls(c, yg, seed);
        Bati.retain(c, site, yg, seed);
        Bati.ramp(c, site, 5, 7, yg, seed);
        Bati.ramp(c, site, 12, 14, yg, seed);
        // The plot's gate on its edge, where the logical plan declares the door (the building stands back behind its yard)
        if (Portail.declared(site))
        {
            Portail.gate(site, c, Portail.declaredX(site), 1, yg, p.door(), p.timber().axis(Direction.Axis.Y), Bati.PAVE_A.get(), st(Blocks.SPRUCE_FENCE));
        }
    }

    // ---------------------------------------------------------------- Corner tower

    private static void tower(final Canvas c, final int yg, final int f1, final int f2, final int f3, final Palette p, final long seed)
    {
        final int top = f3 + 4;
        for (int x = TX0; x <= TX1; x++)
        {
            for (int z = TZ0; z <= ZF; z++)
            {
                if (x != TX0 && x != TX1 && z != TZ0 && z != ZF)
                {
                    continue;
                }
                for (int y = yg + 1; y <= top; y++)
                {
                    final boolean corner = (x == TX0 || x == TX1) && (z == TZ0 || z == ZF);
                    c.set(x, y, z, y <= yg + 2 ? p.base().get() : corner ? p.timber().axis(Direction.Axis.Y) : y == f1 || y == f2 || y == f3 ? p.timber().axis(
                      x == TX0 || x == TX1 ? Direction.Axis.Z : Direction.Axis.X) : p.plaster().get());
                }
            }
        }
        // The house wall is the tower's west wall, with an arch through it on the ground floor
        c.clear(X1, yg + 1, 12, TX0, yg + 3, 12);
        c.fill(TX0 + 1, yg, TZ0 + 1, TX1 - 1, yg, ZF - 1, Bati.PAVE_PLACE.get());
        for (final int y : new int[] {f1, f2, f3})
        {
            c.fill(TX0 + 1, y, TZ0 + 1, TX1 - 1, y, ZF - 1, p.floor().get());
        }
        c.clear(TX0 + 1, yg + 1, TZ0 + 1, TX1 - 1, f1 - 1, ZF - 1);
        // A ladder up the east wall, holes through the floors
        for (int y = yg + 1; y <= f3 + 1; y++)
        {
            c.set(TX1 - 1, y, 12, Bati.face(Blocks.LADDER, Direction.WEST));
        }
        // Door on the front, windows, a lantern
        Brush.door(c, 13, yg + 1, ZF, Direction.SOUTH, p.door(), false);
        for (final int y : new int[] {f1 + 1, f2 + 1, f3 + 1})
        {
            Brush.window(c, 13, y, ZF, 1, 2, Direction.SOUTH, p, true, y == f1 + 1);
            Brush.window(c, TX1, y, 12, 1, 2, Direction.EAST, p, true, false);
        }
        Brush.wallLantern(c, 14, yg + 3, ZF, Direction.SOUTH, p);
        // The pointed orange roof, solid inside (a hip this steep touches only at its corners)
        final int rtop = Brush.roof(c, TX0, TZ0, TX1, ZF, top, RoofKind.CROUPE, 0, 3, ORANGE, null);
        Bati.solidify(c, TX0, TZ0, TX1, ZF, top, rtop, Blocks.ACACIA_PLANKS.defaultBlockState());
        c.set(13, rtop + 1, 12, st(Blocks.ACACIA_FENCE));
        c.set(13, rtop + 2, 12, Bati.GIROUETTE.get());
        c.set(13, f3 + 1, 12, st(Blocks.CHEST));
        for (final int y : new int[] {yg + 1, f1 + 1, f2 + 1})
        {
            c.set(TX0 + 1, y, TZ0 + 1, st(Blocks.BARREL));
            c.set(TX0 + 1, y + 1, TZ0 + 1, st(Blocks.BARREL));
        }
        Bati.hangLamp(c, 13, yg + 3, 12, 1, Blocks.LANTERN);
    }

    // ---------------------------------------------------------------- Interior

    private static void interior(final Canvas c, final Site site, final int yg, final int f1, final int f2, final int f3, final Palette p, final long seed)
    {
        final int y = yg + 1;
        // Counter in the middle of the shop, the merchant behind it
        for (int x = 4; x <= 8; x++)
        {
            c.set(x, y, 9, st(Blocks.SPRUCE_PLANKS));
            c.set(x, y + 1, 9, Bati.slab(Blocks.SPRUCE_SLAB, false));
        }
        c.set(4, y + 1, 9, st(Blocks.SCAFFOLDING));
        c.set(8, y + 1, 9, Bati.candle(Blocks.CANDLE, 3));
        c.set(6, y + 1, 9, st(Blocks.BELL).setValue(net.minecraft.world.level.block.BellBlock.FACING, Direction.NORTH)
                             .setValue(net.minecraft.world.level.block.BellBlock.ATTACHMENT, net.minecraft.world.level.block.state.properties.BellAttachType.FLOOR));
        site.vendor(6, y, 8, Direction.SOUTH, "marchand_bazar");
        Spots.figurant(site, 6, y, 11, Direction.NORTH, "bourgeois", "client-1");
        Spots.figurant(site, 6 + 2, y, 12, Direction.NORTH, "passante", "client-2");
        site.animal(7, y + 2, 9, "minecraft:cat", "chat");
        // Shelves along the back and the west wall, crates, barrels, sacks and rolled carpets in heaps
        final String[] crates = {"caisse_marchandises_pommes", "caisse_marchandises_tissus", "caisse_marchandises_legumes", "caisse_marchandises_poissons"};
        final Block[] fallbacks = {Blocks.HAY_BLOCK, Blocks.WHITE_WOOL, Blocks.MOSS_BLOCK, Blocks.PRISMARINE};
        for (int x = X0 + 1; x <= X1 - 1; x++)
        {
            c.set(x, y, ZB + 1, st(Blocks.BOOKSHELF));
            c.set(x, y + 1, ZB + 1, Brush.noise(seed, x, y, 0) < 0.5 ? st(Blocks.BARREL) : st(Blocks.CHISELED_BOOKSHELF));
            c.set(x, y + 2, ZB + 1, st(Blocks.BOOKSHELF));
            c.set(x, y + 3, ZB + 1, Bati.trapdoor(Blocks.SPRUCE_TRAPDOOR, Direction.SOUTH, true, false));
        }
        for (int z = ZB + 2; z <= ZF - 2; z++)
        {
            if (z >= 9 && z <= 11)
            {
                continue;
            }
            final int k = (z * 7 + 3) % crates.length;
            Bati.kit(c, X0 + 1, y, z, Direction.EAST, crates[k], fallbacks[k]);
            if (z % 2 == 0)
            {
                Bati.kit(c, X0 + 1, y + 1, z, Direction.EAST, crates[(k + 1) % 4], fallbacks[(k + 1) % 4]);
            }
            else
            {
                c.set(X0 + 1, y + 1, z, st(Blocks.WHITE_CARPET));
            }
        }
        for (final int[] b : new int[][] {{9, 5}, {10, 5}, {10, 6}, {9, 12}, {10, 12}, {10, 7}})
        {
            c.set(b[0], y, b[1], Brush.noise(seed, b[0], y, b[1]) < 0.5 ? st(Blocks.BARREL) : Bati.TONNEAU.facing(Direction.EAST));
        }
        for (final int[] s : new int[][] {{10, 9}, {10, 10}, {9, 10}})
        {
            c.set(s[0], y, s[1], st(Blocks.BROWN_WOOL));
        }
        c.set(10, y + 1, 10, st(Blocks.BROWN_WOOL));
        // Goods hung from the beams
        for (final int[] h : new int[][] {{3, 6}, {5, 7}, {7, 6}, {9, 8}, {4, 11}, {7, 12}, {9, 11}})
        {
            c.set(h[0], f1 - 1, h[1], Brush.noise(seed, h[0], 0, h[1]) < 0.5 ? st(Blocks.HANGING_ROOTS) : Bati.lantern(Blocks.LANTERN, true));
        }
        Mat stairs = Mat.of(Blocks.SPRUCE_STAIRS);
        Brush.flight(c, X0 + 1, ZB + 3, yg, f1, Direction.SOUTH, stairs);
        Brush.flight(c, X1 - 1, ZB + 3, f1, f2, Direction.SOUTH, stairs);
        Brush.flight(c, X0 + 1, ZB + 3, f2, f3, Direction.SOUTH, stairs);
        // Upstairs: storage and living, all piled up
        for (final int fy : new int[] {f1 + 1, f2 + 1})
        {
            for (int x = 4; x <= 9; x++)
            {
                final int k = (x + fy) % crates.length;
                Bati.kit(c, x, fy, ZB + 1, Direction.SOUTH, crates[k], fallbacks[k]);
                c.set(x, fy + 1, ZB + 1, x % 2 == 0 ? st(Blocks.BARREL) : st(Blocks.HAY_BLOCK));
            }
            Bati.table(c, 6, fy, 9);
            Bati.chair(c, 5, fy, 9, Direction.WEST);
            Bati.chair(c, 7, fy, 9, Direction.EAST);
            Bati.hangLamp(c, 6, fy + 3, 7, 1, Blocks.LANTERN);
        }
        c.set(6, f3 + 1, 8, Bati.face(Blocks.RED_BED, Direction.NORTH).setValue(net.minecraft.world.level.block.BedBlock.PART,
          net.minecraft.world.level.block.state.properties.BedPart.FOOT));
        c.set(6, f3 + 1, 7, Bati.face(Blocks.RED_BED, Direction.NORTH).setValue(net.minecraft.world.level.block.BedBlock.PART,
          net.minecraft.world.level.block.state.properties.BedPart.HEAD));
        Bati.hangLamp(c, 6, yg + 3, 6, 1, Blocks.LANTERN);
        Bati.hangLamp(c, 6, yg + 3, 12, 1, Blocks.LANTERN);
    }

    // ---------------------------------------------------------------- Stalls in the yard

    private static void stalls(final Canvas c, final int yg, final long seed)
    {
        final String[] crates = {"caisse_marchandises_pommes", "caisse_marchandises_tissus", "caisse_marchandises_legumes", "caisse_marchandises_poissons"};
        final Block[] fallbacks = {Blocks.HAY_BLOCK, Blocks.WHITE_WOOL, Blocks.MOSS_BLOCK, Blocks.PRISMARINE};
        final int[][] stalls = {{1, 17}, {8, 17}, {16, 18}, {1, 21}};
        int n = 0;
        for (final int[] s : stalls)
        {
            final int x0 = s[0];
            final int z0 = s[1];
            final int w = 3;
            // Four posts, a striped canopy, a counter and a table behind it, crates and a barrel
            for (final int[] post : new int[][] {{x0, z0}, {x0 + w, z0}, {x0, z0 + 2}, {x0 + w, z0 + 2}})
            {
                for (int y = yg + 1; y <= yg + 3; y++)
                {
                    c.set(post[0], y, post[1], st(Blocks.SPRUCE_FENCE));
                }
            }
            for (int x = x0; x <= x0 + w; x++)
            {
                for (int z = z0; z <= z0 + 2; z++)
                {
                    c.set(x, yg + 4, z, st(AWNING[(x + n) % 2]));
                }
            }
            for (int x = x0 + 1; x <= x0 + w - 1; x++)
            {
                Bati.kit(c, x, yg + 1, z0 + 2, Direction.SOUTH, "etal_marche", Blocks.SPRUCE_SLAB);
                final int k = (x + n) % crates.length;
                Bati.kit(c, x, yg + 1, z0, Direction.SOUTH, crates[k], fallbacks[k]);
            }
            c.set(x0 + 1, yg + 1, z0 + 1, st(Blocks.BARREL));
            c.set(x0 + 2, yg + 1, z0 + 1, Bati.face(Blocks.BARREL, Direction.UP));
            c.set(x0 + 1, yg + 3, z0 + 1, Bati.lantern(Blocks.LANTERN, true));
            n++;
        }
        // Loose goods in the lane: crates, a handcart, sacks, a barrel with a plank
        c.set(10, yg + 1, 21, st(Blocks.BARREL));
        c.set(11, yg + 1, 21, Bati.TONNEAU.facing(Direction.EAST));
        c.set(10, yg + 1, 22, st(Blocks.BROWN_WOOL));
        c.set(11, yg + 1, 22, st(Blocks.BROWN_WOOL));
        c.set(11, yg + 2, 22, st(Blocks.BROWN_WOOL));
        c.set(9, yg + 1, 21, Bati.BANC.stairs(Direction.NORTH, false));
        Bati.streetLamp(c, 12, yg + 1, 19);
        Bati.streetLamp(c, 3, yg + 1, 20);
    }
}
