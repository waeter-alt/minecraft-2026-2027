package fr.kodistan.interregne.cite.jeux;

import fr.kodistan.interregne.cite.build.Brush;
import fr.kodistan.interregne.cite.build.Brush.RoofKind;
import fr.kodistan.interregne.cite.build.Brush.Timber;
import fr.kodistan.interregne.cite.build.Canvas;
import fr.kodistan.interregne.cite.build.CiteStructure;
import fr.kodistan.interregne.cite.build.Devanture;
import fr.kodistan.interregne.cite.build.Geant;
import fr.kodistan.interregne.cite.build.Mat;
import fr.kodistan.interregne.cite.build.Palette;
import fr.kodistan.interregne.cite.build.Palettes;
import fr.kodistan.interregne.cite.build.Site;
import net.minecraft.core.Direction;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.StairBlock;
import net.minecraft.world.level.block.state.properties.Half;

import java.util.List;

/**
 * The archery range (n° 25), a closed hall after the shooting gallery of Ocarina of Time (cite-retouches-1): timber frame
 * over a stone base, red tiles, the giant target sign on the front. Its plot is the back of the lot it shares with the
 * Entrepôts de la Couronne: 27 × 17, the door on the passage along the lot's north edge (plan-circulation.json).
 * <p>
 * Frame (facing south, the door at z = 15): walls x 1…25, z 3…15. Inside, one room: the hall x 2…7 (the shooting master's
 * counter facing the door, the master archer's corner with his bows, the board of the best shooters), then, past a low
 * arch, the lane x 8…24, z 4…14 under a ceiling at the floor + 9, closed at its far end by the painted desert backdrop.
 * <p>
 * Contract with the game: the single {@code pas_de_tir} block stands at ({@link #ANCHOR_X}, {@link #ANCHOR_Z}) facing +x;
 * nothing is built in the shooting volume, x {@link #ANCHOR_X} + 1 … {@link #LANE_FREE_END}, z {@link #ANCHOR_Z} ±
 * {@link #LANE_HALF}, from the floor + 1 to the floor + {@link #SHOT_HEIGHT}. The targets of {@link ArcheryRange} must stay
 * in it: a depth of at most {@link #MAX_DEPTH}, a run of at most {@link #LANE_HALF} - 0.5 to each side of the axis.
 */
public final class StandDeTir implements CiteStructure
{
    public static final String ID = "stand_de_tir";

    public static final int WIDTH = 27;
    public static final int DEPTH = 17;
    /** The pas de tir block, at the hall's edge, on the lane's axis. */
    public static final int ANCHOR_X = 7;
    public static final int ANCHOR_Z = 9;
    /** The lane reaches LANE_HALF blocks to each side of its axis (11 wide). */
    public static final int LANE_HALF = 5;
    /** The last column of the shooting volume; the backdrop hangs one column further, against the far wall. */
    public static final int LANE_FREE_END = 23;
    /** The shooting volume rises this high above the floor. */
    public static final int SHOT_HEIGHT = 4;
    /** Farthest target plane the lane leaves room for (one free column behind it). */
    public static final int MAX_DEPTH = LANE_FREE_END - ANCHOR_X - 1;
    /** The door bay in the front wall, x DOOR_X … DOOR_X + 3, the floor + 1 … + DOOR_H: the size of the other shops' doors. */
    public static final int DOOR_X = 2;
    public static final int DOOR_H = 5;

    static final int X0 = 1;
    static final int X1 = 25;
    static final int ZB = 3;
    static final int ZF = 15;
    private static final int BACKDROP_X = LANE_FREE_END + 1;
    /** The target rows of the design (7, 11-12 and 15 blocks out): dark rails in the floor, under the targets. */
    public static final List<Integer> TARGET_ROWS = List.of(7, 11, 12, 15);
    /**
     * The lane's lamps hang at the floor + LAMP_Y, just over the shooting volume, under cross beams at these x (one over each
     * target plane but 19, which takes the light of 18): a lustre on the axis, a lantern by each wall (z ZB + 2 and ZF - 2).
     */
    public static final int LAMP_Y = SHOT_HEIGHT + 1;
    public static final List<Integer> LAMP_X = List.of(10, 14, 18, 22);

    @Override
    public int clearHeight()
    {
        return 34;
    }

    @Override
    public List<Sample> samples()
    {
        return List.of(new Sample("stand", WIDTH, DEPTH, 25));
    }

