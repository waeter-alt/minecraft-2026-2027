package fr.kodistan.interregne.cite.jeux;

import fr.kodistan.interregne.cite.build.Brush;
import fr.kodistan.interregne.cite.build.Devanture;
import fr.kodistan.interregne.cite.build.Brush.RoofKind;
import fr.kodistan.interregne.cite.build.Brush.Timber;
import fr.kodistan.interregne.cite.build.Canvas;
import fr.kodistan.interregne.cite.build.CiteStructure;
import fr.kodistan.interregne.cite.build.Mat;
import fr.kodistan.interregne.cite.build.Palette;
import fr.kodistan.interregne.cite.build.Palettes;
import fr.kodistan.interregne.cite.build.Site;
import fr.kodistan.interregne.cite.sud.Portail;
import fr.kodistan.interregne.cite.build.Spots;
import net.minecraft.core.Direction;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;

import java.util.List;
import java.util.Random;

/**
 * The archery range (n° 25), 45 × 20: a two-storey timber lodge at one end with the master archer's counter and the board
 * of the best shooters, a deck under a flowering pergola where the single {@code pas_de_tir} block marks the shooting
 * position, and 30 blocks of lawn to the backstop where the targets slide. A terraced bench stand with an awning
 * watches the lane, hedges and cherry trees line it, flags mark 10, 20 and 30 blocks.
 * <p>
 * It is drawn in a canonical frame, the lane running toward +x: on a plot whose long side is not along x it is drawn in a
 * rotated lot (the street is then the lodge's west end). The lodge has a door on its south side and one on its west
 * side, so whichever way the plan turns the plot, one of them faces the street.
 * <p>
 * Contract with the game ({@link ArcheryRange}): the pas de tir block faces the targets, 13 blocks from the lodge's west
 * edge, on the lane's axis (z = 9); targets slide 29 and 30 blocks ahead of it, up to 7 blocks to each side; the
 * backstop is right behind them. Nothing is built in that space.
 */
public final class StandDeTir implements CiteStructure
{
    public static final String ID = "stand_de_tir";

    public static final int WIDTH = 45;
    public static final int DEPTH = 20;
    /** Position of the pas de tir block on the lane's axis. */
    public static final int ANCHOR_X = 13;
    public static final int ANCHOR_Z = 9;

    private static final int X0 = 1;
    private static final int X1 = 11;
    private static final int Z0 = 2;
    private static final int Z1 = 17;

    @Override
    public List<Sample> samples()
    {
        return List.of(new Sample("stand", WIDTH, DEPTH, 25), new Sample("stand-b", WIDTH, DEPTH, 99));
    }

    @Override
    public void build(final Site site)
    {
        if (site.width() >= site.depth())
        {
            draw(site);
        }
        else
        {
            // The lane runs along the plot's z: the same stand in a lot turned so that its +x is the plot's north
            final Site lot = site.lot(0, 0, site.width(), site.depth(), Direction.EAST, site.seed(), "stand");
            draw(lot);
            if (Portail.declared(site))
            {
                porch(lot);
            }
        }
    }

    private static void draw(final Site s)
    {
        final Canvas c = s.canvas();
        final Random r = s.random();
        final long seed = s.seed();
        final int g = s.y();
        final Palette p = Palettes.COLOMBAGES.withRoof(Palettes.TUILE_ROUGE).withTimber(Palettes.COLOMBAGE).withShutter(Palettes.VOLET_VERT).withDoor(Palettes.PORTE_SOMBRE);

        ground(c, s, g, seed);
        lane(c, g, seed);
        backstop(c, g, seed);
        bleachers(c, g, seed);
        lodge(c, s, g, p, seed, r);
        deck(c, g, p, seed);
        edges(c, g, seed);

        // The shooting position: the marker block the game reads, facing the targets
        c.set(ANCHOR_X, g + 1, ANCHOR_Z, Deco.PAS_DE_TIR.facing(Direction.EAST));
        s.counter(ANCHOR_X, g + 1, ANCHOR_Z, Direction.EAST, "interregne:" + ArcheryRange.BLOCK);
        c.set(ANCHOR_X, g + 1, ANCHOR_Z, Blocks.AIR.defaultBlockState());

        // Who lives here: the master archer behind his counter, a cat on the bleachers, the board on the wall
        s.vendor(8, g + 1, 9, Direction.WEST, ArcheryService.VENDOR);
        s.animal(24, g + 2, 3, "minecraft:cat", "chat");
        // Spectators on the bleachers and an archer waiting for his turn on the deck, all looking at the targets
        Spots.figurant(s, 20, g + 2, 3, Direction.EAST, "passant", "gradins-1");
        Spots.figurant(s, 22, g + 2, 3, Direction.EAST, "passante", "gradins-2");
        Spots.figurant(s, 12, g + 1, 6, Direction.EAST, "ouvrier", "attente");
        s.animal(4, g + 2, Z0 + 1, "minecraft:text_display", ArcheryBoard.MARKER);
    }

