package fr.kodistan.interregne.cite.entrepots;

import fr.kodistan.interregne.cite.build.Brush;
import fr.kodistan.interregne.cite.build.Brush.RoofKind;
import fr.kodistan.interregne.cite.build.Brush.Timber;
import fr.kodistan.interregne.cite.build.Canvas;
import fr.kodistan.interregne.cite.build.CiteRegistry;
import fr.kodistan.interregne.cite.build.CiteStructure;
import fr.kodistan.interregne.cite.build.Geant;
import fr.kodistan.interregne.cite.build.Mat;
import fr.kodistan.interregne.cite.build.Palette;
import fr.kodistan.interregne.cite.build.Palettes;
import fr.kodistan.interregne.cite.build.Site;
import net.minecraft.core.Direction;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.ChainBlock;
import net.minecraft.world.level.block.state.BlockState;

import java.util.List;

/**
 * The Entrepôts de la Couronne (n° 10, ex-Marché impérial, cite-retouches-1): the building where crates are bought and
 * sold, at the front of the lot it shares with the archery range, its cart gate on the south axis. Told at first sight: a
 * tall timbered hall under a dark slate gable, the giant sign "Entrepôts de la Couronne" across the whole front, crates
 * stacked on both sides of the gate, a hoist out of the gable with a crate on its chain.
 * <p>
 * Frame (facing south, the front on the axis): plot 16 × 18, walls x 1…14, z 2…15, the gate x 6…9 (4 × 5), crates on
 * the strip z 16, the walk z 17 left free. Inside, one hall open to the roof: shelves of crates and barrels along both
 * long walls, and across the middle the clerk's desk with the {@code comptoir_entrepots} counter (the same market as the
 * {@code marche_imperial} block, but never a dock for the caravans), the clerk {@code commis_entrepots} behind it.
 */
public final class Entrepots implements CiteStructure
{
    public static final String ID = "entrepots_couronne";
    /** The plan element the building stands on. */
    public static final String ELEMENT = "entrepots_de_la_couronne";
    /** The counter block the "pnj" layer puts on the desk. */
    public static final String COUNTER = "interregne:comptoir_entrepots";
    /** Kit crates of the front stacks and the shelves. */
    public static final List<String> CRATES = List.of("caisse_marchandises_grain", "caisse_marchandises_pommes", "caisse_marchandises_poissons",
      "caisse_marchandises_tissus", "caisse_marchandises_epices", "caisse_marchandises_legumes", "caisse_marchandises_fromages", "caisse_marchandises_viande",
      "caisse_marchandises_baies", "caisse_marchandises_oeufs", "caisse_marchandises_pains");

    public static final int WIDTH = 16;
    public static final int DEPTH = 18;

    private static final int X0 = 1;
    private static final int X1 = 14;
    private static final int ZB = 2;
    private static final int ZF = 15;
    /** The cart gate, 4 × 5: x GATE…GATE + 3, its two leaves at GATE + 1 and GATE + 2. */
    private static final int GATE = 6;
    private static final int GATE_H = 5;
    /** Height of the crate stacks on each side of the gate, from the plot's edges inward. */
    private static final int[] STACKS = {2, 3, 3, 2, 1};

    /** Ties the building to its plot of plan.json. */
    public static void register(final CiteRegistry r)
    {
        r.structure(ID, CiteRegistry.BATIMENTS, new Entrepots());
        r.element(ELEMENT, ID);
    }

    @Override
    public int clearHeight()
    {
        return 34;
    }

    @Override
    public Baie baie()
    {
        return new Baie(4, GATE_H);
    }

    @Override
    public List<Sample> samples()
    {
        return List.of(new Sample("entrepots", WIDTH, DEPTH, 10));
    }

    @Override
    public void build(final Site s)
    {
        final Canvas c = s.canvas();
        final long seed = s.seed();
        final int g = s.y();
        final Palette p = Palettes.COLOMBAGES.withRoof(Palettes.ARDOISE).withTimber(Palettes.COLOMBAGE_BRUN).withPlaster(Palettes.CREPI_OCRE)
          .withDoor(Palettes.PORTE);
        final int plate = g + 12;

        ground(c, s, g);
        shell(c, g, plate, p, seed);
        inside(c, s, g, plate);
        front(c, g, p);
        Brush.roof(c, X0, ZB, X1, ZF, plate + 1, RoofKind.PIGNON_Z, 1, 1, p.roof(), p.plaster());
        hoist(c, g);
    }

    /** Level ground, a paved strip in front, grass behind. */
    private static void ground(final Canvas c, final Site s, final int g)
    {
        for (int x = 0; x < WIDTH; x++)
        {
            for (int z = 0; z < DEPTH; z++)
            {
                for (int y = Math.min(s.ground(x, z), g); y < g; y++)
                {
                    c.set(x, y, z, Blocks.DIRT.defaultBlockState());
                }
                c.set(x, g, z, z > ZF ? Palettes.PAVE.get() : Blocks.GRASS_BLOCK.defaultBlockState());
                c.clear(x, g + 1, z, x, g + 24, z);
            }
        }
    }

