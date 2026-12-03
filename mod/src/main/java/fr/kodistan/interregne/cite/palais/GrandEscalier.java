package fr.kodistan.interregne.cite.palais;

import fr.kodistan.interregne.cite.build.Brush;
import fr.kodistan.interregne.cite.build.Canvas;
import fr.kodistan.interregne.cite.build.CiteStructure;
import fr.kodistan.interregne.cite.build.Site;
import fr.kodistan.interregne.cite.decor.MaskedCanvas;
import net.minecraft.core.Direction;
import net.minecraft.world.level.block.Blocks;

/**
 * The great white stair (n° 2), 30 × 106 from the palace platform (Y100, north) down to the square of the Crescent (Y78,
 * south): four flights of gentle half-block steps, each ending on a wide landing, with the water of the palace running
 * down the middle in a chain of basins. Each basin spills into the next over a weir and a sheet of falling water.
 * <pre>
 *   z 0…9     top terrace, level 101 (surface), the basin of the platform feeds the channel
 *   z 10…21   flight A, six blocks down
 *   z 22…35   landing A: flowers in pots along the basins
 *   z 36…47   flight B                       z 48…61  landing B
 *   z 62…73   flight C                       z 74…87  landing C: orange trees in pots on the parapets
 *   z 88…95   flight D, four blocks down     z 96…105 landing D: gate piers on the parapets
 * </pre>
 * Across: x 0 and 29 are the parapets, 1…11 and 18…28 the treads, 12 and 17 the basins' rims, 13…16 the water.
 * <p>
 * The treads are the two flights of the logical plan (volee_ouest, volee_est) and the landings its "paliers": nothing stands
 * on them. Every ornament is on a parapet or on a rim; what did not fit there (the landing A beds, the landing B pavilions,
 * the benches, the urns of the top terrace) is gone (plan logique §4, line 02).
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
        if ((x == 0 || x == W - 1) && !passage(site, x, z))
        {
            // Parapet: one block above the tread, a balustrade on it
            final int top = (s2 + 1) / 2;
            support(site, p, x, z, top);
            p.set(x, top, z, (z % 6 == 0) ? Pen.TRIM.get() : Pen.STONE.get());
            p.rail(x, top + 1, z);
            if (z % 12 == 0 && z > 0 && !open(site, x, z))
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
        // Treads and landings, and the parapet where a path of the plan leaves a landing (the passage to the church)
        support(site, p, x, z, yb);
        final boolean edge = x == 1 || x == 11 || x == 18 || x == 28 || x == 0 || x == W - 1;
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

    /** Whether a path of the logical plan crosses this column: the parapet opens there and no ornament stands on it. */
    private static boolean open(final Site site, final int x, final int z)
    {
        return MaskedCanvas.reserved(site, x, z);
    }

    /**
     * Whether the parapet opens here: a path of the plan crosses it and the ground beyond is at most a step from the landing.
     * Where a path is drawn to a lower ground (the town hall's alley, five blocks under landing B), the parapet stays: an
     * opening there would be a fall, and the way down is the plan's to draw, not the stair's.
     */
    private static boolean passage(final Site site, final int x, final int z)
    {
        return open(site, x, z) && Math.abs(site.ground(x == 0 ? -1 : W, z) - treadTop(z)) <= 1;
    }

    /** The coping of a parapet at row z: one block above the tread, the balustrade stands on it. */
    private static int parapetTop(final int z)
    {
        return (surf2(z) + 1) / 2;
    }

    /** Landing A: a pot of flowers every other block along both rims, where the slab of the rim would be. */
    private static void landingA(final Site site, final Pen p)
    {
        for (int z = 24; z <= 34; z += 2)
        {
            for (final int x : new int[] {12, 17})
            {
                final int y = rimTop(z) + 1;
                p.set(x, y, z, Brush.pottedFlower(site.seed(), x, y, z));
            }
        }
    }

    /** Landing C: orange trees in pots on the parapets, in place of the balustrade. */
    private static void landingC(final Site site, final Pen p)
    {
        for (final int z : new int[] {76, 84})
        {
            for (final int x : new int[] {0, W - 1})
            {
                if (!open(site, x, z))
                {
                    p.set(x, parapetTop(z) + 1, z, Blocks.POTTED_FLOWERING_AZALEA.defaultBlockState());
                }
            }
        }
    }

    /** At the foot: a tall pier with a gold finial and imperial banners on each parapet, the stair's gate to the square. */
    private static void piers(final Site site, final Pen p)
    {
        final int y = treadTop(102);
        for (final int x : new int[] {0, W - 1})
        {
            for (int z = 101; z <= 102; z++)
            {
                p.box(x, y + 1, z, x, y + 7, z, Pen.STONE);
                p.set(x, y + 8, z, Pen.TRIM.get());
                p.set(x, y + 9, z, Pen.GOLD.get());
            }
            p.set(x, y + 10, 101, Pen.GIROUETTE.get());
            p.set(x, y + 10, 102, Pen.LAMPE.get());
            p.set(x, y + 5, 103, Pen.BANNIERE.facing(Direction.SOUTH));
        }
    }

    /** The top terrace, where the stair meets the garden: two lamps on the parapets. */
    private static void topTerrace(final Site site, final Pen p)
    {
        for (final int x : new int[] {0, W - 1})
        {
            p.lamp(x, parapetTop(7) + 2, 7);
        }
    }

    /** Street lamps on the parapets at each landing and at the heads of the flights (the parapet has its own every 12 rows). */
    private static void lamps(final Site site, final Pen p)
    {
        for (final int z : new int[] {22, 35, 48, 61, 74, 87, 96})
        {
            if (z % 12 == 0)
            {
                continue;
            }
            for (final int x : new int[] {0, W - 1})
            {
                if (!open(site, x, z))
                {
                    p.lamp(x, parapetTop(z) + 2, z);
                }
            }
        }
    }
}