    /**
     * The door the logical plan declares on the plot's edge (the street end, x = 0, the lodge's west wall standing a block
     * back): a porch in front of the west door, a door between two posts under the little roof.
     */
    private static void porch(final Site s)
    {
        final Canvas c = s.canvas();
        final int g = s.y();
        final Palette p = Palettes.COLOMBAGES.withDoor(Palettes.PORTE_SOMBRE);
        // The lodge's west door becomes the porch's open doorway: the porch door is the way in
        c.clear(X0, g + 1, ANCHOR_Z, X0, g + 2, ANCHOR_Z);
        c.set(0, g, ANCHOR_Z, Palettes.PAVE.get());
        c.clear(0, g + 1, ANCHOR_Z, 0, g + 2, ANCHOR_Z);
        Brush.door(c, 0, g + 1, ANCHOR_Z, Direction.WEST, p.door(), false);
        for (final int z : new int[] {ANCHOR_Z - 1, ANCHOR_Z + 1})
        {
            for (int y = g + 1; y <= g + 3; y++)
            {
                c.set(0, y, z, p.timber().axis(Direction.Axis.Y));
            }
        }
        c.set(0, g + 3, ANCHOR_Z, p.timber().axis(Direction.Axis.Z));
    }

    /** Level ground under everything, with grass, a gravel lane and flowers; the earth is made up to the pad. */
    private static void ground(final Canvas c, final Site s, final int g, final long seed)
    {
        for (int x = 0; x < WIDTH; x++)
        {
            for (int z = 0; z < DEPTH; z++)
            {
                for (int y = Math.min(s.ground(x, z), g) ; y < g; y++)
                {
                    c.set(x, y, z, Blocks.DIRT.defaultBlockState());
                }
                c.set(x, g, z, Blocks.GRASS_BLOCK.defaultBlockState());
                c.clear(x, g + 1, z, x, g + 12, z);
            }
        }
        Deco.meadow(c, 0, 0, WIDTH - 1, DEPTH - 1, g, seed, 0.12);
    }

