package fr.kodistan.interregne.cite.sud;

import fr.kodistan.interregne.cite.CitePlan;
import fr.kodistan.interregne.cite.build.Brush;
import fr.kodistan.interregne.cite.build.Brush.RoofKind;
import fr.kodistan.interregne.cite.build.Brush.Timber;
import fr.kodistan.interregne.cite.build.Canvas;
import fr.kodistan.interregne.cite.build.CiteStructure;
import fr.kodistan.interregne.cite.build.Mat;
import fr.kodistan.interregne.cite.build.Palette;
import fr.kodistan.interregne.cite.build.Palettes;
import fr.kodistan.interregne.cite.build.Site;
import net.minecraft.core.Direction;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.RailBlock;
import net.minecraft.world.level.block.state.properties.RailShape;

import java.util.List;

import static fr.kodistan.interregne.cite.sud.Bati.st;

/**
 * The archery range (n° 25): a clubhouse at the street end (the master archer's shop, trophies, a scoreboard wall facing
 * the lanes) and, beside it, three 30-block lanes running along the street: a covered shooting deck, open lanes of sand
 * and grass between low fences, distance stripes at 10, 20 and 30 blocks, fixed targets on stands at the far end and a
 * hay butt behind them. The zone is built so that the archery mini-game can take over the range without a single block
 * to move: see {@code mod/docs/cite-imperiale-stand-de-tir.md} for the reserved volumes (shooting line, lanes, rail of the
 * moving targets, scoreboard panel) in plot and plan coordinates.
 * <p>
 * Plot frame: 45 × 20. The clubhouse at the west end (x 1…10), the deck from x = 12, the lanes along x, the street at z = 19.
 */
public final class StandDeTir implements CiteStructure
{
    public static final String ID = "sud_stand_de_tir";

    /** Local x of the shooting line: the shooter stands on x = LINE and shoots toward +x. */
    public static final int LINE     = 20;
    /** First and last local z of each lane (3 lanes, 3 wide, a fence between them). */
    public static final int[][] LANES = {{4, 6}, {8, 10}, {12, 14}};
    /** Local x of the fixed targets, 30 blocks from the shooting line... */
    public static final int TARGET_X = LINE + 20;
    /** ...and of the rail the moving targets travel on, just behind them: z from RAIL_Z0 to RAIL_Z1 at x = RAIL_X. */
    public static final int RAIL_X   = LINE + 22;
    public static final int RAIL_Z0  = 3;
    public static final int RAIL_Z1  = 15;
    /** The scoreboard panel on the clubhouse's east wall: x = PANEL_X, z PANEL_Z0…PANEL_Z1, y yg + 3…yg + 6, facing +x. */
    public static final int PANEL_X  = 11;
    public static final int PANEL_Z0 = 6;
    public static final int PANEL_Z1 = 12;

    private static final int X0 = 1;
    private static final int X1 = 10;
    private static final int ZB = 4;
    private static final int ZF = 16;

    @Override
    public int clearHeight()
    {
        return 26;
    }

    @Override
    public List<Sample> samples()
    {
        return List.of(new Sample("stand", 45, 20, 25));
    }

