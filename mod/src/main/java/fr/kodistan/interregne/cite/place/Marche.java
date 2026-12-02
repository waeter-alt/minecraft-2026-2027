package fr.kodistan.interregne.cite.place;

import fr.kodistan.interregne.cite.CitePlan;
import fr.kodistan.interregne.cite.CitePlan.Element;
import fr.kodistan.interregne.cite.build.Brush;
import fr.kodistan.interregne.cite.build.Canvas;
import fr.kodistan.interregne.cite.build.CiteStructure;
import fr.kodistan.interregne.cite.build.Mat;
import fr.kodistan.interregne.cite.build.Palettes;
import fr.kodistan.interregne.cite.build.Site;
import fr.kodistan.interregne.cite.decor.Lampadaires;
import fr.kodistan.interregne.cite.decor.Mats;
import net.minecraft.core.Direction;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;

/**
 * The market crescent: along its outer edge a row of stalls, each five blocks wide and five deep on a wooden floor,
 * with a striped awning (red, blue, green in turn), a counter of the kit, crates of goods (apples, fish, cloth, vegetables
 * by turns), a barrel on its side and the posts that carry the roof; three blocks of passage between two stalls, with a
 * lamp in every other gap and a barrel or a pile of crates in the rest. Along the canal on the inner edge, a promenade
 * of benches, flower boxes and lamps; banners on tall poles in the middle of the square. One peddler stands in a stall.
 * Drawn in plan coordinates, from the plan's "etals_du_marche" arc.
 */
public final class Marche implements CiteStructure
{
    public static final String ID = "marche_croissant";

    private static final Mat[] AWNINGS = {Mats.AUVENT_ROUGE, Mats.AUVENT_BLEU, Mats.AUVENT_VERT};
    private static final Mat[] CRATES = {Mats.CAISSE_POMMES, Mats.CAISSE_POISSONS, Mats.CAISSE_TISSUS, Mats.CAISSE_LEGUMES};
    private static final double UNIT = 8;
    private static final double FIRST = 1.5;
    private static final double FOUNTAIN_CLEAR = 19;

    @Override
    public boolean needsDoor()
    {
        return false;
    }

    @Override
    public int clearHeight()
    {
        return 0;
    }

    @Override
    public void build(final Site site)
    {
        final CitePlan plan = site.plan();
        final Element arc = plan == null ? null : plan.element("etals_du_marche");
        if (arc == null)
        {
            return;
        }
        final double[] v = arc.shape().v();
        final Canvas c = site.canvas();
        final long seed = site.seed();
        final double mid = (v[2] + v[3]) / 2;
        for (int x = -100; x <= 100; x++)
        {
            for (int z = -60; z <= 25; z++)
            {
                final double dx = x + 0.5 - v[0];
                final double dz = z + 0.5 - v[1];
                final double d = Math.hypot(dx, dz);
                // The fountain's square interrupts the row of stalls: its side opens onto the Grand-rue
                if (!arc.shape().contains(x + 0.5, z + 0.5) || Math.hypot(x + 0.5, z + 0.5) < FOUNTAIN_CLEAR)
                {
                    continue;
                }
                final double s = (Math.toDegrees(Math.atan2(dz, dx)) - v[4]) * Math.PI / 180 * mid;
                final int k = (int) Math.floor(s / UNIT);
                final double u = s - k * UNIT;
                final int iv = (int) Math.floor(v[3] - d);
                final int g = site.ground(x, z);
                final Direction in = inward(dx, dz);
                if (u >= FIRST && u < FIRST + 5)
                {
                    stall(c, x, z, g, k, (int) Math.floor(u - FIRST), iv, in, seed);
                }
                else
                {
                    gap(c, x, z, g, k, u - (FIRST + 5), iv, seed);
                }
            }
        }
        promenade(c, site, v, seed);
        banners(c, site, v);
        // One peddler in the middle stall, looking at the square
        final int kMid = (int) (Math.toRadians((v[5] - v[4]) / 2) * mid / UNIT);
        final double sMid = kMid * UNIT + FIRST + 2.5;
        final double ang = Math.toRadians(v[4]) + sMid / mid;
        final double rr = v[3] - 2.5;
        final int px = (int) Math.floor(v[0] + Math.cos(ang) * rr);
        final int pz = (int) Math.floor(v[1] + Math.sin(ang) * rr);
        site.vendor(px, site.ground(px, pz) + 1, pz, inward(Math.cos(ang), Math.sin(ang)), "colporteur");
    }

    /**
     * The side of the square, the cardinal direction closest to the way from this point to the arc's centre.
     */
    private static Direction inward(final double dx, final double dz)
    {
        return Math.abs(dx) >= Math.abs(dz) ? (dx > 0 ? Direction.WEST : Direction.EAST) : (dz > 0 ? Direction.NORTH : Direction.SOUTH);
    }