    /** The lane: a gravel path along the axis, white lines at the shooting position, distance flags, the target rails. */
    private static void lane(final Canvas c, final int g, final long seed)
    {
        for (int x = 15; x <= 43; x++)
        {
            for (int z = ANCHOR_Z - 1; z <= ANCHOR_Z + 1; z++)
            {
                final double n = Brush.noise(seed, x, g, z);
                c.set(x, g, z, n < 0.55 ? Blocks.DIRT_PATH.defaultBlockState() : n < 0.85 ? Blocks.COARSE_DIRT.defaultBlockState() : Blocks.GRAVEL.defaultBlockState());
                c.clear(x, g + 1, z, x, g + 3, z);
            }
        }
        // Flags every ten blocks, one pair each side of the path: lime, yellow, red
        final Mat[] pennants = {Mat.of(Blocks.LIME_BANNER), Mat.of(Blocks.YELLOW_BANNER), Mat.of(Blocks.RED_BANNER)};
        final int[] marks = {ANCHOR_X + 10, ANCHOR_X + 20, ANCHOR_X + 26};
        for (int i = 0; i < marks.length; i++)
        {
            for (final int z : new int[] {ANCHOR_Z - 3, ANCHOR_Z + 3})
            {
                final int x = marks[i];
                for (int h = 1; h <= 3; h++)
                {
                    c.set(x, g + h, z, Blocks.DARK_OAK_FENCE.defaultBlockState());
                }
                c.set(x, g + 4, z, pennants[i].get());
            }
            // The mark itself on the path: a line of white stone across it
            final int x = marks[i];
            for (int z = ANCHOR_Z - 1; z <= ANCHOR_Z + 1; z++)
            {
                c.set(x, g, z, Blocks.SMOOTH_QUARTZ.defaultBlockState());
            }
        }
        // The rails of the two target rows: a dark strip the whole width of their run
        for (int row = 0; row < ArcheryRange.TARGETS; row++)
        {
            final int x = ANCHOR_X + ArcheryRange.depth(row);
            for (int z = 2; z <= DEPTH - 4; z++)
            {
                c.set(x, g, z, Blocks.POLISHED_BLACKSTONE.defaultBlockState());
            }
        }
    }

    /** The backstop behind the targets: hay and stone, red and white pennants at its ends. */
    private static void backstop(final Canvas c, final int g, final long seed)
    {
        final int x = WIDTH - 1;
        for (int z = 1; z <= DEPTH - 2; z++)
        {
            c.set(x, g, z, Blocks.STONE_BRICKS.defaultBlockState());
            c.set(x, g + 1, z, Blocks.HAY_BLOCK.defaultBlockState());
            c.set(x, g + 2, z, Blocks.HAY_BLOCK.defaultBlockState());
            c.set(x, g + 3, z, Palettes.PIERRE.get());
            c.set(x, g + 4, z, z % 2 == 0 ? Mat.kit("merlon_cite", Blocks.STONE_BRICK_WALL).facing(Direction.WEST) : Blocks.AIR.defaultBlockState());
        }
        for (final int z : new int[] {1, DEPTH - 2})
        {
            for (int h = 1; h <= 5; h++)
            {
                c.set(x - 1, g + h, z, Blocks.DARK_OAK_FENCE.defaultBlockState());
            }
            c.set(x - 1, g + 6, z, (z == 1 ? Blocks.RED_BANNER : Blocks.WHITE_BANNER).defaultBlockState());
        }
        // Spare targets and quiver barrels in the corners, out of the targets' way
        for (final int z : new int[] {0, DEPTH - 1})
        {
            c.set(x - 1, g + 1, z, Deco.CIBLE.facing(Direction.WEST));
            c.set(x - 3, g + 1, z, Blocks.BARREL.defaultBlockState());
        }
    }

    /** Terraced benches along the north side, with a striped awning, for those who watch. */
    private static void bleachers(final Canvas c, final int g, final long seed)
    {
        for (int x = 17; x <= 31; x++)
        {
            // Steps: three rows rising to the north
            c.set(x, g, 4, Palettes.PIERRE.get());
            c.set(x, g, 3, Palettes.PIERRE.get());
            c.set(x, g + 1, 3, Palettes.PLANCHER.get());
            c.set(x, g, 2, Palettes.PIERRE.get());
            c.set(x, g + 1, 2, Palettes.PIERRE.get());
            c.set(x, g + 2, 2, Palettes.PLANCHER.get());
            if ((x - 17) % 5 != 4)
            {
                c.set(x, g + 1, 4, Deco.BANC.facing(Direction.SOUTH));
                c.set(x, g + 2, 3, Deco.BANC.facing(Direction.SOUTH));
                c.set(x, g + 3, 2, Deco.BANC.facing(Direction.SOUTH));
            }
        }
        // Posts and an awning of red stripes over the rows
        for (final int x : new int[] {17, 24, 31})
        {
            c.set(x, g + 1, 1, Palettes.PIERRE.get());
            for (int h = 2; h <= 7; h++)
            {
                c.set(x, g + h, 1, Blocks.DARK_OAK_FENCE.defaultBlockState());
            }
        }
        for (int x = 17; x <= 31; x++)
        {
            c.set(x, g + 8, 1, Palettes.COLOMBAGE.axis(Direction.Axis.X));
            c.set(x, g + 8, 2, Mat.kit("auvent_raye_rouge", Blocks.RED_WOOL).facing(Direction.SOUTH));
            c.set(x, g + 8, 3, Mat.kit("auvent_raye_rouge", Blocks.WHITE_WOOL).facing(Direction.SOUTH));
        }
        for (final int x : new int[] {20, 28})
        {
            Brush.hangingLantern(c, x, g + 7, 2);
        }
        // Spectators' flower boxes along the front of the steps
        for (int x = 18; x <= 30; x += 4)
        {
            c.set(x, g + 1, 5, Palettes.JARDINIERE.get());
        }
    }