    @Override
    public void build(final Site s)
    {
        final Canvas c = s.canvas();
        final long seed = s.seed();
        final int g = s.y();
        final Palette p = Palettes.COLOMBAGES.withRoof(Palettes.TUILE_ROUGE).withTimber(Palettes.COLOMBAGE).withShutter(Palettes.VOLET_ROUGE)
          .withDoor(Palettes.PORTE_SOMBRE);
        final int ceiling = g + 9;

        ground(c, s, g, seed);
        shell(c, g, ceiling, p, seed);
        lane(c, g, ceiling);
        hall(c, s, g, ceiling);
        front(c, g, p);
        yard(c, g);
        Brush.roof(c, X0, ZB, X1, ZF, ceiling + 1, RoofKind.PIGNON_X, 1, 1, p.roof(), p.plaster());

        // The shooting position: the marker block the game reads, facing the targets
        c.set(ANCHOR_X, g + 1, ANCHOR_Z, Deco.PAS_DE_TIR.facing(Direction.EAST));
        s.counter(ANCHOR_X, g + 1, ANCHOR_Z, Direction.EAST, "interregne:" + ArcheryRange.BLOCK);
        c.set(ANCHOR_X, g + 1, ANCHOR_Z, Blocks.AIR.defaultBlockState());
    }

    /** Level ground under the plot, grass behind the hall, a paved strip along the front. */
    private static void ground(final Canvas c, final Site s, final int g, final long seed)
    {
        for (int x = 0; x < WIDTH; x++)
        {
            for (int z = 0; z < DEPTH; z++)
            {
                for (int y = Math.min(s.ground(x, z), g); y < g; y++)
                {
                    c.set(x, y, z, Blocks.DIRT.defaultBlockState());
                }
                c.set(x, g, z, z > ZF ? Deco.PAVE_B.get() : Blocks.GRASS_BLOCK.defaultBlockState());
                c.clear(x, g + 1, z, x, g + 22, z);
            }
        }
        Deco.meadow(c, 0, 0, WIDTH - 1, ZB - 2, g, seed, 0.25);
    }

    /** Stone base, timber-framed storey, the ceiling over the whole room, windows. */
    private static void shell(final Canvas c, final int g, final int ceiling, final Palette p, final long seed)
    {
        c.fill(X0, g, ZB, X1, g, ZF, p.base().get());
        final int[][] walls = {{X0, ZF, X1, ZF}, {X0, ZB, X1, ZB}, {X0, ZB, X0, ZF}, {X1, ZB, X1, ZF}};
        for (final int[] w : walls)
        {
            Brush.stoneWall(c, w[0], w[1], w[2], w[3], g + 1, g + 3, p, seed);
            Brush.timberWall(c, w[0], w[1], w[2], w[3], g + 4, ceiling, Timber.CROIX, p);
        }
        c.clear(X0 + 1, g + 1, ZB + 1, X1 - 1, ceiling - 1, ZF - 1);
        c.fill(X0 + 1, ceiling, ZB + 1, X1 - 1, ceiling, ZF - 1, p.floor().get());

        // High windows over the lane (above the shooting volume), low ones in the hall's end wall
        for (final int x : new int[] {11, 15, 19, 23})
        {
            Brush.window(c, x, g + 6, ZB, 1, 2, Direction.NORTH, p, true, false);
        }
        for (final int x : new int[] {20, 23})
        {
            Brush.window(c, x, g + 6, ZF, 1, 2, Direction.SOUTH, p, true, false);
        }
        for (final int z : new int[] {6, 12})
        {
            Brush.window(c, X0, g + 2, z, 1, 2, Direction.WEST, p, true, true);
        }
    }

