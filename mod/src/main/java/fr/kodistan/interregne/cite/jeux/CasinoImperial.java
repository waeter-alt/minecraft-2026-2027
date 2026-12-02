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
import fr.kodistan.interregne.cite.build.Spots;
import net.minecraft.core.Direction;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;

import java.util.List;

/**
 * The casino (n° 24), 35 × 30 on the plan: a round entrance rotunda under a slate cone and a gilded weathervane, a hall
 * with a hipped roof where the roulette tables, the croupier's dais and the jackpot's pedestal stand under hanging
 * chandeliers, and two wings (cream plaster and timber, gabled) filled with rows of slot machines. A paved forecourt with
 * cherry trees, giant gems, benches and lamp posts welcomes the player.
 * <p>
 * Everything follows from the plot's width and depth: the hall is 17 wide on a 35-wide plot, the wings 6 each, the
 * hall's front wall stands 14 from the plot's front, the rotunda between. The front is the plot's south.
 */
public final class CasinoImperial implements CiteStructure
{
    public static final String ID = "casino_imperial";

    @Override
    public List<Sample> samples()
    {
        return List.of(new Sample("35x30", 35, 30, 24), new Sample("30x35", 30, 35, 7));
    }

    @Override
    public void build(final Site s)
    {
        final Canvas c = s.canvas();
        final int w = s.width();
        final int d = s.depth();
        final int g = s.y();
        final long seed = s.seed();
        final int cx = w / 2;

        // Plan of the masses
        final int hx0 = 9;
        final int hx1 = w - 10;
        final int hz0 = 2;
        final int zf = d - 14;
        final int wz0 = 4;
        final int wz1 = zf - 2;
        final int cz = zf + 5;

        final Palette stone = Palettes.PIERRE_NOBLE.withRoof(Palettes.TUILE_ROUGE).withPlaster(Palettes.CREPI_CREME).withTimber(Palettes.COLOMBAGE)
          .withShutter(Palettes.VOLET_ROUGE).withDoor(Palettes.PORTE_SOMBRE);
        final Palette wing = Palettes.COLOMBAGES.withRoof(Palettes.TUILE_ROUGE).withShutter(Palettes.VOLET_ROUGE).withDoor(Palettes.PORTE_SOMBRE);

        ground(s, c, g, w, d, seed);
        hall(c, g, hx0, hx1, hz0, zf, cx, stone, seed);
        wing(c, g, 2, 7, wz0, wz1, true, wing, seed);
        wing(c, g, w - 8, w - 3, wz0, wz1, false, wing, seed + 1);
        passages(c, g, hx0, hx1, wz0, wz1, stone);
        rotunda(c, g, cx, cz, zf, hx0, hx1, stone, seed);
        forecourt(c, g, w, d, cx, cz, Math.max(0, Math.min(4, g - s.ground(cx, d))), seed);

        // Who plays here: the croupier on his dais, facing the hall
        s.vendor(cx, g + 2, hz0 + 2, Direction.SOUTH, CasinoService.VENDOR);
        s.animal(cx - 3, g + 1, cz + 6, "minecraft:cat", "chat");
        // The house is never empty: players at the roulettes, a crowd around the jackpot, a guard on each side of the door
        Spots.figurant(s, hx0 + 3, g + 1, hz0 + 12, Direction.NORTH, "bourgeois", "roulette-o");
        Spots.figurant(s, hx0 + 5, g + 1, hz0 + 12, Direction.NORTH, "passante", "roulette-o2");
        Spots.figurant(s, hx1 - 4, g + 1, hz0 + 12, Direction.NORTH, "courtisan", "roulette-e");
        Spots.figurant(s, cx - 2, g + 1, hz0 + 15, Direction.EAST, "passant", "jackpot-1");
        Spots.figurant(s, cx + 2, g + 1, hz0 + 15, Direction.WEST, "passante", "jackpot-2");
        Spots.figurant(s, 4, g + 1, wz0 + 6, Direction.WEST, "ouvrier", "machines-o");
        Spots.figurant(s, w - 5, g + 1, wz0 + 8, Direction.EAST, "bourgeois", "machines-e");
        Spots.figurant(s, cx - 4, g + 1, cz - 2, Direction.SOUTH, "garde_imperial", "porte-o");
        Spots.figurant(s, cx + 4, g + 1, cz - 2, Direction.SOUTH, "garde_imperial", "porte-e");
    }