    /** The two-storey lodge: stone below, timber above, the lane side open in arcades, a balcony over the deck. */
    private static void lodge(final Canvas c, final Site s, final int g, final Palette p, final long seed, final Random r)
    {
        final int mid = g + 5;
        final int top = g + 9;
        final Timber pattern = Timber.CHEVRONS;

        // Foundation and floor
        c.fill(X0, g, Z0, X1, g, Z1, p.base().get());
        c.fill(X0 + 1, g, Z0 + 1, X1 - 1, g, Z1 - 1, p.floor().get());
        // Ground floor
        Brush.stoneWall(c, X0, Z1, X1, Z1, g + 1, mid - 1, p, seed);
        Brush.stoneWall(c, X0, Z0, X1, Z0, g + 1, mid - 1, p, seed);
        Brush.stoneWall(c, X0, Z0, X0, Z1, g + 1, mid - 1, p, seed);
        Brush.stoneWall(c, X1, Z0, X1, Z1, g + 1, mid - 1, p, seed);
        c.clear(X0 + 1, g + 1, Z0 + 1, X1 - 1, mid - 1, Z1 - 1);
        // Upper storey
        Brush.timberWall(c, X0, Z1, X1, Z1, mid, top, pattern, p);
        Brush.timberWall(c, X0, Z0, X1, Z0, mid, top, pattern, p);
        Brush.timberWall(c, X0, Z0, X0, Z1, mid, top, pattern, p);
        Brush.timberWall(c, X1, Z0, X1, Z1, mid, top, pattern, p);
        c.fill(X0 + 1, mid, Z0 + 1, X1 - 1, mid, Z1 - 1, p.floor().get());
        c.clear(X0 + 1, mid + 1, Z0 + 1, X1 - 1, top - 1, Z1 - 1);
        c.fill(X0 + 1, top, Z0 + 1, X1 - 1, top, Z1 - 1, p.floor().get());

        // The east arcade: a wide opening on the lane's axis, two smaller ones with sills
        for (final int[] arch : new int[][] {{4, 6}, {8, 10}, {12, 14}})
        {
            final boolean centre = arch[0] == 8;
            c.clear(X1, g + 1, arch[0], X1, g + 3, arch[1]);
            if (!centre)
            {
                for (int z = arch[0]; z <= arch[1]; z++)
                {
                    c.set(X1, g + 1, z, p.trim().get());
                    c.set(X1 + 1, g + 1, z, Palettes.JARDINIERE.get().hasProperty(net.minecraft.world.level.block.HorizontalDirectionalBlock.FACING)
                                              ? Palettes.JARDINIERE.get().setValue(net.minecraft.world.level.block.HorizontalDirectionalBlock.FACING, Direction.EAST)
                                              : Palettes.JARDINIERE.get());
                }
            }
            for (int z = arch[0] - 1; z <= arch[1] + 1; z++)
            {
                c.set(X1, g + 4, z, p.trim().get());
            }
        }
        // The upper east wall opens on the balcony
        Brush.door(c, X1, mid + 1, ANCHOR_Z, Direction.EAST, p.door(), false);
        Brush.balcony(c, X1, mid, ANCHOR_Z - 2, 5, Direction.EAST, p, seed);
        // Banners on both sides of the balcony door
        c.set(X1 + 1, mid + 2, ANCHOR_Z - 3, Deco.BANNIERE.facing(Direction.EAST));
        c.set(X1 + 1, mid + 2, ANCHOR_Z + 3, Deco.BANNIERE.facing(Direction.EAST));

        // Doors toward the street, south and west, with a small roof, a lantern and flowers each
        entrance(c, X0 + 5, Z1, Direction.SOUTH, 2, g, p, seed);
        entrance(c, ANCHOR_Z, X0, Direction.WEST, 1, g, p, seed);

        // Windows: the north wall and the corners get glazing, the street walls keep theirs beside the doors
        for (final int x : new int[] {3, 9})
        {
            Brush.window(c, x, g + 2, Z0, 2, 2, Direction.NORTH, p, true, true);
        }
        Brush.window(c, 3, g + 2, Z1, 2, 2, Direction.SOUTH, p, true, true);
        Brush.window(c, 8, g + 2, Z1, 2, 2, Direction.SOUTH, p, true, false);
        Brush.window(c, X0, g + 2, 4, 2, 2, Direction.WEST, p, true, true);
        Brush.window(c, X0, g + 2, 13, 2, 2, Direction.WEST, p, true, false);
        for (final int x : new int[] {3, 6, 9})
        {
            Brush.window(c, x, mid + 1, Z1, 1, 2, Direction.SOUTH, p, true, true);
            Brush.window(c, x, mid + 1, Z0, 1, 2, Direction.NORTH, p, true, false);
        }
        for (final int z : new int[] {4, 7, 12, 15})
        {
            Brush.window(c, X0, mid + 1, z, 1, 2, Direction.WEST, p, true, z % 2 == 0);
        }

        // The sign over the south door and the west one
        Devanture.put(c, X0 + 2, g + 5, Z1 + 1, Direction.SOUTH, "stand_de_tir");
        c.set(X0 - 1, g + 4, Z0 + 3, Deco.ENSEIGNE_CIBLE.facing(Direction.WEST));

        // Roof: ridge along the lane's cross axis, the east slope passing over the pergola's front beam
        Brush.roof(c, X0, Z0, X1, Z1, top, RoofKind.PIGNON_Z, 1, 1, p.roof(), p.plaster());
        gableWindows(c, top, p);
        Brush.chimney(c, X0 + 1, Z0 + 3, top + 1, top + 5, p);

        interior(c, g, mid, top, p, seed);
        pergola(c, g, mid);
    }