    @Override
    public void build(final Site site)
    {
        final Canvas c = site.canvas();
        final long seed = site.seed();
        final int yg = site.ground(5, 19);
        final int f1 = yg + 5;
        final int f2 = yg + 9;
        final Palette p = Palettes.COLOMBAGES.withRoof(Palettes.TUILE_ROUGE).withTimber(Palettes.COLOMBAGE).withShutter(Palettes.VOLET_VERT);

        Bati.yard(c, 0, 0, 44, 19, yg, seed);
        range(c, yg, seed);

        // Clubhouse: stone foot, plaster and timber above, a red hip roof
        c.fill(X0, yg, ZB, X1, yg, ZF, p.base().get());
        for (final int[] w : new int[][] {{X0, ZF, X1, ZF}, {X0, ZB, X1, ZB}, {X0, ZB, X0, ZF}, {X1, ZB, X1, ZF}})
        {
            Brush.stoneWall(c, w[0], w[1], w[2], w[3], yg + 1, yg + 2, p, seed);
            Brush.timberWall(c, w[0], w[1], w[2], w[3], yg + 3, f1, Timber.CROIX, p);
            Brush.timberWall(c, w[0], w[1], w[2], w[3], f1, f2, Timber.CHEVRONS, p);
        }
        for (final int y : new int[] {yg, f1, f2})
        {
            c.fill(X0 + 1, y, ZB + 1, X1 - 1, y, ZF - 1, y == yg ? Bati.PAVE_PLACE.get() : p.floor().get());
        }
        c.clear(X0 + 1, yg + 1, ZB + 1, X1 - 1, f1 - 1, ZF - 1);
        c.clear(X0 + 1, f1 + 1, ZB + 1, X1 - 1, f2 - 1, ZF - 1);
        Brush.door(c, 5, yg + 1, ZF, Direction.SOUTH, p.door(), false);
        for (final int x : new int[] {2, 8})
        {
            Brush.window(c, x, yg + 2, ZF, 2, 2, Direction.SOUTH, p, true, true);
            Brush.window(c, x, f1 + 1, ZF, 2, 2, Direction.SOUTH, p, true, true);
        }
        Brush.window(c, 4, f1 + 1, ZF, 2, 2, Direction.SOUTH, p, true, false);
        for (final int z : new int[] {6, 10, 13})
        {
            Brush.window(c, X0, yg + 2, z, 1, 2, Direction.WEST, p, true, false);
            Brush.window(c, X0, f1 + 1, z, 1, 2, Direction.WEST, p, true, false);
        }
        Brush.wallLantern(c, 3, yg + 3, ZF, Direction.SOUTH, p);
        Brush.wallLantern(c, 7, yg + 3, ZF, Direction.SOUTH, p);
        Bati.sign(c, 5, yg + 4, ZF + 1, Direction.SOUTH, "enseigne_cible", Blocks.SPRUCE_WALL_SIGN);
        final int top = Brush.roof(c, X0, ZB, X1, ZF, f2, RoofKind.CROUPE, 1, 1, p.roof(), null);
        Bati.kit(c, 5, top + 1, 10, Direction.SOUTH, "girouette", Blocks.LIGHTNING_ROD);
        Bati.kit(c, 5, top + 1, 10, Direction.SOUTH, "girouette", Blocks.LIGHTNING_ROD);
        for (int y = f2; y <= f2 + 5; y++)
        {
            c.set(X1 - 1, y, ZB + 1, Palettes.CHEMINEE.get());
        }
        c.set(X1 - 1, f2 + 6, ZB + 1, st(Blocks.CAMPFIRE).setValue(net.minecraft.world.level.block.CampfireBlock.LIT, true)
                                         .setValue(net.minecraft.world.level.block.CampfireBlock.SIGNAL_FIRE, false));

        scoreboard(c, yg);
        interior(c, site, yg, f1, f2, p, seed);
        yardFront(c, yg, seed);
        Bati.retain(c, site, yg, seed);
        Bati.ramp(c, site, 4, 6, yg, seed);
    }

    // ---------------------------------------------------------------- The range