    // --- the ground and the forecourt -------------------------------------------------------------------------------

    private static void ground(final Site s, final Canvas c, final int g, final int w, final int d, final long seed)
    {
        for (int x = 0; x < w; x++)
        {
            for (int z = 0; z < d; z++)
            {
                for (int y = Math.min(s.ground(x, z), g); y < g; y++)
                {
                    c.set(x, y, z, Blocks.DIRT.defaultBlockState());
                }
                c.set(x, g, z, Blocks.GRASS_BLOCK.defaultBlockState());
                c.clear(x, g + 1, z, x, g + 22, z);
            }
        }
        Deco.meadow(c, 0, 0, w - 1, d - 1, g, seed, 0.15);
    }

    /**
     * The street in front may lie below the plot (plan Y79 against Y76 here): a flat paved court, then a broad flight of
     * steps down the last rows to the street's level ({@code drop} of them, none on level ground), flanked by retaining
     * walls, planters and lamps.
     */
    private static void forecourt(final Canvas c, final int g, final int w, final int d, final int cx, final int cz, final int drop, final long seed)
    {
        final int z0 = cz + 4;
        final int stepZ = d - drop;
        final int half = 6;
        for (int x = 0; x < w; x++)
        {
            for (int z = z0; z < d; z++)
            {
                final boolean onSteps = z >= stepZ && Math.abs(x - cx) <= half;
                final int surface = onSteps ? g - 1 - (z - stepZ) : g;
                final boolean border = x == 0 || x == w - 1 || (z == d - 1 && !onSteps);
                final double n = Brush.noise(seed, x, g, z);
                final BlockState paving = border ? Palettes.PIERRE.get() : (x + z) % 2 == 0 ? Deco.PAVE_PLACE.get() : n < 0.5 ? Deco.PAVE_B.get() : Palettes.PAVE.get();
                c.clear(x, surface + 1, z, x, g + 4, z);
                c.set(x, surface, z, paving);
                if (!onSteps && z >= stepZ)
                {
                    // A retaining wall: the street lies below this edge
                    for (int y = g - drop; y < g; y++)
                    {
                        c.set(x, y, z, z == d - 1 ? Palettes.PIERRE.get() : Palettes.PIERRE_USEE.get());
                    }
                }
            }
        }
        // A red and gold carpet of paving from the door to the street, over the steps too
        for (int x = cx - 1; x <= cx + 1; x++)
        {
            for (int z = z0; z < d; z++)
            {
                final int surface = z >= stepZ ? g - 1 - (z - stepZ) : g;
                c.set(x, surface, z, x == cx ? Blocks.RED_CONCRETE.defaultBlockState() : Blocks.GOLD_BLOCK.defaultBlockState());
            }
        }
        // Balusters along the flight: a low wall and a lantern at its head
        for (final int x : new int[] {cx - half - 1, cx + half + 1})
        {
            for (int z = stepZ; z < d; z++)
            {
                c.set(x, g + 1, z, Blocks.STONE_BRICK_WALL.defaultBlockState());
            }
            c.set(x, g, stepZ - 1, Palettes.PIERRE.get());
            Deco.lamp(c, x, g, stepZ - 1, 2);
        }
        // Giant gems on pedestals flanking the way in
        for (final int x : new int[] {cx - 4, cx + 4})
        {
            c.set(x, g + 1, z0 + 1, Palettes.PIERRE.get());
            c.set(x, g + 2, z0 + 1, Deco.GEMME_GEANTE.get());
        }
        // Planters with cherry trees in the corners, benches under them
        for (final int x : new int[] {3, w - 4})
        {
            for (int dx = -1; dx <= 1; dx++)
            {
                for (int dz = -1; dz <= 1; dz++)
                {
                    c.set(x + dx, g, z0 + 2 + dz, Palettes.PIERRE_USEE.get());
                }
            }
            c.set(x, g, z0 + 2, Blocks.GRASS_BLOCK.defaultBlockState());
            Deco.tree(c, x, g, z0 + 2, seed + x, true);
            c.set(x, g + 1, z0 + 4, Deco.BANC.facing(Direction.NORTH));
        }
        // Flower planters on the court's street edge, either side of the steps
        for (int x = 2; x < w - 2; x += 3)
        {
            if (Math.abs(x - cx) > half + 2)
            {
                c.set(x, g + 1, d - 2, Palettes.JARDINIERE.get());
            }
        }
    }