    /**
     * The lane: sand underfoot with the dark rails of the target rows, the low arch that frames the view from the pas de
     * tir, the lit cross beams, lamps hung high along the walls, the desert backdrop over the whole far wall. Nothing in the
     * shooting volume.
     * <p>
     * Lighting (cite-retouches-3: the room was too dark under Solas). Block light loses 1 per block of Manhattan distance,
     * so a lamp must be within 4 blocks of a target: the lamps hang at the floor + {@link #LAMP_Y}, right over the shooting
     * volume, from a timber cross beam at the floor + 6 at each x of {@link #LAMP_X}, like the arch's beam. Computed source by
     * source (beams, arch, counter and backdrop as obstacles), checked by the GameTest tirSalleEclairee: at the centre of the
     * target planes x 14 / 18 / 19 / 22, 11 / 11 / 10 / 11 at the floor + 1 and 12 / 12 / 11 / 12 at the floor + 2; on the
     * lane's sand at the floor + 1, 7 at the least (between two rows of lamps) and 11 at most, so the targets stand out
     * without the floor glaring; 14 only just under a lamp, at the top of the shooting volume.
     */
    private static void lane(final Canvas c, final int g, final int ceiling)
    {
        for (int x = ANCHOR_X + 1; x <= BACKDROP_X; x++)
        {
            for (int z = ZB + 1; z <= ZF - 1; z++)
            {
                c.set(x, g, z, (x + z) % 5 == 0 ? Blocks.SANDSTONE.defaultBlockState() : Blocks.SMOOTH_SANDSTONE.defaultBlockState());
            }
        }
        for (final int depth : TARGET_ROWS)
        {
            for (int z = ANCHOR_Z - LANE_HALF + 1; z <= ANCHOR_Z + LANE_HALF - 1; z++)
            {
                c.set(ANCHOR_X + depth, g, z, Blocks.POLISHED_BLACKSTONE.defaultBlockState());
            }
        }
        // The arch: a beam at the floor + 6 and its header up to the ceiling, a corbel against each wall
        final int ax = ANCHOR_X + 1;
        for (int z = ZB + 1; z <= ZF - 1; z++)
        {
            c.set(ax, g + 6, z, Palettes.COLOMBAGE.axis(Direction.Axis.Z));
            for (int y = g + 7; y < ceiling; y++)
            {
                c.set(ax, y, z, Palettes.CREPI_CREME.get());
            }
        }
        c.set(ax, g + 5, ZB + 1, Blocks.SPRUCE_STAIRS.defaultBlockState().setValue(StairBlock.FACING, Direction.SOUTH).setValue(StairBlock.HALF, Half.TOP));
        c.set(ax, g + 5, ZF - 1, Blocks.SPRUCE_STAIRS.defaultBlockState().setValue(StairBlock.FACING, Direction.NORTH).setValue(StairBlock.HALF, Half.TOP));
        // Cross beams over the lane, each with a lustre on the axis and a lantern by each wall, all over the shooting volume
        for (final int x : LAMP_X)
        {
            for (int z = ZB + 1; z <= ZF - 1; z++)
            {
                c.set(x, g + LAMP_Y + 1, z, Palettes.COLOMBAGE.axis(Direction.Axis.Z));
            }
            c.set(x, g + LAMP_Y, ANCHOR_Z, Deco.LUSTRE.get());
            Brush.hangingLantern(c, x, g + LAMP_Y, ZB + 2);
            Brush.hangingLantern(c, x, g + LAMP_Y, ZF - 2);
        }
        // Lamps hung from the ceiling along both walls, well above the shooting volume
        for (int x = 11; x <= 23; x += 4)
        {
            Brush.hangingLantern(c, x, ceiling - 1, ZB + 1);
            Brush.hangingLantern(c, x, ceiling - 1, ZF - 1);
        }
        // The painted desert over the far wall, its anchor on the lane's axis
        Geant.put(c, "toile_desert", BACKDROP_X, g + 1, ANCHOR_Z, Direction.WEST);
    }

