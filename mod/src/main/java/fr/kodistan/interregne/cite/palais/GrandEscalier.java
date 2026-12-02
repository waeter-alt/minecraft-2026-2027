package fr.kodistan.interregne.cite.palais;

import fr.kodistan.interregne.cite.build.Brush;
import fr.kodistan.interregne.cite.build.Canvas;
import fr.kodistan.interregne.cite.build.CiteStructure;
import fr.kodistan.interregne.cite.build.Palettes;
import fr.kodistan.interregne.cite.build.Site;
import net.minecraft.core.Direction;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.LeavesBlock;
import net.minecraft.world.level.block.state.BlockState;

/**
 * The great white stair (n° 2), 30 × 106 from the palace platform (Y100, north) down to the square of the Crescent (Y78,
 * south): four flights of gentle half-block steps, each ending on a wide landing, with the water of the palace running
 * down the middle in a chain of basins. Each basin spills into the next over a weir and a sheet of falling water.
 * <pre>
 *   z 0…9     top terrace, level 101 (surface), the basin of the platform feeds the channel
 *   z 10…21   flight A, six blocks down
 *   z 22…35   landing A: flower beds
 *   z 36…47   flight B                       z 48…61  landing B: two garden pavilions
 *   z 62…73   flight C                       z 74…87  landing C: orange trees
 *   z 88…95   flight D, four blocks down     z 96…105 landing D: gate piers at the foot
 * </pre>
 * Across: x 0 and 29 are the parapets, 1…11 and 18…28 the treads, 12 and 17 the basins' rims, 13…16 the water.
 * <p>
 * Heights are counted in half blocks ({@code surf2} = twice the walking surface): an even value is a full block, an odd one a
 * slab.
 */
final class GrandEscalier implements CiteStructure
{
    static final int W = 30;
    static final int D = 106;

    private static final int[] WEIRS = {10, 16, 36, 42, 62, 68, 88};

    @Override
    public boolean needsDoor()
    {
        return false;
    }

    @Override
    public int clearHeight()
    {
        return 24;
    }

    /** Twice the walking surface at row z (a block's top is its y + 1). */
    static int surf2(final int z)
    {
        if (z <= 9)
        {
            return 202;
        }
        if (z <= 21)
        {
            return 202 - (z - 9);
        }
        if (z <= 35)
        {
            return 190;
        }
        if (z <= 47)
        {
            return 190 - (z - 35);
        }
        if (z <= 61)
        {
            return 178;
        }
        if (z <= 73)
        {
            return 178 - (z - 61);
        }
        if (z <= 87)
        {
            return 166;
        }
        if (z <= 95)
        {
            return 166 - (z - 87);
        }
        return 158;
    }

    static boolean flight(final int z)
    {
        return (z >= 10 && z <= 21) || (z >= 36 && z <= 47) || (z >= 62 && z <= 73) || (z >= 88 && z <= 95);
    }

    static boolean landing(final int z, final int from, final int to)
    {
        return z >= from && z <= to;
    }

    /** Water block (the upper of its two) of the basin at row z: two below the landing it ends on, in steps of three on flights. */
    static int water(final int z)
    {
        if (z <= 9)
        {
            return 99;
        }
        if (z <= 15)
        {
            return 96;
        }
        if (z <= 35)
        {
            return 93;
        }
        if (z <= 41)
        {
            return 90;
        }
        if (z <= 61)
        {
            return 87;
        }
        if (z <= 67)
        {
            return 84;
        }
        if (z <= 87)
        {
            return 81;
        }
        return 77;
    }

    static boolean weir(final int z)
    {
        for (final int w : WEIRS)
        {
            if (w == z)
            {
                return true;
            }
        }
        return false;
    }

    @Override
    public void build(final Site site)
    {
        final Canvas c = site.canvas();
        final Pen p = new Pen(c);
        for (int z = 0; z < D; z++)
        {
            for (int x = 0; x < W; x++)
            {
                column(site, p, x, z);
            }
        }
        for (int z = 0; z < D; z++)
        {
            if (weir(z))
            {
                fall(site, p, z);
            }
        }
        landingA(site, p);
        pavilions(site, p, 53);
        landingC(site, p);
        piers(site, p);
        topTerrace(site, p);
        lamps(site, p);
        p.finishRails();
    }

    // ───────────────────────────────────────────────── one column of the stair