    // --- the hall ---------------------------------------------------------------------------------------------------

    private static void hall(final Canvas c, final int g, final int x0, final int x1, final int z0, final int z1, final int cx, final Palette p, final long seed)
    {
        final int mid = g + 6;
        final int top = g + 10;
        // Floor: a chessboard of black and white marble, the aisle red
        c.fill(x0, g, z0, x1, g, z1, p.base().get());
        for (int x = x0 + 1; x < x1; x++)
        {
            for (int z = z0 + 1; z < z1; z++)
            {
                c.set(x, g, z, (x + z) % 2 == 0 ? Blocks.POLISHED_BLACKSTONE.defaultBlockState() : Blocks.SMOOTH_QUARTZ.defaultBlockState());
            }
        }
        for (int z = z0 + 6; z < z1; z++)
        {
            c.set(cx, g, z, Blocks.RED_CONCRETE.defaultBlockState());
        }
        Brush.stoneWall(c, x0, z1, x1, z1, g + 1, mid - 1, p, seed);
        Brush.stoneWall(c, x0, z0, x1, z0, g + 1, mid - 1, p, seed);
        Brush.stoneWall(c, x0, z0, x0, z1, g + 1, mid - 1, p, seed);
        Brush.stoneWall(c, x1, z0, x1, z1, g + 1, mid - 1, p, seed);
        c.clear(x0 + 1, g + 1, z0 + 1, x1 - 1, top, z1 - 1);
        Brush.timberWall(c, x0, z1, x1, z1, mid, top, Timber.CROIX, p);
        Brush.timberWall(c, x0, z0, x1, z0, mid, top, Timber.CROIX, p);
        Brush.timberWall(c, x0, z0, x0, z1, mid, top, Timber.CROIX, p);
        Brush.timberWall(c, x1, z0, x1, z1, mid, top, Timber.CROIX, p);
        // A gallery all round at mid height, two blocks deep, with a railing
        for (int x = x0 + 1; x < x1; x++)
        {
            for (int z = z0 + 1; z < z1; z++)
            {
                final boolean ring = x <= x0 + 3 || x >= x1 - 3 || z <= z0 + 3 || z >= z1 - 3;
                if (ring)
                {
                    c.set(x, mid, z, p.floor().get());
                }
            }
        }
        for (int x = x0 + 3; x <= x1 - 3; x++)
        {
            for (final int z : new int[] {z0 + 3, z1 - 3})
            {
                c.set(x, mid + 1, z, p.fence().get());
            }
        }
        for (int z = z0 + 3; z <= z1 - 3; z++)
        {
            for (final int x : new int[] {x0 + 3, x1 - 3})
            {
                c.set(x, mid + 1, z, p.fence().get());
            }
        }
        // Posts under the gallery's inner edge
        for (int x = x0 + 3; x <= x1 - 3; x += 4)
        {
            for (final int z : new int[] {z0 + 3, z1 - 3})
            {
                for (int y = g + 1; y < mid; y++)
                {
                    c.set(x, y, z, Palettes.COLOMBAGE.axis(Direction.Axis.Y));
                }
            }
        }
        // Stairs up to the gallery, in the south-west corner of the hall
        Brush.flight(c, x0 + 1, z1 - 4, g, mid, Direction.NORTH, Mat.of(Blocks.SPRUCE_STAIRS));

        // Windows: tall ones low, small ones up in the timber
        for (int x = x0 + 2; x + 1 < x1 - 1; x += 5)
        {
            Brush.window(c, x, g + 2, z0, 2, 3, Direction.NORTH, p, true, true);
        }
        for (int z = z0 + 3; z + 1 < z1 - 2; z += 4)
        {
            Brush.window(c, x0, g + 2, z, 2, 3, Direction.WEST, p, true, false);
            Brush.window(c, x1, g + 2, z, 2, 3, Direction.EAST, p, true, false);
        }
        for (int x = x0 + 2; x < x1 - 2; x += 4)
        {
            Brush.window(c, x, mid + 1, z0, 1, 2, Direction.NORTH, p, false, false);
            Brush.window(c, x, mid + 1, z1, 1, 2, Direction.SOUTH, p, false, true);
        }
        for (int z = z0 + 3; z < z1 - 2; z += 4)
        {
            Brush.window(c, x0, mid + 1, z, 1, 2, Direction.WEST, p, false, true);
            Brush.window(c, x1, mid + 1, z, 1, 2, Direction.EAST, p, false, true);
        }

        // The dais of the croupier: a step up, gold edge, desk of felt tables, banners behind, gems on pedestals
        for (int x = cx - 5; x <= cx + 5; x++)
        {
            for (int z = z0 + 1; z <= z0 + 4; z++)
            {
                c.set(x, g + 1, z, z == z0 + 4 || x == cx - 5 || x == cx + 5 ? Blocks.GOLD_BLOCK.defaultBlockState() : Blocks.RED_CONCRETE.defaultBlockState());
            }
        }
        for (int x = cx - 2; x <= cx + 2; x++)
        {
            c.set(x, g + 2, z0 + 3, Deco.TABLE_JEU.get());
        }
        for (final int x : new int[] {cx - 4, cx + 4})
        {
            c.set(x, g + 2, z0 + 1, Palettes.PIERRE.get());
            c.set(x, g + 3, z0 + 1, Deco.GEMME_GEANTE.get());
        }
        for (final int x : new int[] {cx - 3, cx, cx + 3})
        {
            c.set(x, g + 4, z0 + 1, Deco.BANNIERE.facing(Direction.SOUTH));
        }
        c.set(cx, g + 3, z0 + 1, Deco.ENSEIGNE_DE.facing(Direction.SOUTH));
        // Roulette tables: a wheel and three felts, a stool each side
        roulette(c, g, x0 + 2, z0 + 8);
        roulette(c, g, x1 - 5, z0 + 8);
        // The jackpot's pedestal in the middle of the room: a glowing gem inside a glass case
        final int jz = z0 + 6;
        c.fill(cx - 1, g + 1, jz - 1, cx + 1, g + 1, jz + 1, Palettes.PIERRE.get());
        c.set(cx, g + 2, jz, Deco.GEMME_GEANTE.get());
        for (final int[] corner : new int[][] {{-1, -1}, {1, -1}, {-1, 1}, {1, 1}})
        {
            for (int y = g + 2; y <= g + 4; y++)
            {
                c.set(cx + corner[0], y, jz + corner[1], Palettes.COLOMBAGE.axis(Direction.Axis.Y));
            }
        }
        for (final int[] side : new int[][] {{0, -1}, {-1, 0}, {1, 0}, {0, 1}})
        {
            for (int y = g + 2; y <= g + 4; y++)
            {
                c.set(cx + side[0], y, jz + side[1], Blocks.GLASS.defaultBlockState());
            }
        }
        c.fill(cx - 1, g + 5, jz - 1, cx + 1, g + 5, jz + 1, Palettes.COLOMBAGE.axis(Direction.Axis.X));

        // Chandeliers hung from beams across the hall
        for (final int z : new int[] {z0 + 6, z0 + 11})
        {
            for (int x = x0 + 1; x < x1; x++)
            {
                c.set(x, top - 1, z, Palettes.COLOMBAGE.axis(Direction.Axis.X));
            }
            for (final int x : new int[] {x0 + 5, cx, x1 - 5})
            {
                c.set(x, top - 2, z, Deco.LUSTRE.get());
            }
        }
        // Benches against the walls
        for (final int z : new int[] {z1 - 2, z1 - 3})
        {
            c.set(x1 - 1, g + 1, z, Deco.BANC.facing(Direction.WEST));
        }
        c.set(x0 + 1, g + 1, z0 + 6, Deco.BANC.facing(Direction.EAST));
        c.set(x0 + 1, g + 1, z0 + 7, Deco.BANC.facing(Direction.EAST));
        c.set(x1 - 1, g + 1, z0 + 6, Deco.BANC.facing(Direction.WEST));
        c.set(x1 - 1, g + 1, z0 + 7, Deco.BANC.facing(Direction.WEST));
        c.set(x1 - 1, g + 1, z0 + 9, Deco.TONNEAU.facing(Direction.WEST));
        c.set(x0 + 1, g + 1, z0 + 9, Deco.TONNEAU.facing(Direction.EAST));

        Brush.roof(c, x0, z0, x1, z1, top, RoofKind.CROUPE, 1, 1, p.roof(), null);
        // The ridge's weathervane
        for (int y = top + 20; y > top; y--)
        {
            if (!c.isAir(cx, y, (z0 + z1) / 2))
            {
                c.set(cx, y + 1, (z0 + z1) / 2, Mat.kit("girouette", Blocks.LIGHTNING_ROD).get());
                break;
            }
        }
    }

