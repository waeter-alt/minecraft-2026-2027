package fr.kodistan.interregne.cite.place;

import fr.kodistan.interregne.cite.CiteCirculation;
import fr.kodistan.interregne.cite.CitePlan;
import fr.kodistan.interregne.cite.CitePlan.Element;
import fr.kodistan.interregne.cite.build.Brush;
import fr.kodistan.interregne.cite.build.Canvas;
import fr.kodistan.interregne.cite.build.CiteStructure;
import fr.kodistan.interregne.cite.build.Mat;
import fr.kodistan.interregne.cite.build.Palettes;
import fr.kodistan.interregne.cite.build.Site;
import fr.kodistan.interregne.cite.build.Spots;
import fr.kodistan.interregne.cite.decor.Lampadaires;
import fr.kodistan.interregne.cite.decor.Mats;
import fr.kodistan.interregne.cite.decor.Trees;
import net.minecraft.core.Direction;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;

import java.util.Set;
import java.util.TreeSet;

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
        // The stalls the logical plan declares (none declared: every stall clear of the fountain)
        final Set<Integer> declared = declared(plan, v, mid);
        for (int x = -100; x <= 100; x++)
        {
            for (int z = -60; z <= 25; z++)
            {
                final double dx = x + 0.5 - v[0];
                final double dz = z + 0.5 - v[1];
                final double d = Math.hypot(dx, dz);
                // The fountain's square interrupts the row of stalls: its side opens onto the Grand-rue
                if (!arc.shape().contains(x + 0.5, z + 0.5) || declared == null && Math.hypot(x + 0.5, z + 0.5) < FOUNTAIN_CLEAR)
                {
                    continue;
                }
                final double s = (Math.toDegrees(Math.atan2(dz, dx)) - v[4]) * Math.PI / 180 * mid;
                final int k = (int) Math.floor(s / UNIT);
                if (declared != null && !declared.contains(k))
                {
                    // No stall on this lot of the arc, nor anything in the gap after it: the square stays open there
                    continue;
                }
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
        final Element square = plan.element("place_du_croissant_marche");
        final double inner = square == null ? 115 : square.shape().v()[2];
        promenade(c, site, v, inner, seed);
        banners(c, site, v, inner);
        islands(c, site, v, inner, seed);
        // A row of lamps between the beds and the stalls, so the square is lit from end to end
        for (double a = v[4] + 3; a <= v[5] - 3; a += 6)
        {
            final double ang = Math.toRadians(a);
            final int lx = (int) Math.floor(v[0] + Math.cos(ang) * ((inner + v[2]) / 2 + 10));
            final int lz = (int) Math.floor(v[1] + Math.sin(ang) * ((inner + v[2]) / 2 + 10));
            if (Math.hypot(lx + 0.5, lz + 0.5) >= FOUNTAIN_CLEAR)
            {
                Lampadaires.lamp(c, lx, site.ground(lx, lz), lz);
            }
        }
        life(site, v, mid);
        // One peddler in the middle stall (the declared stall nearest the middle), looking at the square
        final int kMid = nearest(declared, (int) (Math.toRadians((v[5] - v[4]) / 2) * mid / UNIT));
        final double sMid = kMid * UNIT + FIRST + 2.5;
        final double ang = Math.toRadians(v[4]) + sMid / mid;
        final double rr = v[3] - 2.5;
        final int px = (int) Math.floor(v[0] + Math.cos(ang) * rr);
        final int pz = (int) Math.floor(v[1] + Math.sin(ang) * rr);
        site.vendor(px, site.ground(px, pz) + 1, pz, inward(Math.cos(ang), Math.sin(ang)), "colporteur");
        crowd(site, v, mid);
    }

    /**
     * The stall numbers k (counted along the arc, as in {@link #build}) of the lots the logical plan declares for the arc,
     * or null when it declares none. A lot's centre falls in the middle of its stall.
     */
    private static Set<Integer> declared(final CitePlan plan, final double[] v, final double mid)
    {
        if (plan.circulation == null || plan.circulation.lotsOf("etals_du_marche").isEmpty())
        {
            return null;
        }
        final Set<Integer> ks = new TreeSet<>();
        for (final CiteCirculation.Lot lot : plan.circulation.lotsOf("etals_du_marche"))
        {
            final double[] b = lot.shape().bounds();
            final double dx = (b[0] + b[2]) / 2 - v[0];
            final double dz = (b[1] + b[3]) / 2 - v[1];
            final double s = (Math.toDegrees(Math.atan2(dz, dx)) - v[4]) * Math.PI / 180 * mid;
            ks.add((int) Math.floor(s / UNIT));
        }
        return ks;
    }

    private static int nearest(final Set<Integer> declared, final int k)
    {
        if (declared == null || declared.contains(k))
        {
            return k;
        }
        int best = k;
        for (final int d : declared)
        {
            if (best == k || Math.abs(d - k) < Math.abs(best - k))
            {
                best = d;
            }
        }
        return best;
    }

    /**
     * The market's crowd, in the open walk in front of the stalls: the town crier at the middle of the arc, a guard at each end,
     * and every third stall a shopper or two to stroll and look at the wares.
     */
    private static void crowd(final Site site, final double[] v, final double mid)
    {
        final int stalls = (int) (Math.toRadians(v[5] - v[4]) * mid / UNIT);
        final String[] shoppers = {"passante", "bourgeois", "passant", "ouvrier"};
        final double depth = 8.5;
        final int[] c = at(v, mid, stalls / 2, 2.5, depth);
        Spots.figurant(site, c[0], site.ground(c[0], c[1]) + 1, c[1], facingStall(v, c), "crieur_marche", "milieu");
        for (final int k : new int[] {2, stalls - 3})
        {
            final int[] g = at(v, mid, k, 2.5, depth);
            Spots.figurant(site, g[0], site.ground(g[0], g[1]) + 1, g[1], facingStall(v, g), "garde_imperial", "marche" + k);
        }
        int i = 0;
        for (int k = 3; k < stalls - 3; k += 3)
        {
            for (int j = 0; j < 2; j++)
            {
                if (Math.abs(k - stalls / 2) <= 1)
                {
                    continue;
                }
                final int[] s = at(v, mid, k, 1.0 + j * 2.5, depth + j * 2);
                final String who = shoppers[Math.floorMod(i++, shoppers.length)];
                Spots.figurant(site, s[0], site.ground(s[0], s[1]) + 1, s[1], facingStall(v, s), who, "marche" + k + "-" + j);
            }
        }
    }

    /**
     * Toward the stalls (away from the square's centre).
     */
    private static Direction facingStall(final double[] v, final int[] at)
    {
        return inward(at[0] - v[0], at[1] - v[1]).getOpposite();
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
            if (iv == 4)
            {
                c.set(x, g + 3, z, Blocks.LANTERN.defaultBlockState().setValue(net.minecraft.world.level.block.LanternBlock.HANGING, true));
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
    private static void promenade(final Canvas c, final Site site, final double[] v, final double inner, final long seed)
    {
        final double r = inner + 7.5;
        for (double a = v[4] + 3; a <= v[5] - 3; a += 1.0)
        {
            final double ang = Math.toRadians(a);
            final int x = (int) Math.floor(v[0] + Math.cos(ang) * r);
            final int z = (int) Math.floor(v[1] + Math.sin(ang) * r);
            final int step = (int) Math.round((a - v[4]) / 1.0);
            if (Math.hypot(x + 0.5, z + 0.5) < FOUNTAIN_CLEAR)
            {
                continue;
            }
            final int g = site.ground(x, z);
            // The canal is on the inner side: the seat looks at it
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
     * Round beds in the middle of the square, each with a small tree, a flowered ring and four benches facing it.
     */
    private static void islands(final Canvas c, final Site site, final double[] v, final double inner, final long seed)
    {
        final double r = (inner + v[2]) / 2 + 4;
        final double[] angles = {v[4] + 7, v[4] + 16, v[5] - 16, v[5] - 7};
        for (int i = 0; i < angles.length; i++)
        {
            final double ang = Math.toRadians(angles[i]);
            final int cx = (int) Math.floor(v[0] + Math.cos(ang) * r);
            final int cz = (int) Math.floor(v[1] + Math.sin(ang) * r);
            final int g = site.ground(cx, cz);
            for (int dx = -3; dx <= 3; dx++)
            {
                for (int dz = -3; dz <= 3; dz++)
                {
                    final double d = Math.hypot(dx, dz);
                    final int x = cx + dx;
                    final int z = cz + dz;
                    if (d <= 2.3)
                    {
                        c.set(x, g, z, Blocks.GRASS_BLOCK.defaultBlockState());
                        c.set(x, g + 1, z, d > 1.8 ? Palettes.PIERRE_USEE.get() : d < 0.5 ? Blocks.AIR.defaultBlockState() : Brush.flower(seed, x, g + 1, z));
                    }
                }
            }
            Trees.round(c, cx, g, cz, seed + i, 3, 2.0, i % 2 == 0 ? Mats.FEUILLES_CERISIER : Mats.FEUILLES_CHENE,
              i % 2 == 0 ? Blocks.CHERRY_LOG.defaultBlockState() : Blocks.OAK_LOG.defaultBlockState());
            for (final Direction d : Direction.Plane.HORIZONTAL)
            {
                c.set(cx + 4 * d.getStepX(), g + 1, cz + 4 * d.getStepZ(), Mats.BANC.facing(d.getOpposite()));
            }
        }
    }

    /**
     * Where a point lies in the stall row: stall k, {@code along} blocks into its five, {@code depth} blocks in from the rim.
     */
    private static int[] at(final double[] v, final double mid, final int k, final double along, final double depth)
    {
        final double ang = Math.toRadians(v[4]) + (k * UNIT + FIRST + along) / mid;
        final double d = v[3] - depth;
        return new int[] {(int) Math.floor(v[0] + Math.cos(ang) * d), (int) Math.floor(v[1] + Math.sin(ang) * d)};
    }

    /**
     * Animals and a donkey of the market: parrots on two stalls' back beams, hens pecking in front of the apple stall, a
     * cat on a stall floor, a donkey in a gap with its hay.
     */
    private static void life(final Site site, final double[] v, final double mid)
    {
        final Canvas c = site.canvas();
        int[] p = at(v, mid, 2, 0.5, 0.5);
        site.animal(p[0], site.ground(p[0], p[1]) + 5, p[1], "minecraft:parrot", "perroquet-0");
        p = at(v, mid, 13, 0.5, 0.5);
        site.animal(p[0], site.ground(p[0], p[1]) + 5, p[1], "minecraft:parrot", "perroquet-1");
        for (int i = 0; i < 3; i++)
        {
            p = at(v, mid, 7, 1 + i * 1.5, 5.8);
            site.animal(p[0], site.ground(p[0], p[1]) + 1, p[1], "minecraft:chicken", "poule-" + i);
        }
        p = at(v, mid, 1, 2.5, 2.5);
        site.animal(p[0], site.ground(p[0], p[1]) + 1, p[1], "minecraft:cat", "chat-0");
        p = at(v, mid, 11, 0.5, 2.5);
        site.animal(p[0], site.ground(p[0], p[1]) + 1, p[1], "minecraft:cat", "chat-1");
        p = at(v, mid, 4, 5.3, 2.0);
        final int g = site.ground(p[0], p[1]);
        site.animal(p[0], g + 1, p[1], "minecraft:donkey", "ane");
        c.set(p[0] + 1, g + 1, p[1], Blocks.HAY_BLOCK.defaultBlockState());
    }

    /**
     * Tall poles with banners across the middle of the square.
     */
    private static void banners(final Canvas c, final Site site, final double[] v, final double inner)
    {
        final double r = (inner + v[2]) / 2 - 3;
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
