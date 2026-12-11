package fr.kodistan.interregne.cite.sud;

import fr.kodistan.interregne.cite.build.Brush;
import fr.kodistan.interregne.cite.build.Brush.RoofKind;
import fr.kodistan.interregne.cite.build.Canvas;
import fr.kodistan.interregne.cite.build.CiteStructure;
import fr.kodistan.interregne.cite.build.Devanture;
import fr.kodistan.interregne.cite.build.Geant;
import fr.kodistan.interregne.cite.build.Mat;
import fr.kodistan.interregne.cite.build.Palettes;
import fr.kodistan.interregne.cite.build.Site;
import fr.kodistan.interregne.cite.build.Spots;
import net.minecraft.core.Direction;
import net.minecraft.world.level.block.BedBlock;
import net.minecraft.world.level.block.BellBlock;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.properties.BedPart;
import net.minecraft.world.level.block.state.properties.BellAttachType;

import java.util.List;

import static fr.kodistan.interregne.cite.sud.Bati.st;

/**
 * The bazaar (n° 22, concept 11): an ochre house standing back from the street under a turquoise roof, and in front of it
 * two striped tents that come out seven blocks over the street, orange and yellow, either side of the door. Between them,
 * over the door, the « BAZAR » name sign stands against the front wall (cite-retouches-2: it replaces the turquoise tent
 * that stood there); its top row is a ledge three blocks deep on two corbels, and the giant backpack sits on that ledge,
 * against the house. Bales and crates are piled at the sides and under the side tents. Inside, every wall is shelved; the
 * merchant stands behind a heavy counter.
 * <p>
 * Plot frame: 20 × 25, the house x 1…18, z 4…17 (its front wall at z = 17, seven blocks back from the street), the tents
 * x 1…6 and 13…18 over z 18…24, the door x 9 and 10, the name sign x 6…13, z 18 (ledge to z 20), yg + 6…8. The ramp in front
 * of the door (x 7…12) is unchanged: it alone joins the door to a street lower or higher than the plot.
 */
public final class Bazar implements CiteStructure
{
    public static final String ID = "sud_bazar";

    private static final int X0 = 1;
    private static final int X1 = 18;
    private static final int ZB = 4;
    private static final int ZF = 17;
    /** The front edge of the side tents, on the street. */
    private static final int ZT = 24;
    private static final int DOOR_X = 9;

    private static final String[] CRATES = {"caisse_marchandises_pommes", "caisse_marchandises_tissus", "caisse_marchandises_legumes", "caisse_marchandises_poissons"};
    private static final Block[] CRATE_FALLBACKS = {Blocks.HAY_BLOCK, Blocks.WHITE_WOOL, Blocks.MOSS_BLOCK, Blocks.PRISMARINE};