    private static void roulette(final Canvas c, final int g, final int x, final int z)
    {
        c.set(x, g + 1, z, Deco.ROUE.facing(Direction.SOUTH));
        for (int i = 1; i <= 3; i++)
        {
            c.set(x + i, g + 1, z, Deco.TABLE_JEU.get());
        }
        for (int i = 0; i <= 3; i += 3)
        {
            c.set(x + i, g + 1, z + 2, Deco.BANC.facing(Direction.NORTH));
        }
        c.set(x + 1, g + 1, z - 1, Deco.BANC.facing(Direction.SOUTH));
        c.set(x + 2, g + 1, z + 2, Deco.BANC.facing(Direction.NORTH));
        c.set(x + 1, g + 1, z + 2, Deco.BANC.facing(Direction.NORTH));
    }

    // --- the wings --------------------------------------------------------------------------------------------------

    private static void wing(final Canvas c, final int g, final int x0, final int x1, final int z0, final int z1, final boolean west, final Palette p, final long seed)
    {
        final int mid = g + 5;
        final int top = g + 9;
        c.fill(x0, g, z0, x1, g, z1, p.base().get());
        c.fill(x0 + 1, g, z0 + 1, x1 - 1, g, z1 - 1, p.floor().get());
        Brush.stoneWall(c, x0, z1, x1, z1, g + 1, mid - 1, p, seed);
        Brush.stoneWall(c, x0, z0, x1, z0, g + 1, mid - 1, p, seed);
        Brush.stoneWall(c, x0, z0, x0, z1, g + 1, mid - 1, p, seed);
        Brush.stoneWall(c, x1, z0, x1, z1, g + 1, mid - 1, p, seed);
        c.clear(x0 + 1, g + 1, z0 + 1, x1 - 1, top, z1 - 1);
        final Timber pattern = west ? Timber.CHEVRONS : Timber.POTEAUX;
        Brush.timberWall(c, x0, z1, x1, z1, mid, top, pattern, p);
        Brush.timberWall(c, x0, z0, x1, z0, mid, top, pattern, p);
        Brush.timberWall(c, x0, z0, x0, z1, mid, top, pattern, p);
        Brush.timberWall(c, x1, z0, x1, z1, mid, top, pattern, p);
        c.fill(x0 + 1, mid, z0 + 1, x1 - 1, mid, z1 - 1, p.floor().get());
        // A hole in the middle of the upper floor, a railing round it, so the room stays tall
        for (int x = x0 + 2; x <= x1 - 2; x++)
        {
            for (int z = z0 + 2; z <= z1 - 2; z++)
            {
                c.set(x, mid, z, Blocks.AIR.defaultBlockState());
            }
        }
        // Slot machines: two rows back to back along the long walls, an aisle with a red carpet between
        for (int z = z0 + 2; z <= z1 - 2; z += 2)
        {
            c.set(x0 + 1, g + 1, z, Deco.MACHINE.facing(Direction.EAST));
            c.set(x1 - 1, g + 1, z, Deco.MACHINE.facing(Direction.WEST));
        }
        for (int z = z0 + 1; z < z1; z++)
        {
            for (int x = x0 + 2; x <= x1 - 2; x++)
            {
                c.set(x, g, z, Blocks.RED_CONCRETE.defaultBlockState());
            }
        }
        for (int x = x0 + 1; x < x1; x++)
        {
            c.set(x, mid - 1, (z0 + z1) / 2, Palettes.COLOMBAGE.axis(Direction.Axis.X));
        }
        c.set((x0 + x1) / 2, mid - 2, (z0 + z1) / 2, Deco.LUSTRE.get());
        // Windows
        for (int z = z0 + 2; z + 1 < z1 - 1; z += 4)
        {
            final Direction out = west ? Direction.WEST : Direction.EAST;
            Brush.window(c, west ? x0 : x1, g + 2, z, 1, 2, out, p, true, true);
            Brush.window(c, west ? x0 : x1, mid + 1, z, 1, 2, out, p, true, z % 3 == 0);
        }
        Brush.window(c, (x0 + x1) / 2, g + 2, z1, 1, 2, Direction.SOUTH, p, true, true);
        Brush.window(c, (x0 + x1) / 2, mid + 1, z1, 1, 2, Direction.SOUTH, p, true, false);
        Brush.window(c, (x0 + x1) / 2, g + 2, z0, 1, 2, Direction.NORTH, p, true, false);
        // Banners on the front wall, a lantern each side
        c.set(x0 + 1, g + 3, z1 + 1, Deco.BANNIERE.facing(Direction.SOUTH));
        c.set(x1 - 1, g + 3, z1 + 1, Deco.BANNIERE.facing(Direction.SOUTH));
        Brush.wallLantern(c, west ? x0 : x1, g + 2, z1, Direction.SOUTH, p);
        Brush.roof(c, x0, z0, x1, z1, top, RoofKind.PIGNON_Z, 1, 1, p.roof(), p.plaster());
        // A chimney on the back slope
        Brush.chimney(c, west ? x0 + 1 : x1 - 1, z0 + 2, top + 1, top + 3, p);
    }