    private static void range(final Canvas c, final int yg, final long seed)
    {
        // Lanes: sand, grass between them, low fences between lanes and along the sides
        for (int x = 12; x <= 44; x++)
        {
            for (int z = 2; z <= 16; z++)
            {
                final boolean lane = laneOf(z) >= 0;
                if (x >= 12 && x <= LINE - 1 && z >= 3 && z <= 15)
                {
                    c.set(x, yg, z, st(Blocks.SPRUCE_PLANKS));
                    continue;
                }
                if (lane && x >= LINE)
                {
                    c.set(x, yg, z, Brush.noise(seed, x, yg, z) < 0.5 ? st(Blocks.SAND) : st(Blocks.COARSE_DIRT));
                }
                else if (x >= LINE)
                {
                    if (Brush.noise(seed + 3, x, yg, z) < 0.25)
                    {
                        Bati.flowerPatch(c, x, yg, z, seed);
                    }
                    else
                    {
                        c.set(x, yg, z, st(Blocks.GRASS_BLOCK));
                    }
                }
            }
        }
        for (int x = LINE; x <= 43; x++)
        {
            for (final int z : new int[] {3, 7, 11, 15})
            {
                c.set(x, yg + 1, z, x % 5 == 0 ? st(Blocks.SPRUCE_FENCE) : st(Blocks.SPRUCE_FENCE));
            }
        }
        // Distance stripes at 10, 20 and 30 blocks from the line, painted across each lane
        for (final int[] lane : LANES)
        {
            for (final int d : new int[] {10, 20})
            {
                for (int z = lane[0]; z <= lane[1]; z++)
                {
                    c.set(LINE + d, yg, z, st(d == 10 ? Blocks.WHITE_CONCRETE : Blocks.RED_CONCRETE));
                }
            }
            for (int z = lane[0]; z <= lane[1]; z++)
            {
                c.set(LINE, yg, z, st(Blocks.YELLOW_CONCRETE));
            }
        }
        // Fixed targets on stands, in front of the hay butt; one tall stake at each distance with a lantern
        for (final int[] lane : LANES)
        {
            final int z = (lane[0] + lane[1]) / 2;
            c.set(TARGET_X, yg + 1, z, st(Blocks.SPRUCE_FENCE));
            c.set(TARGET_X, yg + 2, z, st(Blocks.SPRUCE_FENCE));
            Bati.kit(c, TARGET_X + 0, yg + 3, z, Direction.WEST, "cible_tir", Blocks.TARGET);
        }
        for (final int d : new int[] {10, 20})
        {
            for (final int z : new int[] {3, 7, 11, 15})
            {
                c.set(LINE + d, yg + 2, z, st(Blocks.SPRUCE_FENCE));
                c.set(LINE + d, yg + 3, z, Bati.lantern(Blocks.LANTERN, false));
            }
        }
        // The hay butt behind the targets
        for (int z = 2; z <= 16; z++)
        {
            for (int x = 43; x <= 44; x++)
            {
                for (int h = 1; h <= 3; h++)
                {
                    c.set(x, yg + h, z, h == 3 && (z % 2 == 0) ? st(Blocks.AIR) : st(Blocks.HAY_BLOCK));
                }
            }
        }
        // Rail of the moving targets, across the three lanes: reserved, bedded in stone, empty of anything else
        for (int z = RAIL_Z0; z <= RAIL_Z1; z++)
        {
            c.set(RAIL_X - 1, yg, z, st(Blocks.STONE_BRICKS));
            c.set(RAIL_X, yg, z, st(Blocks.SMOOTH_STONE));
            c.set(RAIL_X, yg + 1, z, st(Blocks.RAIL).setValue(RailBlock.SHAPE, RailShape.NORTH_SOUTH));
        }
        c.set(RAIL_X, yg + 1, RAIL_Z0 - 1, st(Blocks.STONE_BRICKS));
        c.set(RAIL_X, yg + 1, RAIL_Z1 + 1, st(Blocks.STONE_BRICKS));
        c.set(RAIL_X, yg, RAIL_Z0 - 1, st(Blocks.STONE_BRICKS));
        c.set(RAIL_X, yg, RAIL_Z1 + 1, st(Blocks.STONE_BRICKS));
        // The covered shooting deck: planks, a shed roof sloping down to the street side, posts, benches and racks
        deck(c, yg, seed);
        // Bleachers beside the lanes, and the street fence
        for (int x = 24; x <= 38; x++)
        {
            c.set(x, yg + 1, 17, st(Blocks.SPRUCE_FENCE));
            if (x % 6 == 0)
            {
                c.set(x, yg + 1, 18, Bati.BANC.stairs(Direction.NORTH, false));
            }
        }
        c.set(31, yg + 1, 17, st(Blocks.SPRUCE_FENCE_GATE).setValue(net.minecraft.world.level.block.FenceGateBlock.FACING, Direction.NORTH));
        // Trees and hedges along the back, flags along the lanes
        for (final int x : new int[] {16, 26, 36})
        {
            tree(c, x, 1, yg);
        }
        for (int x = 22; x <= 42; x += 5)
        {
            c.set(x, yg + 1, 16, st(Blocks.SPRUCE_FENCE));
            c.set(x, yg + 2, 16, st(Blocks.SPRUCE_FENCE));
            c.set(x, yg + 3, 16, st(Blocks.SPRUCE_FENCE));
            c.set(x, yg + 4, 16, st(Blocks.RED_BANNER));
        }
    }