    @Override
    public int clearHeight()
    {
        return 26;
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
        final int yg = site.ground(DOOR_X, ZF);
        final int f1 = yg + 5;
        final int top = yg + 9;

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

        // The ochre house: a stone foot, timber posts at the corners and the floor, ochre plaster
        c.fill(X0, yg, ZB, X1, yg, ZF, Bati.PAVE_PLACE.get());
        for (final int[] w : new int[][] {{X0, ZF, X1, ZF}, {X0, ZB, X1, ZB}, {X0, ZB, X0, ZF}, {X1, ZB, X1, ZF}})
        {
            Brush.wall(c, w[0], w[1], w[2], w[3], yg + 1, top, Palettes.CREPI_OCRE.get());
            Brush.wall(c, w[0], w[1], w[2], w[3], yg + 1, yg + 1, Palettes.PIERRE.get());
            Brush.wall(c, w[0], w[1], w[2], w[3], f1, f1, Palettes.COLOMBAGE_BRUN.axis(w[1] == w[3] ? Direction.Axis.X : Direction.Axis.Z));
        }
        for (final int x : new int[] {X0, X1})
        {
            for (final int z : new int[] {ZB, ZF})
            {
                for (int y = yg + 2; y <= top; y++)
                {
                    c.set(x, y, z, Palettes.COLOMBAGE_BRUN.axis(Direction.Axis.Y));
                }
            }
        }
        c.fill(X0 + 1, f1, ZB + 1, X1 - 1, f1, ZF - 1, Palettes.PLANCHER.get());
        c.clear(X0 + 1, yg + 1, ZB + 1, X1 - 1, f1 - 1, ZF - 1);
        c.clear(X0 + 1, f1 + 1, ZB + 1, X1 - 1, top, ZF - 1);

        // Door, shop windows, windows upstairs
        Brush.doubleDoor(c, DOOR_X, yg + 1, ZF, Direction.SOUTH, Palettes.PORTE);
        for (final int x0 : new int[] {3, 13})
        {
            for (int x = x0; x <= x0 + 3; x++)
            {
                c.set(x, yg + 2, ZF, Palettes.VITRE.get());
                c.set(x, yg + 3, ZF, Palettes.VITRE.get());
            }
        }
        for (final int x : new int[] {3, 4, 15, 16})
        {
            c.set(x, f1 + 1, ZF, Palettes.VITRE.get());
            c.set(x, f1 + 2, ZF, Palettes.VITRE.get());
        }
        for (final int z : new int[] {7, 12})
        {
            for (final int x : new int[] {X0, X1})
            {
                for (final int y : new int[] {yg + 2, yg + 3, f1 + 1, f1 + 2})
                {
                    c.set(x, y, z, Palettes.VITRE.get());
                }
            }
        }

        // Turquoise roof, ridge along the street, ochre gables
        Brush.roof(c, X0, ZB, X1, ZF, top + 1, RoofKind.PIGNON_X, 0, 1, Bati.TUILE_TURQUOISE, Palettes.CREPI_OCRE);
        for (int y = top + 1; y <= top + 7; y++)
        {
            c.set(X0 + 2, y, ZB + 1, Palettes.CHEMINEE.get());
        }

        // The two side tents over the street; the middle one is gone, the name sign takes its place over the door
        tent(c, X0, yg + 4, "orange");
        tent(c, X0 + 12, yg + 4, "jaune");
        // The bazaar's emblem over the door; above it the name sign, x 6…13, its ledge (z 18…20) under the giant backpack
        Devanture.put(c, DOOR_X, yg + 4, ZF + 1, Direction.SOUTH, "bazar");
        Geant.put(c, "enseigne_bazar", DOOR_X, yg + 6, ZF + 1, Direction.SOUTH);
        Geant.put(c, "sac_dos_geant", DOOR_X, yg + 9, ZF + 1, Direction.SOUTH);

        stalls(c, yg);
        interior(c, site, yg, f1, top);
        Bati.ramp(c, site, DOOR_X - 2, DOOR_X + 3, yg, seed);
    }

    /**
     * A tent six blocks wide from x0, from the house's front wall to the street, its ridge running toward the street: two
     * slopes of striped cloth from the eave at yEave, on two posts at its front corners.
     */
    private static void tent(final Canvas c, final int x0, final int yEave, final String couleur)
    {
        final Mat pente = Bati.toilePente(couleur);
        for (int z = ZF + 1; z <= ZT; z++)
        {
            for (int i = 0; i < 3; i++)
            {
                c.set(x0 + i, yEave + i, z, pente.stairs(Direction.EAST, false));
                c.set(x0 + 5 - i, yEave + i, z, pente.stairs(Direction.WEST, false));
            }
        }
        for (final int x : new int[] {x0, x0 + 5})
        {
            int y = yEave - 1;
            while (c.isAir(x, y, ZT) && y > yEave - 8)
            {
                c.set(x, y, ZT, Palettes.COLOMBAGE_BRUN.axis(Direction.Axis.Y));
                y--;
            }
        }
    }

    /** Goods under the side tents and piled at the sides: counters, crates, bales, barrels. */
    private static void stalls(final Canvas c, final int yg)
    {
        for (final int x0 : new int[] {X0 + 1, X0 + 13})
        {
            for (int x = x0; x <= x0 + 3; x++)
            {
                Bati.kit(c, x, yg + 1, ZT - 1, Direction.SOUTH, "etal_marche", Blocks.SPRUCE_SLAB);
                final int k = (x + x0) % CRATES.length;
                Bati.kit(c, x, yg + 1, ZF + 2, Direction.SOUTH, CRATES[k], CRATE_FALLBACKS[k]);
                if (x % 2 == 0)
                {
                    Bati.kit(c, x, yg + 2, ZF + 2, Direction.SOUTH, CRATES[(k + 1) % CRATES.length], CRATE_FALLBACKS[(k + 1) % CRATES.length]);
                }
            }
            c.set(x0 + 1, yg + 1, ZF + 4, st(Blocks.BARREL));
            c.set(x0 + 2, yg + 1, ZF + 4, Bati.TONNEAU.facing(Direction.EAST));
        }
        // Bales and crates piled at both sides of the yard
        for (final int x : new int[] {0, 19})
        {
            for (int z = ZF + 1; z <= ZF + 5; z++)
            {
                c.set(x, yg + 1, z, z % 2 == 0 ? Bati.BALLOT.get() : Bati.TONNEAU.facing(Direction.SOUTH));
                if (z <= ZF + 3)
                {
                    c.set(x, yg + 2, z, Bati.BALLOT.get());
                }
            }
        }
        Bati.streetLamp(c, 0, yg + 1, ZT);
        Bati.streetLamp(c, 19, yg + 1, ZT);
    }