    /** Covered passages from the hall to each wing, across the gap the eaves share. */
    private static void passages(final Canvas c, final int g, final int hx0, final int hx1, final int wz0, final int wz1, final Palette p)
    {
        final int zm = (wz0 + wz1) / 2;
        for (final boolean west : new boolean[] {true, false})
        {
            final int hallWall = west ? hx0 : hx1;
            final int wingWall = west ? hx0 - 2 : hx1 + 2;
            final int gap = west ? hx0 - 1 : hx1 + 1;
            for (final int x : new int[] {hallWall, wingWall})
            {
                c.clear(x, g + 1, zm, x, g + 3, zm + 1);
                c.set(x, g + 4, zm, p.trim().get());
                c.set(x, g + 4, zm + 1, p.trim().get());
            }
            for (int z = zm; z <= zm + 1; z++)
            {
                c.set(gap, g, z, Blocks.POLISHED_BLACKSTONE.defaultBlockState());
                c.clear(gap, g + 1, z, gap, g + 3, z);
                c.set(gap, g + 4, z, p.base().get());
            }
            c.set(gap, g + 1, zm - 1, p.base().get());
            c.set(gap, g + 2, zm - 1, p.base().get());
            c.set(gap, g + 3, zm - 1, p.base().get());
            c.set(gap, g + 4, zm - 1, p.base().get());
            c.set(gap, g + 1, zm + 2, p.base().get());
            c.set(gap, g + 2, zm + 2, p.base().get());
            c.set(gap, g + 3, zm + 2, p.base().get());
            c.set(gap, g + 4, zm + 2, p.base().get());
            Brush.hangingLantern(c, gap, g + 3, zm);
        }
    }