    private static void entrance(final Canvas c, final int a, final int b, final Direction out, final int reach, final int g, final Palette p, final long seed)
    {
        // (a, b): the door's cell in the wall; the wall's coordinate along z or x as the direction says
        final boolean south = out == Direction.SOUTH;
        final int x = south ? a : b;
        final int z = south ? b : a;
        Brush.door(c, x, g + 1, z, out, p.door(), south);
        // A small roof over the door, and with room enough for it two posts, flowers and a lantern
        final int[] along = Brush.alongOf(out);
        for (int i = -1; i <= 1; i++)
        {
            for (int step = 1; step <= reach; step++)
            {
                c.setIfAir(x + out.getStepX() * step + along[0] * i, g + 3, z + out.getStepZ() * step + along[1] * i, p.roof().slab().slab(false));
            }
        }
        if (reach >= 2)
        {
            for (final int i : new int[] {-2, 2})
            {
                final int ox = x + out.getStepX() * 2 + along[0] * i;
                final int oz = z + out.getStepZ() * 2 + along[1] * i;
                c.set(ox, g + 1, oz, Palettes.COLOMBAGE.axis(Direction.Axis.Y));
                c.set(ox, g + 2, oz, Palettes.COLOMBAGE.axis(Direction.Axis.Y));
                c.set(ox, g + 3, oz, p.roof().slab().slab(false));
                c.set(x + out.getStepX() + along[0] * i, g + 1, z + out.getStepZ() + along[1] * i, Brush.pottedFlower(seed, x + i, g, z));
            }
        }
        Brush.wallLantern(c, x + along[0] * 2, g + 2, z + along[1] * 2, out, p);
    }