    // ---------------------------------------------------------------- Interior

    private static void interior(final Canvas c, final Site site, final int yg, final int f1, final int top)
    {
        final int y = yg + 1;
        // Counter in the middle of the shop, the merchant behind it
        for (int x = 6; x <= 13; x++)
        {
            c.set(x, y, 11, st(Blocks.SPRUCE_PLANKS));
            c.set(x, y + 1, 11, Bati.slab(Blocks.SPRUCE_SLAB, false));
        }
        c.set(6, y + 1, 11, st(Blocks.SCAFFOLDING));
        c.set(13, y + 1, 11, Bati.candle(Blocks.CANDLE, 3));
        c.set(10, y + 1, 11, st(Blocks.BELL).setValue(BellBlock.FACING, Direction.NORTH).setValue(BellBlock.ATTACHMENT, BellAttachType.FLOOR));
        site.vendor(DOOR_X, y, 10, Direction.SOUTH, "marchand_bazar");
        Spots.figurant(site, DOOR_X, y, 13, Direction.NORTH, "bourgeois", "client-1");
        Spots.figurant(site, DOOR_X + 3, y, 14, Direction.NORTH, "passante", "client-2");
        site.animal(12, y + 2, 11, "minecraft:cat", "chat");
        // Shelves along the back wall, crates along the west wall
        for (int x = X0 + 1; x <= X1 - 1; x++)
        {
            c.set(x, y, ZB + 1, st(Blocks.BOOKSHELF));
            c.set(x, y + 1, ZB + 1, x % 3 == 0 ? st(Blocks.BARREL) : st(Blocks.CHISELED_BOOKSHELF));
            c.set(x, y + 2, ZB + 1, Bati.trapdoor(Blocks.SPRUCE_TRAPDOOR, Direction.SOUTH, true, false));
        }
        for (int z = ZB + 2; z <= ZF - 2; z++)
        {
            final int k = (z * 7 + 3) % CRATES.length;
            Bati.kit(c, X0 + 1, y, z, Direction.EAST, CRATES[k], CRATE_FALLBACKS[k]);
            if (z % 2 == 0)
            {
                Bati.kit(c, X0 + 1, y + 1, z, Direction.EAST, CRATES[(k + 1) % 4], CRATE_FALLBACKS[(k + 1) % 4]);
            }
        }
        for (final int[] b : new int[][] {{15, 7}, {15, 8}, {14, 7}})
        {
            c.set(b[0], y, b[1], Bati.BALLOT.get());
        }
        // Goods hung from the beams, lamps
        for (final int[] h : new int[][] {{4, 8}, {7, 14}, {13, 8}, {15, 14}})
        {
            c.set(h[0], f1 - 1, h[1], Bati.HERBES_SECHEES.get());
        }
        Bati.hangLamp(c, 9, f1 - 2, 8, 1, Blocks.LANTERN);
        Bati.hangLamp(c, 9, f1 - 2, 14, 1, Blocks.LANTERN);
        // Stairs up along the east wall
        Brush.flight(c, X1 - 1, ZF - 2, yg, f1, Direction.NORTH, Mat.of(Blocks.SPRUCE_STAIRS));
        // Upstairs: storage and the merchant's room
        final int u = f1 + 1;
        for (int x = 3; x <= 12; x++)
        {
            final int k = x % CRATES.length;
            Bati.kit(c, x, u, ZB + 1, Direction.SOUTH, CRATES[k], CRATE_FALLBACKS[k]);
            c.set(x, u + 1, ZB + 1, x % 2 == 0 ? st(Blocks.BARREL) : Bati.BALLOT.get());
        }
        Bati.table(c, 7, u, 10);
        Bati.chair(c, 6, u, 10, Direction.WEST);
        Bati.chair(c, 8, u, 10, Direction.EAST);
        c.set(3, u, 15, Bati.face(Blocks.RED_BED, Direction.NORTH).setValue(BedBlock.PART, BedPart.FOOT));
        c.set(3, u, 14, Bati.face(Blocks.RED_BED, Direction.NORTH).setValue(BedBlock.PART, BedPart.HEAD));
        c.fill(X0 + 1, top, ZB + 1, X1 - 1, top, ZF - 1, Palettes.PLANCHER.get());
        Bati.hangLamp(c, 9, top - 2, 9, 1, Blocks.LANTERN);
    }
}