    private static int laneOf(final int z)
    {
        for (int i = 0; i < LANES.length; i++)
        {
            if (z >= LANES[i][0] && z <= LANES[i][1])
            {
                return i;
            }
        }
        return -1;
    }

    private static void deck(final Canvas c, final int yg, final long seed)
    {
        final int x0 = 12;
        final int x1 = LINE - 1;
        final Mat roof = Palettes.TUILE_ROUGE.stairs();
        // Posts on two lines, beams along the deck, a flat roof of tile slabs edged with a row of stairs
        for (final int x : new int[] {x0 + 1, x1})
        {
            for (final int z : new int[] {3, 7, 11, 15})
            {
                for (int y = yg + 1; y <= yg + 3; y++)
                {
                    c.set(x, y, z, st(Blocks.STRIPPED_DARK_OAK_LOG).setValue(net.minecraft.world.level.block.RotatedPillarBlock.AXIS, Direction.Axis.Y));
                }
            }
        }
        for (final int z : new int[] {3, 7, 11, 15})
        {
            for (int x = x0 + 1; x <= x1; x++)
            {
                c.set(x, yg + 4, z, st(Blocks.STRIPPED_DARK_OAK_LOG).setValue(net.minecraft.world.level.block.RotatedPillarBlock.AXIS, Direction.Axis.X));
            }
        }
        for (int x = x0; x <= x1 + 1; x++)
        {
            for (int z = 2; z <= 16; z++)
            {
                final boolean edgeX = x == x1 + 1;
                final boolean edgeZ = z == 2 || z == 16;
                c.set(x, yg + 5, z, edgeX ? roof.stairs(Direction.WEST, false) : edgeZ ? roof.stairs(z == 2 ? Direction.SOUTH : Direction.NORTH, false) : roof.slab(false));
                if (edgeX || edgeZ)
                {
                    c.roof(x, yg + 5, z);
                }
                if (!edgeX && !edgeZ)
                {
                    c.set(x, yg + 5, z, Palettes.TUILE_ROUGE.full().get());
                }
                // Beams along the edges so the roof is tied to the posts
                if (z == 2 || z == 16)
                {
                    c.setIfAir(x, yg + 4, z, st(Blocks.STRIPPED_DARK_OAK_LOG).setValue(net.minecraft.world.level.block.RotatedPillarBlock.AXIS, Direction.Axis.X));
                }
            }
        }
        // Racks, barrels and fletching tables on the deck, a bench along the clubhouse wall, lanterns under the roof
        for (final int z : new int[] {5, 9, 13})
        {
            c.set(x1 - 1, yg + 1, z, st(Blocks.BARREL));
            c.set(x1 - 2, yg + 1, z, st(Blocks.FLETCHING_TABLE));
        }
        for (final int z : new int[] {3, 7, 11, 15})
        {
            c.set(x1 - 3, yg + 3, z, Bati.lantern(Blocks.LANTERN, true));
        }
        for (int z = 4; z <= 14; z += 2)
        {
            c.set(x0, yg + 1, z, Bati.BANC.stairs(Direction.WEST, false));
        }
        // The shooting line itself: a plank edge with a rail the archers lean on
        for (int z = 3; z <= 15; z++)
        {
            if (z % 4 != 3)
            {
                c.set(x1 + 1, yg, z, st(Blocks.SPRUCE_SLAB));
            }
        }
    }

