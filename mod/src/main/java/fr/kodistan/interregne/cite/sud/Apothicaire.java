package fr.kodistan.interregne.cite.sud;

import fr.kodistan.interregne.cite.build.Auvent;
import fr.kodistan.interregne.cite.build.Brush;
import fr.kodistan.interregne.cite.build.Canvas;
import fr.kodistan.interregne.cite.build.CiteStructure;
import fr.kodistan.interregne.cite.build.Devanture;
import fr.kodistan.interregne.cite.build.Geant;
import fr.kodistan.interregne.cite.build.Mat;
import fr.kodistan.interregne.cite.build.Palettes;
import fr.kodistan.interregne.cite.build.Site;
import fr.kodistan.interregne.cite.build.Spots;
import fr.kodistan.interregne.cite.kit.FoyerBlock.Effet;
import net.minecraft.core.Direction;
import net.minecraft.world.level.block.BarrelBlock;
import net.minecraft.world.level.block.BedBlock;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.FurnaceBlock;
import net.minecraft.world.level.block.LayeredCauldronBlock;
import net.minecraft.world.level.block.LecternBlock;
import net.minecraft.world.level.block.SmokerBlock;
import net.minecraft.world.level.block.state.properties.BedPart;

import java.util.List;

import static fr.kodistan.interregne.cite.sud.Bati.st;

/**
 * The apothecary (n° 21, concept 10): a low house with a roof terrace that carries the giant green flask, bubbling at its
 * neck. A stone ground floor, an upper storey of sage plaster, a green awning along the front with bundles of dried herbs
 * hanging from it; the door of 4 × 5 in the middle (Q14: centred), a shop window on each side, and above the awning, on
 * the sage wall, the « Apothicaire » name sign (cite-retouches-2). Inside, the shop (the apothecary behind his counter,
 * brewing stands anyone may use, cauldrons, shelves of jars) and, upstairs, the laboratory.
 * <p>
 * Plot frame: 18 × 18, the house x 1…16, z 2…13 (its front wall four blocks back from the street, at z = 13), the door
 * x 7…10, the name sign x 5…12, z 14, two rows from f1 + 2 (between the upstairs windows), the flask on the terrace over
 * x 4…12, z 3…11.
 */
public final class Apothicaire implements CiteStructure
{
    public static final String ID = "sud_apothicaire";

    private static final int X0 = 1;
    private static final int X1 = 16;
    private static final int ZB = 2;
    private static final int ZF = 13;
    /** The door's bay: 4 × 5, x DX0…DX0 + 3, the wicket's two leaves at x 8 and 9. */
    private static final int DX0 = 7;
    private static final int DOOR_H = 5;

    @Override
    public int clearHeight()
    {
        return 34;
    }

    @Override
    public Baie baie()
    {
        return new Baie(4, DOOR_H);
    }

    @Override
    public List<Sample> samples()
    {
        return List.of(new Sample("apothicaire", 18, 18, 21));
    }

    @Override
    public void build(final Site site)
    {
        final Canvas c = site.canvas();
        final long seed = site.seed();
        final int yg = site.ground(8, ZF);
        final int f1 = yg + DOOR_H + 1;
        final int terrace = f1 + 5;

        yard(c, yg, seed);

        // Stone ground floor, sage upper storey, a terrace of dark slabs behind a stone parapet
        c.fill(X0, yg, ZB, X1, yg, ZF, Bati.PAVE_PLACE.get());
        for (final int[] w : new int[][] {{X0, ZF, X1, ZF}, {X0, ZB, X1, ZB}, {X0, ZB, X0, ZF}, {X1, ZB, X1, ZF}})
        {
            Brush.wall(c, w[0], w[1], w[2], w[3], yg + 1, f1, Palettes.PIERRE.get());
            Brush.wall(c, w[0], w[1], w[2], w[3], f1 + 1, terrace - 1, Bati.CREPI_SAUGE.get());
            Brush.wall(c, w[0], w[1], w[2], w[3], terrace + 1, terrace + 1, Palettes.PIERRE.get());
        }
        for (final int x : new int[] {X0, X1})
        {
            for (final int z : new int[] {ZB, ZF})
            {
                for (int y = f1 + 1; y < terrace; y++)
                {
                    c.set(x, y, z, Palettes.PIERRE_CHAINE.get());
                }
            }
        }
        c.fill(X0 + 1, f1, ZB + 1, X1 - 1, f1, ZF - 1, Palettes.PLANCHER.get());
        c.fill(X0, terrace, ZB, X1, terrace, ZF, Bati.PIERRE_NOIRE.get());
        c.clear(X0 + 1, yg + 1, ZB + 1, X1 - 1, f1 - 1, ZF - 1);
        c.clear(X0 + 1, f1 + 1, ZB + 1, X1 - 1, terrace - 1, ZF - 1);

        front(c, yg, f1);
        windows(c, yg, f1);
        interiorShop(c, site, yg, f1);
        interiorLab(c, f1, terrace);
        Brush.flight(c, X0 + 1, ZF - 2, yg, f1, Direction.NORTH, Mat.of(Blocks.SPRUCE_STAIRS));

        // The giant flask on the terrace, bubbles rising from its neck
        Geant.put(c, "fiole_geante", 8, terrace + 1, 7, Direction.SOUTH);
        Bati.foyer(c, 8, terrace + 15, 7, Effet.BULLES);
        Bati.ramp(c, site, DX0 - 1, DX0 + 4, yg, seed);
    }