    /** Stone down to the ground under y, or the ground dug away above y: the stair carries its own level. */
    private static void support(final Site site, final Pen p, final int x, final int z, final int top)
    {
        final int g = site.ground(x, z);
        if (top - 1 > g)
        {
            p.box(x, g + 1, z, x, top - 1, z, Pen.STONE);
        }
        if (g > top)
        {
            p.air(x, top + 1, z, x, g, z);
        }
    }

    private static void column(final Site site, final Pen p, final int x, final int z)
    {
        final int s2 = surf2(z);
        final boolean slab = (s2 & 1) == 1;
        final int yb = slab ? (s2 - 1) / 2 : s2 / 2 - 1;
        if (x == 0 || x == W - 1)
        {
            // Parapet: one block above the tread, a balustrade on it
            final int top = (s2 + 1) / 2;
            support(site, p, x, z, top);
            p.set(x, top, z, (z % 6 == 0) ? Pen.TRIM.get() : Pen.STONE.get());
            p.rail(x, top + 1, z);
            if (z % 12 == 0 && z > 0)
            {
                p.lamp(x, top + 2, z);
            }
            return;
        }
        if (x == 12 || x == 17)
        {
            final int rim = rimTop(z);
            support(site, p, x, z, rim);
            p.set(x, rim, z, Pen.TRIM.get());
            p.set(x, rim + 1, z, Pen.QUARTZ_B.slab(false));
            return;
        }
        if (x >= 13 && x <= 16)
        {
            channel(site, p, x, z);
            return;
        }
        // Treads and landings
        support(site, p, x, z, yb);
        final boolean edge = x == 1 || x == 11 || x == 18 || x == 28;
        if (flight(z))
        {
            if (slab)
            {
                p.set(x, yb, z, edge ? Pen.BRICK_B.slab(false) : Pen.QUARTZ_B.slab(false));
            }
            else
            {
                p.set(x, yb, z, edge ? Pen.TRIM.get() : Pen.QUARTZ.get());
            }
        }
        else
        {
            final boolean line = edge || z % 5 == 0 && (x == 6 || x == 23);
            p.set(x, yb, z, line ? Pen.QUARTZ.get() : Brush.noise(site.seed(), x, 0, z) < 0.1 ? Pen.PAVE_B.get() : Pen.PAVE_PLACE.get());
        }
    }

    /** A rim stands as high as the water it holds back: on a weir and on the row of the fall below it, the upper basin's. */
    private static int rimTop(final int z)
    {
        if (weir(z))
        {
            return weirTop(z) + 1;
        }
        return weir(z - 1) ? water(z - 2) + 1 : water(z) + 1;
    }

    /** The top of a weir's column: the water level of the basin above it. */
    private static int weirTop(final int z)
    {
        return water(z - 1);
    }

    private static void channel(final Site site, final Pen p, final int x, final int z)
    {
        final int g = site.ground(x, z);
        if (weir(z))
        {
            final int low = water(z + 1);
            final int top = weirTop(z);
            support(site, p, x, z, low - 3);
            p.box(x, low - 2, z, x, top, z, Pen.STONE);
            if (g > top)
            {
                p.air(x, top + 1, z, x, g, z);
            }
            return;
        }
        final int ws = water(z);
        support(site, p, x, z, ws - 3);
        p.set(x, ws - 2, z, Pen.STONE.get());
        p.box(x, ws - 1, z, x, ws, z, Blocks.WATER.defaultBlockState());
        if (g > ws)
        {
            p.air(x, ws + 1, z, x, g, z);
        }
    }

    /** A weir's front: a sheet of water falling into the next basin, between two piers, under two spouts. */
    private static void fall(final Site site, final Pen p, final int z)
    {
        final int upper = weirTop(z);
        final int lower = water(z + 1);
        final int fz = z + 1;
        for (int x = 13; x <= 16; x++)
        {
            if (upper - 1 >= lower + 1)
            {
                p.box(x, lower + 1, fz, x, upper - 1, fz, Blocks.WATER.defaultBlockState());
            }
            if (x == 14 || x == 15)
            {
                p.set(x, upper, fz, Pen.BEC.facing(Direction.SOUTH));
            }
            else
            {
                p.set(x, upper, fz, Pen.QUARTZ.get());
            }
        }
    }

    // ───────────────────────────────────────────────── landings

    private static int treadTop(final int z)
    {
        final int s2 = surf2(z);
        return (s2 & 1) == 1 ? (s2 - 1) / 2 : s2 / 2 - 1;
    }