    /** Stone base up to the floor + 4, a tall timbered storey to the plate, windows high on the long walls. */
    private static void shell(final Canvas c, final int g, final int plate, final Palette p, final long seed)
    {
        c.fill(X0, g, ZB, X1, g, ZF, p.base().get());
        c.fill(X0 + 1, g, ZB + 1, X1 - 1, g, ZF - 1, Palettes.PAVE.get());
        final int[][] walls = {{X0, ZF, X1, ZF}, {X0, ZB, X1, ZB}, {X0, ZB, X0, ZF}, {X1, ZB, X1, ZF}};
        for (final int[] w : walls)
        {
            Brush.stoneWall(c, w[0], w[1], w[2], w[3], g + 1, g + 4, p, seed);
            Brush.timberWall(c, w[0], w[1], w[2], w[3], g + 5, plate, Timber.POTEAUX, p);
        }
        c.clear(X0 + 1, g + 1, ZB + 1, X1 - 1, plate, ZF - 1);
        for (final int z : new int[] {5, 9, 12})
        {
            Brush.window(c, X0, g + 6, z, 1, 3, Direction.WEST, p, true, false);
            Brush.window(c, X1, g + 6, z, 1, 3, Direction.EAST, p, true, false);
        }
    }

    /**
     * The hall: tie beams with their lanterns, shelves of crates and barrels along the long walls, the clerk's desk across
     * the middle with the counter on it, more stock behind.
     */
    private static void inside(final Canvas c, final Site s, final int g, final int plate)
    {
        final int y = g + 1;
        for (final int z : new int[] {ZB + 3, ZB + 7, ZB + 11})
        {
            for (int x = X0 + 1; x <= X1 - 1; x++)
            {
                c.set(x, plate, z, Palettes.COLOMBAGE_BRUN.axis(Direction.Axis.X));
            }
            Brush.hangingLantern(c, (X0 + X1) / 2, plate - 1, z);
            Brush.hangingLantern(c, (X0 + X1) / 2 + 1, plate - 1, z);
        }
        // Shelves: two or three crates high, a barrel every third column
        int k = 0;
        for (final int x : new int[] {X0 + 1, X1 - 1})
        {
            for (int z = ZB + 1; z <= ZF - 3; z++)
            {
                final int h = 2 + (z + x) % 2;
                for (int i = 0; i < h; i++)
                {
                    c.set(x, y + i, z, (z + i) % 3 == 0 ? Blocks.BARREL.defaultBlockState() : crate(k++));
                }
            }
        }
        // The clerk's desk across the hall, the counter in its middle facing the gate, the clerk behind it
        final int desk = ZB + 7;
        for (int x = GATE - 1; x <= GATE + 4; x++)
        {
            if (x == GATE + 2)
            {
                continue;
            }
            c.set(x, y, desk, Blocks.SPRUCE_PLANKS.defaultBlockState());
            c.set(x, y + 1, desk, Blocks.SPRUCE_SLAB.defaultBlockState());
        }
        s.counter(GATE + 2, y, desk, Direction.SOUTH, COUNTER);
        s.vendor(GATE + 2, y, desk - 1, Direction.SOUTH, CommisEntrepots.VENDOR);
        // Stock behind the desk
        for (int x = GATE - 1; x <= GATE + 4; x += 2)
        {
            c.set(x, y, ZB + 1, crate(k++));
            c.set(x, y + 1, ZB + 1, crate(k++));
            c.set(x + 1, y, ZB + 1, Blocks.BARREL.defaultBlockState());
        }
    }

    /**
     * The front on the axis: the cart gate, a lantern on each side, the giant sign across the whole front over it, and
     * the crates stacked against the wall on both sides of the gate, their fronts to the street.
     */
    private static void front(final Canvas c, final int g, final Palette p)
    {
        c.clear(GATE, g + 1, ZF, GATE + 3, g + GATE_H, ZF);
        Geant.put(c, "vantail_bois_4x5", GATE + 1, g + 1, ZF, Direction.SOUTH);
        Brush.doubleDoor(c, GATE + 1, g + 1, ZF, Direction.SOUTH, p.door());
        for (int x = GATE - 1; x <= GATE + 4; x++)
        {
            c.set(x, g + GATE_H + 1, ZF, Palettes.COLOMBAGE_BRUN.axis(Direction.Axis.X));
        }
        Brush.wallLantern(c, GATE - 1, g + 3, ZF, Direction.SOUTH, p);
        Brush.wallLantern(c, GATE + 4, g + 3, ZF, Direction.SOUTH, p);
        // The sign: 16 blocks, the whole width of the plot, hung on the wall over the gate
        Geant.put(c, "enseigne_entrepots", 7, g + 7, ZF + 1, Direction.SOUTH);
        int k = 3;
        for (int i = 0; i < STACKS.length; i++)
        {
            for (final int x : new int[] {i, WIDTH - 1 - i})
            {
                for (int h = 0; h < STACKS[i]; h++)
                {
                    c.set(x, g + 1 + h, ZF + 1, crate(k++));
                }
            }
        }
    }

    /** The hoist: a beam out of the gable over the street, its chain and a crate on the hook. */
    private static void hoist(final Canvas c, final int g)
    {
        final int x = (X0 + X1) / 2;
        final int y = g + 17;
        c.set(x, y, ZF + 1, Palettes.COLOMBAGE_BRUN.axis(Direction.Axis.Z));
        c.set(x, y, ZF + 2, Palettes.COLOMBAGE_BRUN.axis(Direction.Axis.Z));
        final BlockState chain = Blocks.CHAIN.defaultBlockState().setValue(ChainBlock.AXIS, Direction.Axis.Y);
        c.set(x, y - 1, ZF + 2, chain);
        c.set(x, y - 2, ZF + 2, chain);
        c.set(x, y - 3, ZF + 2, crate(0));
    }

    private static BlockState crate(final int k)
    {
        return Mat.kit(CRATES.get(Math.floorMod(k, CRATES.size())), Blocks.BARREL).get();
    }
}