    /**
     * iu 0…4 along the stall, iv 0 (the back, on the rim) to 4 (the front, toward the square).
     */
    private static void stall(final Canvas c, final int x, final int z, final int g, final int k, final int iu, final int iv, final Direction in, final long seed)
    {
        final Mat awning = AWNINGS[Math.floorMod(k, AWNINGS.length)];
        final Mat crate = CRATES[Math.floorMod(k, CRATES.length)];
        c.set(x, g, z, Palettes.PLANCHER.get());
        final boolean corner = (iu == 0 || iu == 4) && (iv == 0 || iv == 4);
        if (corner)
        {
            for (int y = g + 1; y <= g + 3; y++)
            {
                c.set(x, y, z, Palettes.RAMBARDE.get());
            }
        }
        if (iv >= 1)
        {
            c.set(x, g + 4, z, awning.facing(in));
        }
        else
        {
            c.set(x, g + 4, z, Palettes.PLANCHER.get());
        }
        if (iv == 3)
        {
            c.set(x, g + 1, z, Mats.ETAL.facing(in));
        }
        else if (iv == 1 && (iu == 1 || iu == 3))
        {
            c.set(x, g + 1, z, crate.get());
            if (iu == 3)
            {
                c.set(x, g + 2, z, CRATES[Math.floorMod(k + 1, CRATES.length)].get());
            }
        }
        else if (iv == 2 && iu == 0)
        {
            c.set(x, g + 1, z, Mats.TONNEAU.facing(in.getClockWise()));
        }
        else if (iv == 0 && iu == 2)
        {
            // A hanging lantern from the back beam
            c.set(x, g + 3, z, Blocks.LANTERN.defaultBlockState().setValue(net.minecraft.world.level.block.LanternBlock.HANGING, true));
            c.set(x, g + 4, z, Palettes.PLANCHER.get());
        }
    }

    private static void gap(final Canvas c, final int x, final int z, final int g, final int k, final double along, final int iv, final long seed)
    {
        if (along < 0.5 || along >= 2.5 || iv != 2)
        {
            return;
        }
        if (Math.floorMod(k, 2) == 0 && along >= 1.0 && along < 2.0)
        {
            Lampadaires.lamp(c, x, g, z);
        }
        else if (along >= 1.0 && along < 2.0)
        {
            c.set(x, g + 1, z, Blocks.BARREL.defaultBlockState());
            c.set(x, g + 2, z, Brush.pottedFlower(seed, x, g + 2, z));
        }
    }

    /**
     * Benches, flower boxes and lamps on the promenade between the canal and the square, facing the water.
     */
    private static void promenade(final Canvas c, final Site site, final double[] v, final long seed)
    {
        final double r = v[2] + 7.5;
        for (double a = v[4] + 3; a <= v[5] - 3; a += 1.0)
        {
            final double ang = Math.toRadians(a);
            final int x = (int) Math.floor(v[0] + Math.cos(ang) * r);
            final int z = (int) Math.floor(v[1] + Math.sin(ang) * r);
            final int step = (int) Math.round((a - v[4]) / 1.0);
            final int g = site.ground(x, z);
            // The canal is on the north side: the seat looks at it
            if (step % 12 == 6)
            {
                Lampadaires.lamp(c, x, g, z);
            }
            else if (step % 12 == 3 || step % 12 == 9)
            {
                c.set(x, g + 1, z, Mats.BANC.facing(inward(x + 0.5 - v[0], z + 0.5 - v[1])));
            }
            else if (step % 12 == 0)
            {
                c.set(x, g + 1, z, Brush.pottedFlower(seed, x, g + 1, z));
            }
        }
    }

    /**
     * Tall poles with banners across the middle of the square.
     */
    private static void banners(final Canvas c, final Site site, final double[] v)
    {
        final double r = (v[2] + v[3]) / 2 + 3;
        final BlockState[] flags = {Blocks.RED_BANNER.defaultBlockState(), Blocks.YELLOW_BANNER.defaultBlockState(), Blocks.BLUE_BANNER.defaultBlockState()};
        int i = 0;
        for (double a = v[4] + 9; a <= v[5] - 9; a += 14)
        {
            final double ang = Math.toRadians(a);
            final int x = (int) Math.floor(v[0] + Math.cos(ang) * r);
            final int z = (int) Math.floor(v[1] + Math.sin(ang) * r);
            final int g = site.ground(x, z);
            c.set(x, g, z, Palettes.PIERRE_CHAINE.get());
            for (int y = g + 1; y <= g + 7; y++)
            {
                c.set(x, y, z, Palettes.RAMBARDE.get());
            }
            c.set(x, g + 8, z, flags[i++ % flags.length]);
        }
    }
}