    private static void tree(final Canvas c, final int x, final int z, final int yg)
    {
        final net.minecraft.world.level.block.state.BlockState leaves = st(Blocks.OAK_LEAVES).setValue(net.minecraft.world.level.block.LeavesBlock.PERSISTENT, true);
        for (int y = 1; y <= 4; y++)
        {
            c.set(x, yg + y, z, st(Blocks.OAK_LOG));
        }
        for (int dy = 3; dy <= 6; dy++)
        {
            final int r = dy == 6 ? 1 : 2;
            for (int dx = -r; dx <= r; dx++)
            {
                for (int dz = -r; dz <= r; dz++)
                {
                    if (Math.abs(dx) + Math.abs(dz) <= r + 1 && z + dz >= 0 && (dx != 0 || dz != 0 || dy > 4))
                    {
                        c.setIfAir(x + dx, yg + dy, z + dz, leaves);
                    }
                }
            }
        }
    }

    // ---------------------------------------------------------------- Scoreboard panel

    /** The panel reserved on the clubhouse's east wall: a black board in a gold frame; the mini-game writes on it. */
    private static void scoreboard(final Canvas c, final int yg)
    {
        for (int z = PANEL_Z0 - 1; z <= PANEL_Z1 + 1; z++)
        {
            for (int y = yg + 2; y <= yg + 7; y++)
            {
                final boolean frame = z == PANEL_Z0 - 1 || z == PANEL_Z1 + 1 || y == yg + 2 || y == yg + 7;
                c.set(PANEL_X + 0, y, z, frame ? st(Blocks.STRIPPED_DARK_OAK_WOOD) : st(Blocks.BLACK_CONCRETE));
            }
        }
        // A gilded title bar and the target crest over it
        for (int z = PANEL_Z0; z <= PANEL_Z1; z++)
        {
            c.set(PANEL_X, yg + 6, z, st(Blocks.GOLD_BLOCK));
        }
        Bati.sign(c, PANEL_X, yg + 8, (PANEL_Z0 + PANEL_Z1) / 2, Direction.EAST, "enseigne_cible", Blocks.SPRUCE_WALL_SIGN);
    }

    // ---------------------------------------------------------------- Clubhouse interior