    /** Landing A: two flower beds, hedged, with a bench each side. */
    private static void landingA(final Site site, final Pen p)
    {
        for (final int x0 : new int[] {3, 20})
        {
            parterre(site, p, x0, 25, x0 + 6, 33);
        }
        for (final int z : new int[] {24, 34})
        {
            p.set(10, treadTop(z) + 1, z, Pen.BANC.facing(Direction.WEST));
            p.set(19, treadTop(z) + 1, z, Pen.BANC.facing(Direction.EAST));
        }
    }

    /** A bed of flowers inside a low hedge, on grass laid over the paving. */
    private static void parterre(final Site site, final Pen p, final int x0, final int z0, final int x1, final int z1)
    {
        final int y = treadTop(z0);
        final BlockState hedge = Palettes.HAIE.get();
        for (int x = x0; x <= x1; x++)
        {
            for (int z = z0; z <= z1; z++)
            {
                p.set(x, y, z, Blocks.GRASS_BLOCK.defaultBlockState());
                final boolean border = x == x0 || x == x1 || z == z0 || z == z1;
                if (border)
                {
                    p.set(x, y + 1, z, hedge);
                }
                else if ((x + z) % 3 != 0)
                {
                    p.set(x, y + 1, z, Brush.flower(site.seed(), x, y, z));
                }
            }
        }
        // A pinnacle at each corner of the hedge
        for (final int[] k : new int[][] {{x0, z0}, {x1, z0}, {x0, z1}, {x1, z1}})
        {
            p.set(k[0], y + 2, k[1], hedge);
        }
    }

    /** Landing B: a round garden pavilion with a red cone on each side of the water. */
    private static void pavilions(final Site site, final Pen p, final int cz)
    {
        final int y = treadTop(cz);
        for (final int cx : new int[] {6, 23})
        {
            final int r = 4;
            for (int x = cx - r; x <= cx + r; x++)
            {
                for (int z = cz - r; z <= cz + r; z++)
                {
                    if (Pen.disc(cx, cz, r - 0.4, x, z))
                    {
                        p.set(x, y, z, ((x + z) & 1) == 0 ? Pen.QUARTZ.get() : Pen.TRIM.get());
                    }
                }
            }
            for (final int[] k : new int[][] {{3, 0}, {-3, 0}, {0, 3}, {0, -3}, {2, 2}, {-2, 2}, {2, -2}, {-2, -2}})
            {
                final int px = cx + k[0];
                final int pz = cz + k[1];
                p.set(px, y + 1, pz, Pen.QUARTZ.get());
                p.box(px, y + 2, pz, px, y + 5, pz, Pen.PILLAR);
                p.set(px, y + 6, pz, Pen.QUARTZ.get());
            }
            // A plank ceiling with a stone ring beam, then the roof on it
            for (int x = cx - r; x <= cx + r; x++)
            {
                for (int z = cz - r; z <= cz + r; z++)
                {
                    if (Pen.disc(cx, cz, 3.4, x, z))
                    {
                        p.set(x, y + 6, z, Pen.outline(cx, cz, 3.4, x, z) ? Pen.TRIM.get() : Pen.PLANKS.get());
                    }
                }
            }
            final int apex = Pen.cone(p.c, cx, cz, 3.4, y + 7, 1.7, Palettes.TUILE_ROUGE);
            p.set(cx, apex, cz, Pen.GOLD.get());
            p.set(cx, apex + 1, cz, Pen.GIROUETTE.get());
            // Inside: a bench round the middle, a lantern, a pot of flowers
            p.set(cx, y + 1, cz, Pen.QUARTZ.get());
            p.set(cx, y + 2, cz, Brush.pottedFlower(site.seed(), cx, y, cz));
            p.chandelier(cx, y + 6, cz, 0);
            p.set(cx + 1, y + 1, cz, Pen.BANC.facing(Direction.EAST));
            p.set(cx - 1, y + 1, cz, Pen.BANC.facing(Direction.WEST));
        }
    }