    /**
     * The hall: the shooting master's counter facing the door, the master archer's corner (fletching table, mannequin,
     * stock), the board of the best shooters on the end wall, lanterns. The way from the door to the pas de tir stays clear.
     */
    private static void hall(final Canvas c, final Site s, final int g, final int ceiling)
    {
        c.fill(X0 + 1, g, ZB + 1, ANCHOR_X, g, ZF - 1, Palettes.PLANCHER.get());
        final int y = g + 1;
        // The shooting master behind his counter, facing the door
        for (int x = X0 + 1; x <= X0 + 4; x++)
        {
            c.set(x, y, ZB + 3, Blocks.SPRUCE_PLANKS.defaultBlockState());
            c.set(x, y + 1, ZB + 3, Blocks.SPRUCE_SLAB.defaultBlockState());
        }
        s.vendor(X0 + 2, y, ZB + 2, Direction.SOUTH, "maitre_du_tir");
        c.set(X0 + 1, y, ZB + 1, Blocks.BARREL.defaultBlockState());
        c.set(X0 + 4, y, ZB + 1, Blocks.BARREL.defaultBlockState());
        c.set(X0 + 4, y + 1, ZB + 1, Blocks.HAY_BLOCK.defaultBlockState());
        c.set(X0 + 1, y, ZB + 2, Deco.CIBLE.facing(Direction.SOUTH));

        // The master archer's corner, by the front wall: his counter, a fletching table, a mannequin, his stock
        for (int z = ZF - 3; z <= ZF - 1; z++)
        {
            c.set(ANCHOR_X - 1, y, z, Blocks.SPRUCE_PLANKS.defaultBlockState());
            c.set(ANCHOR_X - 1, y + 1, z, Blocks.SPRUCE_SLAB.defaultBlockState());
        }
        c.set(ANCHOR_X - 1, y + 1, ZF - 3, Blocks.FLETCHING_TABLE.defaultBlockState());
        s.vendor(ANCHOR_X, y, ZF - 2, Direction.WEST, ArcheryService.VENDOR);
        c.set(ANCHOR_X, y, ZF - 1, Deco.MANNEQUIN.facing(Direction.WEST));
        c.set(ANCHOR_X, y, ZF - 3, Blocks.BARREL.defaultBlockState());

        // The board of the best shooters on the end wall, facing the room
        for (int z = ANCHOR_Z - 1; z <= ANCHOR_Z + 1; z++)
        {
            for (int h = y; h <= y + 2; h++)
            {
                c.set(X0 + 1, h, z, Deco.TABLEAU.facing(Direction.EAST));
            }
        }
        s.animal(X0 + 1, y + 1, ANCHOR_Z, "minecraft:text_display", ArcheryBoard.MARKER);
        // The bench under the end wall's front window, out of the way in from the wide door
        c.set(X0 + 1, y, ZF - 3, Deco.BANC.facing(Direction.EAST));

        for (final int[] l : new int[][] {{4, 6}, {4, 12}, {6, 9}})
        {
            Brush.hangingLantern(c, l[0], ceiling - 1, l[1]);
        }
        // Two lanterns lower down on chains, over the counter and beside the pas de tir, above head height: 10 in front of the
        // counter and 9 on the pas de tir at the floor + 1 (cite-retouches-3). The second hangs two blocks off the lane's
        // axis, on the counter's side: on the axis it stood in the middle of the shooter's view down the lane
        for (final int[] l : new int[][] {{X0 + 2, ZB + 3}, {ANCHOR_X, ANCHOR_Z - 2}})
        {
            for (int h = g + LAMP_Y + 1; h < ceiling; h++)
            {
                c.set(l[0], h, l[1], Blocks.CHAIN.defaultBlockState());
            }
            Brush.hangingLantern(c, l[0], g + LAMP_Y, l[1]);
        }
    }

    /**
     * The front on the passage: the great door of the shops (4 × 5) near the hall's end, a lantern beside it, the name
     * sign over it, the trade's emblem beside the door, the giant target on the lane's side of the wall, pennants under
     * the eaves, flower boxes either side of the door.
     */
    private static void front(final Canvas c, final int g, final Palette p)
    {
        c.clear(DOOR_X, g + 1, ZF, DOOR_X + 3, g + DOOR_H, ZF);
        Geant.put(c, "vantail_bois_4x5", DOOR_X + 1, g + 1, ZF, Direction.SOUTH);
        Brush.doubleDoor(c, DOOR_X + 1, g + 1, ZF, Direction.SOUTH, p.door());
        Brush.wallLantern(c, X0, g + 3, ZF, Direction.SOUTH, p);
        // The name sign under the eaves (x 1…9, the floor + 7 … + 9), the emblem one column clear of it and of the door
        Geant.put(c, "enseigne_stand_tir", X0 + 4, g + 7, ZF + 1, Direction.SOUTH);
        Devanture.put(c, DOOR_X + 5, g + 5, ZF + 1, Direction.SOUTH, "stand_de_tir");
        // The giant target hangs on the wall over the lane's side of the front
        Geant.put(c, "enseigne_cible_geante", 13, g + 2, ZF + 1, Direction.SOUTH);
        for (int x = 18; x <= 24; x++)
        {
            c.setIfAir(x, g + 9, ZF + 1, Mat.kit("fanion", Blocks.AIR).facing(Direction.SOUTH));
        }
        c.set(DOOR_X - 1, g + 1, ZF + 1, Palettes.JARDINIERE.get());
        c.set(DOOR_X + 4, g + 1, ZF + 1, Palettes.JARDINIERE.get());
    }

    /** Behind the hall: hay, barrels of arrows and a spare target against the back wall. */
    private static void yard(final Canvas c, final int g)
    {
        for (final int x : new int[] {3, 9, 16})
        {
            c.set(x, g + 1, ZB - 1, Blocks.HAY_BLOCK.defaultBlockState());
            c.set(x + 1, g + 1, ZB - 1, Blocks.BARREL.defaultBlockState());
        }
        c.set(22, g + 1, ZB - 1, Deco.CIBLE.facing(Direction.NORTH));
    }
}