    private static void interior(final Canvas c, final Site site, final int yg, final int f1, final int f2, final Palette p, final long seed)
    {
        final int y = yg + 1;
        // The shop: the master archer behind a counter with bows, a fletching table, quivers on the wall, target stands
        for (int x = 3; x <= 8; x++)
        {
            c.set(x, y, 10, st(Blocks.SPRUCE_PLANKS));
            c.set(x, y + 1, 10, Bati.slab(Blocks.SPRUCE_SLAB, false));
        }
        c.set(3, y + 1, 10, Bati.candle(Blocks.CANDLE, 2));
        c.set(8, y + 1, 10, st(Blocks.FLETCHING_TABLE));
        site.vendor(5, y, 9, Direction.SOUTH, "maitre_archer");
        site.animal(6, y + 2, 10, "minecraft:cat", "chat");
        for (final int z : new int[] {6, 8})
        {
            c.set(X0 + 1, y, z, st(Blocks.FLETCHING_TABLE));
            c.set(X0 + 1, y + 1, z, st(Blocks.BARREL));
        }
        Bati.kit(c, 4, y, ZB + 1, Direction.SOUTH, "cible_tir", Blocks.TARGET);
        Bati.kit(c, 6, y, ZB + 1, Direction.SOUTH, "cible_tir", Blocks.TARGET);
        for (int x = 3; x <= 8; x += 5)
        {
            Bati.kit(c, x, y, ZB + 1, Direction.SOUTH, "mannequin_armure", Blocks.IRON_BARS);
        }
        for (int z = 5; z <= 12; z += 2)
        {
            c.set(X1 - 1, y + 2, z, Bati.face(Blocks.RED_WALL_BANNER, Direction.WEST));
        }
        // Stairs up along the west wall and a trophy loft: a long shelf of cups (gold and copper), a table, a bed
        Brush.flight(c, X0 + 1, ZB + 1, yg, f1, Direction.SOUTH, Mat.of(Blocks.SPRUCE_STAIRS));
        final int u = f1 + 1;
        for (int x = 3; x <= 8; x++)
        {
            c.set(x, u, ZB + 1, st(Blocks.SPRUCE_PLANKS));
            c.set(x, u + 1, ZB + 1, x % 2 == 0 ? st(Blocks.GOLD_BLOCK) : st(Blocks.COPPER_BLOCK));
        }
        Bati.table(c, 5, u, 9);
        Bati.chair(c, 4, u, 9, Direction.WEST);
        Bati.chair(c, 6, u, 9, Direction.EAST);
        c.set(8, u, 12, Bati.face(Blocks.RED_BED, Direction.NORTH).setValue(net.minecraft.world.level.block.BedBlock.PART,
          net.minecraft.world.level.block.state.properties.BedPart.FOOT));
        c.set(8, u, 11, Bati.face(Blocks.RED_BED, Direction.NORTH).setValue(net.minecraft.world.level.block.BedBlock.PART,
          net.minecraft.world.level.block.state.properties.BedPart.HEAD));
        Bati.hangLamp(c, 5, yg + 3, 7, 1, Blocks.LANTERN);
        Bati.hangLamp(c, 5, yg + 3, 13, 1, Blocks.LANTERN);
        Bati.hangLamp(c, 5, f1 + 3, 8, 1, Blocks.LANTERN);
    }

    private static void yardFront(final Canvas c, final int yg, final long seed)
    {
        for (final int x : new int[] {2, 9})
        {
            Bati.streetLamp(c, x, yg + 1, 18);
        }
        for (final int x : new int[] {1, 10})
        {
            for (int z = 17; z <= 19; z++)
            {
                Bati.pot(c, x == 1 ? 1 : 10, yg + 1, z, seed);
            }
        }
        c.set(7, yg + 1, 18, Bati.BANC.stairs(Direction.SOUTH, false));
        // A target on a post by the door, a rack of arrows
        c.set(12, yg + 1, 18, st(Blocks.SPRUCE_FENCE));
        c.set(12, yg + 2, 18, st(Blocks.SPRUCE_FENCE));
        Bati.kit(c, 12, yg + 3, 18, Direction.SOUTH, "cible_tir", Blocks.TARGET);
    }

    /** The reserved volumes in plan coordinates, for the mini-game: {minX, minZ, maxX, maxZ} of a local box. */
    public static int[] planBox(final Site site, final int x0, final int z0, final int x1, final int z1)
    {
        final int ax = site.planX(x0, z0);
        final int az = site.planZ(x0, z0);
        final int bx = site.planX(x1, z1);
        final int bz = site.planZ(x1, z1);
        return new int[] {Math.min(ax, bx), Math.min(az, bz), Math.max(ax, bx), Math.max(az, bz)};
    }

    /** Plan coordinates of the three lanes (from the shooting line to the target) for a given built site. */
    public static List<int[]> lanesInPlan(final CitePlan plan, final Site site)
    {
        return List.of(planBox(site, LINE, LANES[0][0], TARGET_X, LANES[0][1]), planBox(site, LINE, LANES[1][0], TARGET_X, LANES[1][1]),
          planBox(site, LINE, LANES[2][0], TARGET_X, LANES[2][1]));
    }
}