    private static void gableWindows(final Canvas c, final int top, final Palette p)
    {
        final int cx = (X0 + X1) / 2;
        for (final int z : new int[] {Z0, Z1})
        {
            if (c.get(cx, top + 2, z).is(p.plaster().get().getBlock()))
            {
                c.set(cx, top + 2, z, p.window().get());
                c.set(cx, top + 3, z, p.window().get());
            }
        }
    }

    /** The lodge's inside: counter, vendor, fletching table, barrels, hay, mannequins, the board; the stairs; the loft. */
    private static void interior(final Canvas c, final int g, final int mid, final int top, final Palette p, final long seed)
    {
        // Stairs up along the west wall, from the south end
        Brush.flight(c, X0 + 1, Z1 - 1, g, mid, Direction.NORTH, Mat.of(Blocks.SPRUCE_STAIRS));
        for (int z = Z1 - 1; z >= Z1 - 5; z--)
        {
            c.set(X0 + 1, mid + 1, z, Blocks.AIR.defaultBlockState());
        }
        // Counter: a row of spruce with slabs on top, across the room, a gap at the south end to walk round
        for (int z = 6; z <= 12; z++)
        {
            c.set(6, g + 1, z, Blocks.SPRUCE_PLANKS.defaultBlockState());
            c.set(6, g + 2, z, Blocks.SPRUCE_SLAB.defaultBlockState());
        }
        c.set(6, g + 2, 6, Blocks.FLETCHING_TABLE.defaultBlockState());
        c.set(6, g + 1, 13, Blocks.BARREL.defaultBlockState());
        // Behind the counter: stock
        for (final int z : new int[] {4, 14})
        {
            c.set(9, g + 1, z, Blocks.BARREL.defaultBlockState());
            c.set(9, g + 2, z, Blocks.HAY_BLOCK.defaultBlockState());
        }
        c.set(10, g + 1, 3, Deco.MANNEQUIN.facing(Direction.WEST));
        c.set(10, g + 1, 15, Deco.MANNEQUIN.facing(Direction.WEST));
        c.set(3, g + 1, 4, Deco.CIBLE.facing(Direction.EAST));
        c.set(3, g + 1, 14, Deco.BANC.facing(Direction.WEST));
        c.set(3, g + 1, 11, Deco.BANC.facing(Direction.WEST));
        // The board of the best shooters: three blocks wide, three high, on the north wall, facing the room
        for (int x = 3; x <= 5; x++)
        {
            for (int y = g + 1; y <= g + 3; y++)
            {
                c.set(x, y, Z0 + 1, Deco.TABLEAU.facing(Direction.SOUTH));
            }
        }
        // Lights
        for (final int[] l : new int[][] {{4, 9}, {8, 9}, {6, 14}, {4, 5}})
        {
            c.set(l[0], mid - 1, l[1], Palettes.COLOMBAGE.axis(Direction.Axis.X));
            Brush.hangingLantern(c, l[0], mid - 2, l[1]);
        }
        // Loft: bed of hay, a bench, a chest, a lantern
        for (int x = 3; x <= 5; x++)
        {
            c.set(x, mid + 1, Z0 + 1, Blocks.HAY_BLOCK.defaultBlockState());
        }
        c.set(9, mid + 1, Z0 + 1, Blocks.BARREL.defaultBlockState());
        c.set(9, mid + 1, Z0 + 2, Blocks.CHEST.defaultBlockState().setValue(net.minecraft.world.level.block.ChestBlock.FACING, Direction.SOUTH));
        c.set(5, mid + 1, 9, Deco.BANC.facing(Direction.EAST));
        c.set(5, mid + 1, 11, Deco.BANC.facing(Direction.EAST));
        c.set(7, top - 1, 9, Palettes.COLOMBAGE.axis(Direction.Axis.X));
        Brush.hangingLantern(c, 7, top - 2, 9);
    }