    /** Landing C: orange trees in planters along the cheeks, benches facing the water. */
    private static void landingC(final Site site, final Pen p)
    {
        final int y = treadTop(75);
        for (final int[] t : new int[][] {{4, 78}, {4, 84}, {25, 78}, {25, 84}})
        {
            for (int x = t[0] - 1; x <= t[0] + 1; x++)
            {
                for (int z = t[1] - 1; z <= t[1] + 1; z++)
                {
                    p.set(x, y, z, x == t[0] && z == t[1] ? Blocks.GRASS_BLOCK.defaultBlockState() : Pen.STONE.get());
                    if (!(x == t[0] && z == t[1]))
                    {
                        p.set(x, y + 1, z, Pen.QUARTZ_B.slab(false));
                    }
                }
            }
            p.box(t[0], y + 1, t[1], t[0], y + 4, t[1], Blocks.OAK_LOG.defaultBlockState());
            final BlockState leaf = Blocks.OAK_LEAVES.defaultBlockState().setValue(LeavesBlock.PERSISTENT, true);
            final BlockState bloom = Blocks.FLOWERING_AZALEA_LEAVES.defaultBlockState().setValue(LeavesBlock.PERSISTENT, true);
            for (int dx = -2; dx <= 2; dx++)
            {
                for (int dz = -2; dz <= 2; dz++)
                {
                    for (int dy = 0; dy <= 3; dy++)
                    {
                        if (Math.abs(dx) + Math.abs(dz) + dy * 1.2 <= 3.4 && !(dx == 0 && dz == 0 && dy < 1))
                        {
                            p.setIfAir(t[0] + dx, y + 4 + dy, t[1] + dz, Brush.noise(site.seed(), t[0] + dx, dy, t[1] + dz) < 0.3 ? bloom : leaf);
                        }
                    }
                }
            }
        }
        for (final int z : new int[] {80, 82})
        {
            p.set(10, y + 1, z, Pen.BANC.facing(Direction.WEST));
            p.set(19, y + 1, z, Pen.BANC.facing(Direction.EAST));
        }
    }

    /** At the foot: a pair of tall piers with gold finials and imperial banners, the stair's gate to the square. */
    private static void piers(final Site site, final Pen p)
    {
        final int y = treadTop(102);
        for (final int x : new int[] {2, 27})
        {
            for (int dx = 0; dx <= 1; dx++)
            {
                for (int dz = 0; dz <= 1; dz++)
                {
                    p.box(x + dx, y + 1, 101 + dz, x + dx, y + 7, 101 + dz, Pen.STONE);
                    p.set(x + dx, y + 8, 101 + dz, Pen.TRIM.get());
                }
            }
            p.set(x, y + 9, 101, Pen.GOLD.get());
            p.set(x + 1, y + 9, 101, Pen.GOLD.get());
            p.set(x, y + 9, 102, Pen.GOLD.get());
            p.set(x + 1, y + 9, 102, Pen.GOLD.get());
            p.set(x, y + 10, 101, Pen.GIROUETTE.get());
            p.set(x + 1, y + 10, 102, Pen.LAMPE.get());
            // Banners on the faces looking at the water and at the square
            final Direction in = x < 15 ? Direction.EAST : Direction.WEST;
            final int bx = x < 15 ? x + 2 : x - 1;
            p.set(bx, y + 5, 101, Pen.BANNIERE.facing(in));
            p.set(bx, y + 5, 102, Pen.BANNIERE.facing(in));
            p.set(x, y + 5, 103, Pen.BANNIERE.facing(Direction.SOUTH));
            p.set(x + 1, y + 5, 103, Pen.BANNIERE.facing(Direction.SOUTH));
        }
    }

    /** The top terrace, where the stair meets the garden: urns on piers and two lamps. */
    private static void topTerrace(final Site site, final Pen p)
    {
        final int y = treadTop(0);
        for (final int x : new int[] {3, 26})
        {
            p.box(x, y + 1, 2, x, y + 2, 2, Pen.STONE);
            p.set(x, y + 3, 2, Pen.POT.get());
        }
        for (final int x : new int[] {6, 23})
        {
            p.set(x, y + 1, 7, Pen.LAMPE.get());
        }
        // Two benches facing the water, flowers in tubs behind them
        for (final int x : new int[] {9, 20})
        {
            p.set(x, y + 1, 3, Pen.BANC.facing(x < 15 ? Direction.EAST : Direction.WEST));
        }
    }

    /** Street lamps on each landing, and at the heads of the flights. */
    private static void lamps(final Site site, final Pen p)
    {
        for (final int z : new int[] {22, 35, 48, 61, 74, 87, 96})
        {
            for (final int x : new int[] {2, 27})
            {
                p.set(x, treadTop(z) + 1, z, Pen.LAMPE.get());
            }
        }
    }
}
