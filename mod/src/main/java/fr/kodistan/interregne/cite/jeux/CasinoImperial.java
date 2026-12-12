package fr.kodistan.interregne.cite.jeux;

import fr.kodistan.interregne.cite.build.Brush;
import fr.kodistan.interregne.cite.build.Devanture;
import fr.kodistan.interregne.cite.build.Geant;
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
 * The casino (n° 24, concept 3), 35 × 30 on the plan: a flat-roofed box of black plaster framed in gold, its parapet
 * violet, and on its front a great panel that rises above the roof, ringed with bulbs that blink in two alternating
 * phases round the giant name "CASINO". Under the panel, a foyer the width of the front, entered by a double door of five
 * cut into great wooden leaves (conception B2b §7.1), a cyan neon band over it, a lit gold dais on two posts before it;
 * giant dice on the forecourt. Behind the
 * foyer, the hall where the changer's dais, a roulette, blackjack, poker and baccarat tables, a wheel of fortune and a
 * row of arcade games stand under hanging chandeliers, and two wings filled with rows of slot machines. A paved
 * forecourt with cherry trees, golden lions, benches and lamp posts welcomes the player.
 * <p>
 * The games are Kirri's Casino's ({@link Tables}), bet in tokens ({@link Jetons}): the croupier on his dais is the changer
 * who sells them for Couronnes at par and buys them back ({@link ChangeurBehaviour}).
 * <p>
 * Everything follows from the plot's width and depth: the hall is 17 wide on a 35-wide plot, the wings 6 each, the
 * hall's front wall stands 14 from the plot's front, the foyer between it and the façade. The front is the plot's south.
 */
public final class CasinoImperial implements CiteStructure
{
    public static final String ID = "casino_imperial";

    private static final String VANTAIL = "vantail_bois_5x4";
    private static final String NOM     = "nom_casino";
    private static final String DE      = "de_geant";
    /** Height of the walls (the roof deck is one higher), of the panel's top over the ground. */
    private static final int MUR = 10;
    private static final int PANNEAU = 18;

    @Override
    public Baie baie()
    {
        return new Baie(5, 4);
    }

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
        final int[] declared = s.porteBatiment();
        final int dx = declared != null ? declared[0] : cx;
        final int zD = declared != null ? declared[1] : d - 5;
        final int fx0 = 3;
        final int fx1 = w - 4;

        final Palette stone = Palettes.PIERRE_NOBLE.withPlaster(Deco.CREPI_NOIR).withTimber(Deco.CADRE_DORE).withShutter(Palettes.VOLET_ROUGE)
          .withDoor(Palettes.PORTE_SOMBRE);
        final Palette wing = Palettes.COLOMBAGES.withPlaster(Deco.CREPI_NOIR).withTimber(Deco.CADRE_DORE).withShutter(Palettes.VOLET_ROUGE)
          .withDoor(Palettes.PORTE_SOMBRE);

        ground(s, c, g, w, d, seed);
        hall(s, g, hx0, hx1, hz0, zf, cx, stone, seed);
        wing(s, g, 2, 7, wz0, wz1, true, wing, seed);
        wing(s, g, w - 8, w - 3, wz0, wz1, false, wing, seed + 1);
        for (final int gap : new int[] {hx0 - 1, hx1 + 1})
        {
            c.fill(gap, g, wz0, gap, g + MUR, wz1, Deco.CREPI_NOIR.get());
        }
        passages(c, g, hx0, hx1, wz0, wz1, stone);
        foyer(s, c, g, fx0, fx1, zf, zD, cx, dx, stone, seed);
        toit(c, g, w, d, new int[][] {{hx0, hz0, hx1, zf}, {2, wz0, w - 3, wz1}, {fx0, zf, fx1, zD}});
        panneau(c, g, fx0, fx1, zD, dx);
        final int drop = Math.max(0, Math.min(4, g - s.ground(dx, d)));
        forecourt(c, g, w, d, dx, zD + 1, drop, seed);
        dais(c, g, d, dx, zD, drop);
        // Giant dice thrown on the forecourt, either side of the way in
        if (d - zD > 4)
        {
            Geant.put(c, DE, dx - 9, g + 1, zD + 2, Direction.SOUTH);
            Geant.put(c, DE, dx + 10, g + 1, zD + 2, Direction.SOUTH);
        }