    /**
     * The front: the door of 4 × 5 between two shop windows, the green awning with its herbs, the emblem at its edge, and
     * the name sign on the wall above the awning, one row clear of it so the awning's slope does not hide it.
     */
    private static void front(final Canvas c, final int yg, final int f1)
    {
        // The door: the great leaves in the wall's plane, the wicket at their foot
        c.clear(DX0, yg + 1, ZF, DX0 + 3, yg + DOOR_H, ZF);
        Geant.put(c, "vantail_bois_4x5", DX0 + 1, yg + 1, ZF, Direction.SOUTH);
        Brush.doubleDoor(c, DX0 + 1, yg + 1, ZF, Direction.SOUTH, Palettes.PORTE);
        // A shop window on each side: three panes high over a stone sill, jars and herbs behind
        for (final int x0 : new int[] {X0 + 1, DX0 + 5})
        {
            for (int x = x0; x <= x0 + 3; x++)
            {
                for (int y = yg + 2; y <= yg + 4; y++)
                {
                    c.set(x, y, ZF, Palettes.VITRE.get());
                }
                c.set(x, yg + 1, ZF - 1, st(Blocks.SPRUCE_PLANKS));
                c.set(x, yg + 2, ZF - 1, x % 2 == 0 ? st(Blocks.DECORATED_POT) : st(Blocks.POTTED_FERN));
            }
        }
        // The green awning along the front: a sloped row against the wall, a flat row with its valance in front
        Auvent.pose(c, X0 + 1, X1 - 1, f1, ZF + 1, Direction.SOUTH, "vert", 2);
        for (final int x : new int[] {X0 + 2, X0 + 4, X1 - 4, X1 - 2})
        {
            c.set(x, f1 - 1, ZF + 2, Bati.HERBES_SECHEES.get());
        }
        // The apothecary's sign hangs at the awning's edge, over the door
        Devanture.put(c, DX0 + 1, f1, ZF + 3, Direction.SOUTH, "apothicaire");
        Geant.put(c, "enseigne_apothicaire", DX0 + 1, f1 + 2, ZF + 1, Direction.SOUTH);
    }

    private static void windows(final Canvas c, final int yg, final int f1)
    {
        // Upstairs on the front, away from the sign; on the flanks, both floors
        for (final int x : new int[] {X0 + 2, X0 + 3, X1 - 3, X1 - 2})
        {
            c.set(x, f1 + 2, ZF, Palettes.VITRE.get());
            c.set(x, f1 + 3, ZF, Palettes.VITRE.get());
        }
        for (final int z : new int[] {5, 9})
        {
            for (final int x : new int[] {X0, X1})
            {
                for (final int y : new int[] {yg + 2, yg + 3, f1 + 2, f1 + 3})
                {
                    c.set(x, y, z, Palettes.VITRE.get());
                }
            }
        }
        for (final int x : new int[] {5, 11})
        {
            c.set(x, f1 + 2, ZB, Palettes.VITRE.get());
            c.set(x, f1 + 3, ZB, Palettes.VITRE.get());
        }
    }

    // ---------------------------------------------------------------- Shop (ground floor)