    /** The deck in front of the arcade, a pergola over it dressed in leaves and flowers, lanterns, a rack of bows. */
    private static void deck(final Canvas c, final int g, final Palette p, final long seed)
    {
        for (int x = 12; x <= 15; x++)
        {
            for (int z = 3; z <= 15; z++)
            {
                c.set(x, g, z, Palettes.PLANCHER.get());
            }
        }
        // The step down at the front edge
        for (int z = 3; z <= 15; z++)
        {
            c.set(16, g, z, Blocks.SPRUCE_SLAB.defaultBlockState());
        }
        // Planters on the corners, a pair of benches by the wall
        for (final int z : new int[] {3, 15})
        {
            c.set(15, g + 1, z, Palettes.JARDINIERE.get());
        }
        c.set(12, g + 1, 4, Deco.BANC.facing(Direction.EAST));
        c.set(12, g + 1, 14, Deco.BANC.facing(Direction.EAST));
    }

    private static void pergola(final Canvas c, final int g, final int mid)
    {
        final int y = g + 4;
        for (final int z : new int[] {3, 6, 9, 12, 15})
        {
            for (int h = 1; h <= 3; h++)
            {
                c.set(15, g + h, z, Blocks.DARK_OAK_FENCE.defaultBlockState());
            }
            c.set(15, y, z, Palettes.COLOMBAGE.axis(Direction.Axis.X));
            for (int x = 12; x <= 14; x++)
            {
                c.set(x, y, z, Palettes.COLOMBAGE.axis(Direction.Axis.X));
            }
        }
        for (int z = 3; z <= 15; z++)
        {
            c.set(15, y, z, Palettes.COLOMBAGE.axis(Direction.Axis.Z));
            if (z % 3 != 0)
            {
                c.set(14, y, z, Blocks.AIR.defaultBlockState());
            }
            if (z % 2 == 0)
            {
                c.setIfAir(15, y + 1, z, Deco.leaves(Blocks.FLOWERING_AZALEA_LEAVES));
            }
            else
            {
                c.setIfAir(15, y + 1, z, Deco.leaves(Blocks.AZALEA_LEAVES));
            }
        }
        for (final int z : new int[] {5, 8, 11, 13})
        {
            Brush.hangingLantern(c, 15, y - 1, z);
        }
    }

    /** The lane's edges: stone walls topped with hedges, lamp posts, cherry trees along the street, flowers. */
    private static void edges(final Canvas c, final int g, final long seed)
    {
        final BlockState base = Palettes.PIERRE_USEE.get();
        for (int x = 13; x <= WIDTH - 2; x++)
        {
            for (final int z : new int[] {1, DEPTH - 2})
            {
                if (z == 1 && x >= 16 && x <= 32)
                {
                    continue; // the bleachers' posts stand there
                }
                c.set(x, g + 1, z, base);
            }
        }
        Deco.hedge(c, 13, DEPTH - 2, WIDTH - 2, DEPTH - 2, g + 1, 1);
        Deco.hedge(c, 33, 1, WIDTH - 2, 1, g + 1, 1);
        Deco.hedge(c, 13, 1, 15, 1, g + 1, 1);
        // Lamp posts at intervals, on the wall
        for (int x = 18; x <= WIDTH - 4; x += 8)
        {
            Deco.lamp(c, x, g + 1, DEPTH - 2, 2);
        }
        // Trees on the street side and at the far corners
        Deco.tree(c, 21, g, DEPTH - 3, seed, true);
        Deco.tree(c, 30, g, DEPTH - 3, seed + 3, false);
        Deco.tree(c, 37, g, DEPTH - 3, seed + 5, true);
        Deco.tree(c, 36, g, 3, seed + 9, true);
        // A yard of flowers between the two doors
        for (int x = 0; x <= 12; x++)
        {
            for (final int z : new int[] {0, DEPTH - 1})
            {
                if (Brush.noise(seed, x, g, z) < 0.6)
                {
                    c.set(x, g + 1, z, Brush.flower(seed, x, g, z));
                }
            }
        }
    }
}