        // Who plays here: the croupier on his dais, facing the hall
        s.vendor(cx, g + 2, hz0 + 2, Direction.SOUTH, ChangeurBehaviour.VENDOR);
        s.animal(fx0 + 3, g + 1, Math.min(d - 1, zD + 3), "minecraft:cat", "chat");
        // The house is never empty: players at the roulette and the tables, a guard on each side of the door
        Spots.figurant(s, cx - 1, g + 1, hz0 + 5, Direction.SOUTH, "bourgeois", "roulette-o");
        Spots.figurant(s, cx + 1, g + 1, hz0 + 5, Direction.SOUTH, "passante", "roulette-e");
        Spots.figurant(s, hx1 - 5, g + 1, hz0 + 5, Direction.EAST, "courtisan", "blackjack");
        Spots.figurant(s, hx1 - 5, g + 1, hz0 + 9, Direction.EAST, "passant", "poker");
        Spots.figurant(s, hx1 - 5, g + 1, hz0 + 12, Direction.EAST, "passante", "baccarat");
        Spots.figurant(s, 4, g + 1, wz0 + 6, Direction.WEST, "ouvrier", "machines-o");
        Spots.figurant(s, w - 5, g + 1, wz0 + 8, Direction.EAST, "bourgeois", "machines-e");
        Spots.figurant(s, dx - 4, g + 1, zD - 2, Direction.SOUTH, "garde_imperial", "porte-o");
        Spots.figurant(s, dx + 5, g + 1, zD - 2, Direction.SOUTH, "garde_imperial", "porte-e");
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
    private static void forecourt(final Canvas c, final int g, final int w, final int d, final int cx, final int z0, final int drop, final long seed)
    {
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
        // Golden lions on pedestals flanking the way in
        for (final int x : new int[] {cx - 4, cx + 4})
        {
            c.set(x, g + 1, z0 + 1, Palettes.PIERRE.get());
            c.set(x, g + 2, z0 + 1, Deco.LION.facing(Direction.SOUTH));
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
            // A flowering bush, not a tree: the forecourt is too shallow for a crown to stay inside the plot
            c.set(x, g + 1, z0 + 2, Blocks.FLOWERING_AZALEA.defaultBlockState());
            if (z0 + 4 < d)
            {
                c.set(x, g + 1, z0 + 4, Deco.BANC.facing(Direction.NORTH));
            }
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

    private static void hall(final Site s, final int g, final int x0, final int x1, final int z0, final int z1, final int cx, final Palette p, final long seed)
    {
        final Canvas c = s.canvas();
        final int mid = g + 6;
        final int top = g + MUR;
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
            c.set(x, g + 2, z0 + 3, Deco.MARBRE_NOIR.get());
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
        // Stacks of chips on the changer's desk
        c.set(cx - 1, g + 3, z0 + 3, Deco.JETONS.get());
        c.set(cx + 1, g + 3, z0 + 3, Deco.JETONS.get());
        // The games, on the floor: a roulette in the middle facing the dais, three tables along the east wall (their dealers
        // behind them, against the wall), the wheel of fortune on the west wall, a row of arcade games beside the stair
        Tables.ROULETTE.pose(s, cx - 1, g + 1, z0 + 6, Direction.NORTH);
        Tables.BLACKJACK.pose(s, x1 - 4, g + 1, z0 + 5, Direction.WEST);
        Tables.POKER.pose(s, x1 - 4, g + 1, z0 + 9, Direction.WEST);
        Tables.BACCARAT.pose(s, x1 - 4, g + 1, z0 + 12, Direction.WEST);
        Tables.ROUE_GRANDE.pose(s, x0 + 1, g + 1, z1 - 2, Direction.EAST);
        Tables.BORNE.pose(s, x0 + 2, g + 1, z0 + 5, Direction.EAST);
        Tables.TICKETS.pose(s, x0 + 2, g + 1, z0 + 6, Direction.EAST);
        Tables.SIC_BO.pose(s, x0 + 2, g + 1, z0 + 7, Direction.EAST);
        Tables.COURSES.pose(s, x0 + 2, g + 1, z0 + 9, Direction.EAST);
        // Chandeliers hung from beams across the hall
        for (final int z : new int[] {z0 + 6, z0 + 11})
        {
            for (int x = x0 + 1; x < x1; x++)
            {
                c.set(x, top - 1, z, Palettes.COLOMBAGE.axis(Direction.Axis.X));
            }
            for (final int x : new int[] {x0 + 5, cx, x1 - 5})
            {
                c.set(x, top - 2, z, Deco.LUSTRE_CRISTAL.get());
            }
        }
    }

    // --- the wings --------------------------------------------------------------------------------------------------

    private static void wing(final Site s, final int g, final int x0, final int x1, final int z0, final int z1, final boolean west, final Palette p, final long seed)
    {
        final Canvas c = s.canvas();
        final int mid = g + 5;
        final int top = g + MUR;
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
            Tables.MACHINES[(z / 2) % Tables.MACHINES.length].pose(s, x0 + 1, g + 1, z, Direction.EAST);
            Tables.MACHINES[(z / 2 + 2) % Tables.MACHINES.length].pose(s, x1 - 1, g + 1, z, Direction.WEST);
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
        c.set((x0 + x1) / 2, mid - 2, (z0 + z1) / 2, Deco.LUSTRE_OR.get());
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
        // A chimney on the roof deck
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

    // --- the foyer, the roof deck, the panel -------------------------------------------------------------------------

    /**
     * The foyer the width of the front, between the hall's front wall and the façade: a chessboard floor, a fountain of
     * coins, a chandelier, the big banners on its back wall; the way through the hall's front wall; on the façade, the
     * great wooden leaves with the double door cut in them, a cyan neon band over them, the sign over the door.
     */
    private static void foyer(final Site s, final Canvas c, final int g, final int x0, final int x1, final int zf, final int zD, final int cx, final int dx,
      final Palette p, final long seed)
    {
        for (int x = x0; x <= x1; x++)
        {
            for (int z = zf; z <= zD; z++)
            {
                final boolean wall = x == x0 || x == x1 || z == zf || z == zD;
                if (z == zf && !c.isAir(x, g + 2, z))
                {
                    // The hall's own front wall
                    continue;
                }
                c.set(x, g, z, wall ? p.base().get() : (x + z) % 2 == 0 ? Blocks.POLISHED_BLACKSTONE.defaultBlockState() : Blocks.SMOOTH_QUARTZ.defaultBlockState());
                if (wall)
                {
                    c.set(x, g + 1, z, p.base().get());
                    for (int y = g + 2; y <= g + MUR; y++)
                    {
                        c.set(x, y, z, y == g + MUR ? Deco.CADRE_DORE.axis(z == zf || z == zD ? Direction.Axis.X : Direction.Axis.Z) : Deco.CREPI_NOIR.get());
                    }
                }
                else
                {
                    c.clear(x, g + 1, z, x, g + MUR, z);
                }
            }
        }
        // The way north into the hall
        for (int x = cx - 1; x <= cx + 1; x++)
        {
            c.clear(x, g + 1, zf, x, g + 4, zf);
            c.set(x, g, zf, Blocks.RED_CONCRETE.defaultBlockState());
            c.set(x, g + 5, zf, Deco.CADRE_DORE.axis(Direction.Axis.X));
        }
        // The cyan neon band across the façade, over the leaves
        for (int x = x0 + 1; x < x1; x++)
        {
            c.set(x, g + 6, zD, Deco.NEON_CYAN.get());
        }
        // The great leaves and the double door cut in them (the sign stands on the dais, see dais())
        c.clear(dx - 2, g + 1, zD, dx + 2, g + 4, zD);
        Geant.put(c, VANTAIL, dx, g + 1, zD, Direction.SOUTH);
        Brush.doubleDoor(c, dx, g + 1, zD, Direction.SOUTH, p.door());
        // Inside: a red carpet from the door to the hall, the fountain of coins, a chandelier, the big banners and the neon 777
        for (int z = zf + 1; z < zD; z++)
        {
            c.set(dx, g, z, Blocks.RED_CONCRETE.defaultBlockState());
            c.set(dx + 1, g, z, Blocks.RED_CONCRETE.defaultBlockState());
        }
        final int zm = (zf + zD) / 2;
        for (final int fx : new int[] {dx - 6, dx + 7})
        {
            c.set(fx, g + 1, zm, Palettes.PIERRE.get());
            c.set(fx, g + 2, zm, Deco.FONTAINE_OR.get());
            c.set(fx, g + MUR, zm, Deco.LUSTRE_CRISTAL.get());
        }
        for (final int bx : new int[] {x0 + 3, x1 - 3})
        {
            if (c.isAir(bx, g + 4, zf + 1))
            {
                c.set(bx, g + 4, zf + 1, Deco.BANNIERE_GRANDE.facing(Direction.SOUTH));
            }
        }
        c.setIfAir(cx + 3, g + 4, zf + 1, Deco.NEON_777.facing(Direction.SOUTH));
        for (final int lx : new int[] {x0 + 1, x1 - 1})
        {
            c.set(lx, g + 1, zD - 1, Deco.JARDINIERE.get());
        }
    }

    /**
     * The flat roof: a deck of black plaster over every mass, one above the walls, and a violet parapet round its edge.
     */
    private static void toit(final Canvas c, final int g, final int w, final int d, final int[][] masses)
    {
        final boolean[][] on = new boolean[w][d];
        for (final int[] m : masses)
        {
            for (int x = m[0]; x <= m[2]; x++)
            {
                for (int z = m[1]; z <= m[3]; z++)
                {
                    on[x][z] = true;
                }
            }
        }
        final int y = g + MUR + 1;
        for (int x = 0; x < w; x++)
        {
            for (int z = 0; z < d; z++)
            {
                if (!on[x][z])
                {
                    continue;
                }
                c.set(x, y, z, Deco.CREPI_NOIR.get());
                final boolean edge = x == 0 || z == 0 || x == w - 1 || z == d - 1 || !on[x - 1][z] || !on[x + 1][z] || !on[x][z - 1] || !on[x][z + 1];
                if (edge)
                {
                    c.set(x, y + 1, z, Deco.CREPI_VIOLET.get());
                }
            }
        }
    }

    /**
     * The lit dais (concept §3, §6): a gold canopy 13 wide over the door, from the façade to two gold posts on the
     * forecourt, a row of bulbs along its front edge and two lanterns hung under it. The front sign stands on its front
     * edge, on a small gold stand, over the door: on the façade, the dais would hide it from the plot's entrance. Drawn
     * after the forecourt, which clears the air over its paving.
     */
    private static void dais(final Canvas c, final int g, final int d, final int dx, final int zD, final int drop)
    {
        // Three deep, not four: from the plot's entrance one must see the giant name over the dais (CiteSignsTest)
        final int depth = Math.min(3, d - 1 - zD);
        if (depth < 1)
        {
            return;
        }
        final int zP = zD + depth;
        final int stepZ = d - drop;
        for (int x = dx - 6; x <= dx + 6; x++)
        {
            for (int z = zD + 1; z <= zP; z++)
            {
                c.set(x, g + 5, z, Deco.CADRE_DORE.axis(Direction.Axis.Z));
            }
            if (Math.abs(x - dx) > 1)
            {
                c.set(x, g + 6, zP, Deco.ampoule(Direction.SOUTH, (x - dx) % 2 == 0));
            }
        }
        if (zP - 1 > zD)
        {
            c.set(dx, g + 6, zP - 1, Deco.CADRE_DORE.axis(Direction.Axis.Y));
            c.set(dx, g + 7, zP - 1, Deco.CADRE_DORE.axis(Direction.Axis.Y));
        }
        Devanture.put(c, dx, g + 7, zP, Direction.SOUTH, "casino");
        for (final int px : new int[] {dx - 6, dx + 6})
        {
            // On the flight of steps, when the post's row is already going down to the street
            final int foot = zP >= stepZ ? g - 1 - (zP - stepZ) : g;
            for (int y = foot + 1; y <= g + 4; y++)
            {
                c.set(px, y, zP, Deco.CADRE_DORE.axis(Direction.Axis.Y));
            }
        }
        for (final int lx : new int[] {dx - 3, dx + 3})
        {
            Brush.hangingLantern(c, lx, g + 4, zD + Math.min(2, depth));
        }
    }

    /**
     * The great panel (concept §5): the façade from over the neon band up to {@link #PANNEAU}, rising above the roof, a
     * violet field in a gold frame, ringed with bulbs whose two phases blink in turn, the giant name in the middle.
     */
    private static void panneau(final Canvas c, final int g, final int x0, final int x1, final int zD, final int dx)
    {
        for (int x = x0; x <= x1; x++)
        {
            for (int y = g + 9; y <= g + PANNEAU; y++)
            {
                final boolean side = x == x0 || x == x1;
                final boolean frame = side || y == g + 9 || y == g + PANNEAU;
                c.set(x, y, zD, frame ? Deco.CADRE_DORE.axis(side ? Direction.Axis.Y : Direction.Axis.X) : Deco.CREPI_VIOLET.get());
            }
        }
        int i = 0;
        for (int x = x0; x <= x1; x++)
        {
            c.set(x, g + PANNEAU, zD + 1, Deco.ampoule(Direction.SOUTH, i++ % 2 == 0));
        }
        for (int y = g + PANNEAU - 1; y >= g + 9; y--)
        {
            c.set(x1, y, zD + 1, Deco.ampoule(Direction.SOUTH, i++ % 2 == 0));
        }
        for (int x = x1 - 1; x >= x0; x--)
        {
            c.set(x, g + 9, zD + 1, Deco.ampoule(Direction.SOUTH, i++ % 2 == 0));
        }
        for (int y = g + 10; y < g + PANNEAU; y++)
        {
            c.set(x0, y, zD + 1, Deco.ampoule(Direction.SOUTH, i++ % 2 == 0));
        }
        Geant.put(c, NOM, dx, g + 11, zD + 1, Direction.SOUTH);
    }
}