    private static void interiorShop(final Canvas c, final Site site, final int yg, final int f1)
    {
        final int y = yg + 1;
        // The counter: planks and slabs, a brewing stand and a cat on top, the apothecary behind
        for (int x = 5; x <= 12; x++)
        {
            c.set(x, y, 7, st(Blocks.SPRUCE_PLANKS));
            c.set(x, y + 1, 7, Bati.slab(Blocks.SPRUCE_SLAB, false));
        }
        c.set(5, y + 1, 7, st(Blocks.BREWING_STAND));
        c.set(12, y + 1, 7, Bati.candle(Blocks.GREEN_CANDLE, 3));
        c.set(10, y + 1, 7, st(Blocks.POTTED_FERN));
        site.vendor(8, y, 6, Direction.SOUTH, "apothicaire");
        Spots.figurant(site, 8, y, 9, Direction.NORTH, "passante", "client-1");
        site.animal(11, y + 2, 7, "minecraft:cat", "chat");
        // The back wall: shelves of jars
        for (int x = 3; x <= 14; x++)
        {
            c.set(x, y, ZB + 1, st(Blocks.BOOKSHELF));
            c.set(x, y + 1, ZB + 1, x % 2 == 0 ? st(Blocks.DECORATED_POT) : st(Blocks.FLOWER_POT));
            c.set(x, y + 2, ZB + 1, st(Blocks.BOOKSHELF));
        }
        // The stills, free to use: three brewing stands on barrels along the east wall, a cauldron to fill from
        for (final int z : new int[] {5, 7, 9})
        {
            c.set(X1 - 1, y, z, st(Blocks.BARREL).setValue(BarrelBlock.FACING, Direction.WEST));
            c.set(X1 - 1, y + 1, z, st(Blocks.BREWING_STAND));
        }
        c.set(X1 - 1, y, 11, st(Blocks.WATER_CAULDRON).setValue(LayeredCauldronBlock.LEVEL, 3));
        // Herbs drying under the ceiling, lamps
        for (final int[] h : new int[][] {{6, 9}, {10, 9}, {7, 4}, {11, 4}, {13, 11}})
        {
            c.set(h[0], f1 - 1, h[1], Bati.HERBES_SECHEES.get());
        }
        for (final int[] l : new int[][] {{8, 10}, {4, 5}, {13, 5}})
        {
            Bati.hangLamp(c, l[0], f1 - 2, l[1], 1, Blocks.LANTERN);
        }
    }

    // ---------------------------------------------------------------- Laboratory (upstairs)

    private static void interiorLab(final Canvas c, final int f1, final int terrace)
    {
        final int y = f1 + 1;
        // Alchemist's table: stands, candles, a cauldron, a lectern with the recipe book
        for (int x = 9; x <= 13; x++)
        {
            c.set(x, y, ZB + 1, st(Blocks.SPRUCE_PLANKS));
            c.set(x, y + 1, ZB + 1, x % 2 == 1 ? st(Blocks.BREWING_STAND) : Bati.candle(Blocks.PURPLE_CANDLE, 2));
        }
        c.set(X1 - 1, y, 7, st(Blocks.WATER_CAULDRON).setValue(LayeredCauldronBlock.LEVEL, 3));
        c.set(X1 - 1, y, 8, st(Blocks.LECTERN).setValue(LecternBlock.FACING, Direction.WEST));
        c.set(5, y, ZB + 1, st(Blocks.FURNACE).setValue(FurnaceBlock.FACING, Direction.SOUTH));
        c.set(6, y, ZB + 1, st(Blocks.SMOKER).setValue(SmokerBlock.FACING, Direction.SOUTH));
        for (int z = 10; z <= 11; z++)
        {
            c.set(X1 - 1, y, z, st(Blocks.BOOKSHELF));
            c.set(X1 - 1, y + 1, z, st(Blocks.BOOKSHELF));
        }
        // A cot by the front wall
        c.set(12, y, ZF - 1, Bati.face(Blocks.RED_BED, Direction.NORTH).setValue(BedBlock.PART, BedPart.FOOT));
        c.set(12, y, ZF - 2, Bati.face(Blocks.RED_BED, Direction.NORTH).setValue(BedBlock.PART, BedPart.HEAD));
        for (final int[] h : new int[][] {{7, 6}, {11, 9}, {9, 11}})
        {
            c.set(h[0], terrace - 1, h[1], Bati.HERBES_SECHEES.get());
        }
        Bati.hangLamp(c, 8, terrace - 2, 8, 1, Blocks.LANTERN);
        Bati.hangLamp(c, 13, terrace - 2, 5, 1, Blocks.LANTERN);
    }

    // ---------------------------------------------------------------- Yard

    private static void yard(final Canvas c, final int yg, final long seed)
    {
        Bati.yard(c, 0, 0, 17, 17, yg, seed);
        // Herb beds round the house, the paved front left clear
        for (int x = 0; x < 18; x++)
        {
            for (int z = 0; z < 18; z++)
            {
                final boolean around = z < ZB || x < X0 || x > X1 || z > ZF + 2 && (x < DX0 - 3 || x > DX0 + 6);
                if (around && Brush.noise(seed + 2, x, yg, z) < 0.6)
                {
                    Bati.flowerPatch(c, x, yg, z, seed);
                }
            }
        }
        Bati.kit(c, X0 + 1, yg + 1, 16, Direction.SOUTH, "pot_geant", Blocks.DECORATED_POT);
        Bati.kit(c, X1 - 1, yg + 1, 16, Direction.SOUTH, "pot_geant", Blocks.DECORATED_POT);
    }
}