    // --- the rotunda ------------------------------------------------------------------------------------------------

    private static void rotunda(final Canvas c, final int g, final int cx, final int cz, final int zf, final int hx0, final int hx1, final Palette p, final long seed)
    {
        final double r = 3.5;
        final int top = g + 13;
        for (int x = cx - 4; x <= cx + 4; x++)
        {
            for (int z = cz - 4; z <= cz + 4; z++)
            {
                final double dist = Math.hypot(x - cx, z - cz);
                if (dist > r)
                {
                    continue;
                }
                final boolean wall = dist > r - 1.1;
                c.set(x, g, z, wall ? p.base().get() : (Math.round(dist) % 2 == 0 ? Blocks.SMOOTH_QUARTZ.defaultBlockState() : Blocks.POLISHED_BLACKSTONE.defaultBlockState()));
                if (wall)
                {
                    for (int y = g + 1; y <= top; y++)
                    {
                        final boolean band = y == g + 5 || y == g + 9 || y == top;
                        c.set(x, y, z, band ? p.trim().get() : Brush.noise(seed, x, y, z) < 0.2 ? p.baseAlt().get() : p.base().get());
                    }
                }
                else
                {
                    c.clear(x, g + 1, z, x, top, z);
                }
            }
        }
        // The grand doorway to the south: a door in a frame of glass, a glazed fanlight over it
        final int dz = cz + 3;
        for (int x = cx - 1; x <= cx + 1; x++)
        {
            c.clear(x, g + 1, dz, x, g + 4, dz);
            if (x == cx)
            {
                Brush.door(c, x, g + 1, dz, Direction.SOUTH, p.door(), false);
            }
            else
            {
                c.set(x, g + 1, dz, p.window().get());
                c.set(x, g + 2, dz, p.window().get());
            }
            c.set(x, g + 3, dz, p.window().get());
            c.set(x, g + 4, dz, p.trim().get());
        }
        // The way north into the hall: through the ring, the narrow gap under the eaves and the hall's front wall
        for (int x = cx - 1; x <= cx + 1; x++)
        {
            for (int z = zf; z <= cz - 3; z++)
            {
                c.clear(x, g + 1, z, x, g + 4, z);
                c.set(x, g, z, Blocks.POLISHED_BLACKSTONE.defaultBlockState());
                c.set(x, g + 5, z, p.trim().get());
            }
        }
        for (final int x : new int[] {cx - 2, cx + 2})
        {
            for (int z = zf + 1; z <= cz - 3; z++)
            {
                for (int y = g + 1; y <= g + 5; y++)
                {
                    c.set(x, y, z, p.base().get());
                }
            }
        }
        // Windows round the ring, high up, on every eighth of the circle but the doorway's
        for (int x = cx - 4; x <= cx + 4; x++)
        {
            for (int z = cz - 4; z <= cz + 4; z++)
            {
                final double dist = Math.hypot(x - cx, z - cz);
                if (dist > r || dist <= r - 1.1 || z > cz + 1)
                {
                    continue;
                }
                final double angle = (Math.toDegrees(Math.atan2(z - cz, x - cx)) + 360) % 45;
                if (angle < 14 || angle > 31)
                {
                    c.set(x, g + 7, z, p.window().get());
                    c.set(x, g + 8, z, p.window().get());
                    c.set(x, g + 11, z, p.window().get());
                }
            }
        }
        // A fountain of gold in the foyer: a pedestal and a gem, ringed with lanterns
        c.set(cx, g + 1, cz - 1, Palettes.PIERRE.get());
        c.set(cx, g + 2, cz - 1, Deco.GEMME_GEANTE.get());
        for (int x = cx - 3; x <= cx + 3; x++)
        {
            c.set(x, top - 1, cz, Palettes.COLOMBAGE.axis(Direction.Axis.X));
        }
        c.set(cx, top - 2, cz, Deco.LUSTRE.get());
        // The slate cone, a weathervane on its tip
        final int tip = Brush.cone(c, cx, cz, r, top, 1.5, Palettes.ARDOISE);
        c.set(cx, tip - 2, cz, Palettes.ARDOISE.full().get());
        c.set(cx, tip, cz, Mat.kit("girouette", Blocks.LIGHTNING_ROD).get());
        // Signs, banners and lanterns on the hall's front wall beside the rotunda
        Devanture.put(c, cx - 4, g + 4, zf + 1, Direction.SOUTH, "casino");
        c.set(cx + 4, g + 4, zf + 1, Deco.ENSEIGNE_DE.facing(Direction.SOUTH));
        for (final int dx : new int[] {-1, 1})
        {
            c.set(Math.max(hx0, Math.min(hx1, cx + dx * 6)), g + 4, zf + 1, Deco.BANNIERE.facing(Direction.SOUTH));
        }
    }
}
