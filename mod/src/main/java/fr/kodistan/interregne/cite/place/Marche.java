package fr.kodistan.interregne.cite.place;

import fr.kodistan.interregne.cite.CiteCirculation;
import fr.kodistan.interregne.cite.CitePlan;
import fr.kodistan.interregne.cite.CitePlan.Element;
import fr.kodistan.interregne.cite.build.Auvent;
import fr.kodistan.interregne.cite.build.Brush;
import fr.kodistan.interregne.cite.build.Canvas;
import fr.kodistan.interregne.cite.build.CiteStructure;
import fr.kodistan.interregne.cite.build.Geant;
import fr.kodistan.interregne.cite.build.Palettes;
import fr.kodistan.interregne.cite.build.Site;
import fr.kodistan.interregne.cite.build.Spots;
import fr.kodistan.interregne.cite.decor.Lampadaires;
import fr.kodistan.interregne.cite.decor.Mats;
import fr.kodistan.interregne.cite.decor.Trees;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.level.block.BarrelBlock;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.LanternBlock;
import net.minecraft.world.level.block.SlabBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.minecraft.world.level.block.state.properties.SlabType;

import java.util.Set;

/**
 * The market, in two passes under one structure id. First the crescent's decor, from the plan's "etals_du_marche" arc:
 * a promenade of benches, flower boxes and lamps along the canal, banners on tall poles, round beds with a tree, a row of
 * lamps, the animals, and the peddler with his barrel and crate; none of it inside the fountain's square (radius
 * {@link #FOUNTAIN_CLEAR}), whose four ways must stay open. Then the stalls around the fountain, one per lot of
 * "etals_de_la_fontaine": five blocks by five on a wooden floor, turned toward the fountain, with a striped awning, a
 * counter whose middle shows the two crates of the vendor's goods on either side of his barrel, and the vendor behind it
 * (table {@link Etals#METIERS}).
 * The crowd (the town crier, two guards, shoppers) stands at the edge of the four ways. At each tip of the crescent, an
 * arch over the fountain's ring way where it enters the square (concept 14): two piers of chained stone, a wooden lintel
 * and the market's board on top, {@link #ARCH_PASSAGE} blocks free between the piers so the way stays clear. Drawn in plan
 * coordinates.
 */
public final class Marche implements CiteStructure
{
    public static final String ID = "marche_croissant";
    public static final String STALLS = "etals_de_la_fontaine";
    /** No piece of the crescent's decor within this distance of the fountain's centre. */
    public static final double FOUNTAIN_CLEAR = 31;
    /** The peddler's place on the crescent: this angle of its arc, two blocks out from the promenade. */
    static final double PEDDLER_ANGLE = 75;
    /** The town crier: in the fountain's walk, beside the south way, looking at who comes up from the Grand-rue. */
    static final int[] CRIER = {4, 16};
    private static final double UNIT = 8;
    private static final double FIRST = 1.5;
    /** The bare board of a stall's counter, at the height of a table. */
    private static final BlockState COUNTER = Blocks.SPRUCE_SLAB.defaultBlockState().setValue(SlabBlock.TYPE, SlabType.TOP);
    /** The way the arches stand over: it ends at both tips of the crescent. */
    static final String ARCH_WAY = "anneau_fontaine";
    /** Blocks between the two piers of an arch, centred on the way. */
    static final int ARCH_PASSAGE = 10;
    /** Height of an arch's piers above the highest ground under it. */
    static final int ARCH_PIER = 10;
    /** How far from the way's end, along it, the arch stands: just out of the crescent, where the way is still a band. */
    private static final int ARCH_SETBACK = 2;
    public static final String ARCH_BOARD = "panneau_arche";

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
        if (plan == null)
        {
            return;
        }
        final Element arc = plan.element("etals_du_marche");
        if (arc != null)
        {
            crescent(site, plan, arc.shape().v());
        }
        if (plan.circulation != null)
        {
            for (final CiteCirculation.Lot lot : plan.circulation.lotsOf(STALLS))
            {
                final Etals.Metier metier = Etals.METIERS.get(lot.id());
                if (metier != null && lot.door() != null && "circle".equals(lot.shape().type()))
                {
                    stall(site, lot, metier);
                }
            }
        }
        crowd(site);
        if (plan.circulation != null && plan.circulation.path(ARCH_WAY) != null)
        {
            final double[][] l = plan.circulation.path(ARCH_WAY).line();
            arch(site, plan.circulation.path(ARCH_WAY), l[0], l[1]);
            arch(site, plan.circulation.path(ARCH_WAY), l[l.length - 1], l[l.length - 2]);
        }
    }

    /**
     * The arch over the way where it leaves the crescent's tip at {@code end}, toward {@code next}: the piers on either side
     * of the way's band, out of it, the lintel across, the board on the lintel facing the street.
     */
    private static void arch(final Site site, final CiteCirculation.Path way, final double[] end, final double[] next)
    {
        final Canvas c = site.canvas();
        final Direction street = cardinal(next[0] - end[0], next[1] - end[1]);
        final Direction across = street.getClockWise();
        final boolean alongX = across.getAxis() == Direction.Axis.X;
        // The row of the arch, ARCH_SETBACK blocks down the way from its end
        final int row = (int) Math.floor(alongX ? end[1] : end[0]) + ARCH_SETBACK * (alongX ? street.getStepZ() : street.getStepX());
        final int from = (int) Math.floor(alongX ? end[0] : end[1]);
        int min = Integer.MAX_VALUE;
        int max = Integer.MIN_VALUE;
        for (int a = from - 15; a <= from + 15; a++)
        {
            if (alongX ? way.containsBlock(a, row) : way.containsBlock(row, a))
            {
                min = Math.min(min, a);
                max = Math.max(max, a);
            }
        }
        if (min > max)
        {
            return;
        }
        final int first = (int) Math.round((min + max + 1) / 2.0 - ARCH_PASSAGE / 2.0);
        final int pierA = first - 1;
        final int pierB = first + ARCH_PASSAGE;
        int top = Integer.MIN_VALUE;
        for (int a = pierA; a <= pierB; a++)
        {
            top = Math.max(top, alongX ? site.ground(a, row) : site.ground(row, a));
        }
        top += ARCH_PIER;
        for (final int a : new int[] {pierA, pierB})
        {
            final int x = alongX ? a : row;
            final int z = alongX ? row : a;
            for (int y = site.ground(x, z) + 1; y <= top; y++)
            {
                c.set(x, y, z, Palettes.PIERRE_CHAINE.get());
            }
        }
        BlockState lintel = Palettes.COLOMBAGE_BRUN.get();
        if (lintel.hasProperty(BlockStateProperties.AXIS))
        {
            lintel = lintel.setValue(BlockStateProperties.AXIS, across.getAxis());
        }
        for (int a = pierA; a <= pierB; a++)
        {
            c.set(alongX ? a : row, top + 1, alongX ? row : a, lintel);
        }
        // The board over the whole lintel: its cells, turned toward the street, start at the first pier
        int low = Integer.MAX_VALUE;
        for (final BlockPos p : Geant.cells(ARCH_BOARD, street))
        {
            low = Math.min(low, alongX ? p.getX() : p.getZ());
        }
        final int at = pierA - low;
        Geant.put(c, ARCH_BOARD, alongX ? at : row, top + 2, alongX ? row : at, street);
    }

    private static boolean clearOfFountain(final double x, final double z, final double reach)
    {
        return Math.hypot(x + 0.5, z + 0.5) - reach >= FOUNTAIN_CLEAR;
    }

    /**
     * The first pass: the crescent's decor, every piece clear of the fountain's square.
     */
    private static void crescent(final Site site, final CitePlan plan, final double[] v)
    {
        final Canvas c = site.canvas();
        final long seed = site.seed();
        final double mid = (v[2] + v[3]) / 2;
        final Element square = plan.element("place_du_croissant_marche");
        final double inner = square == null ? 115 : square.shape().v()[2];
        promenade(c, site, v, inner, seed);
        banners(c, site, v, inner);
        islands(c, site, v, inner, seed);
        // A row of lamps between the beds and the old row of stalls, so the square is lit from end to end
        for (double a = v[4] + 3; a <= v[5] - 3; a += 6)
        {
            final double ang = Math.toRadians(a);
            final int lx = (int) Math.floor(v[0] + Math.cos(ang) * ((inner + v[2]) / 2 + 10));
            final int lz = (int) Math.floor(v[1] + Math.sin(ang) * ((inner + v[2]) / 2 + 10));
            if (clearOfFountain(lx, lz, 1))
            {
                Lampadaires.lamp(c, lx, site.ground(lx, lz), lz);
            }
        }
        life(site, v, mid);
        // The peddler keeps his own catalogue and his place on the crescent, beside his barrel and a crate of cloth
        final double ang = Math.toRadians(PEDDLER_ANGLE);
        final double r = inner + 9.5;
        final int px = (int) Math.floor(v[0] + Math.cos(ang) * r);
        final int pz = (int) Math.floor(v[1] + Math.sin(ang) * r);
        final Direction toSquare = inward(Math.cos(ang), Math.sin(ang)).getOpposite();
        final int g = site.ground(px, pz);
        site.vendor(px, g + 1, pz, toSquare, "colporteur");
        final Direction side = toSquare.getClockWise();
        c.set(px + side.getStepX(), site.ground(px + side.getStepX(), pz + side.getStepZ()) + 1, pz + side.getStepZ(), Mats.TONNEAU.facing(toSquare));
        c.set(px - side.getStepX(), site.ground(px - side.getStepX(), pz - side.getStepZ()) + 1, pz - side.getStepZ(), Mats.CAISSE_TISSUS.get());
        // Two of his customers, in front of him
        for (int i = 0; i < 2; i++)
        {
            final int sx = px + toSquare.getStepX() * 2 + side.getStepX() * (i == 0 ? 1 : -1);
            final int sz = pz + toSquare.getStepZ() * 2 + side.getStepZ() * (i == 0 ? 1 : -1);
            Spots.figurant(site, sx, site.ground(sx, sz) + 1, sz, toSquare.getOpposite(), i == 0 ? "bourgeois" : "passante", "colporteur-" + i);
        }
    }

    /**
     * The crowd of the fountain's square, at the edge of its four ways: the town crier beside the south way, a guard at the
     * mouth of the east and of the west way, and a shopper in front of each stall next to a way, looking at its wares.
     */
    private static void crowd(final Site site)
    {
        Spots.figurant(site, CRIER[0], site.ground(CRIER[0], CRIER[1]) + 1, CRIER[1], Direction.SOUTH, "crieur_marche", "milieu");
        Spots.figurant(site, 16, site.ground(16, -5) + 1, -5, Direction.EAST, "garde_imperial", "marche-est");
        Spots.figurant(site, -17, site.ground(-17, -5) + 1, -5, Direction.WEST, "garde_imperial", "marche-ouest");
        final String[] shoppers = {"passante", "bourgeois", "passant", "ouvrier"};
        final CitePlan plan = site.plan();
        if (plan == null || plan.circulation == null)
        {
            return;
        }
        int i = 0;
        for (final CiteCirculation.Lot lot : plan.circulation.lotsOf(STALLS))
        {
            if (!SHOPPED.contains(lot.id()))
            {
                continue;
            }
            final double[] s = lot.shape().v();
            final double d = Math.hypot(s[0], s[1]);
            // In the walk between the fountain's rim and the counter, on the line from the fountain to the stall
            final int x = (int) Math.floor(s[0] / d * 16);
            final int z = (int) Math.floor(s[1] / d * 16);
            final String who = shoppers[Math.floorMod(i++, shoppers.length)];
            Spots.figurant(site, x, site.ground(x, z) + 1, z, cardinal(s[0] - x - 0.5, s[1] - z - 0.5), who, "marche-" + lot.id());
        }
    }

    /** The stalls next to a way, each with a shopper in front: east and west the outermost, south the two by the Grand-rue, north both. */
    private static final Set<String> SHOPPED = Set.of("etal_fruits", "etal_poissons", "etal_fromages", "etal_viande", "etal_epices", "etal_pain");

    /**
     * The side of the square, the cardinal direction closest to the way from this point to the arc's centre.
     */
    private static Direction inward(final double dx, final double dz)
    {
        return Math.abs(dx) >= Math.abs(dz) ? (dx > 0 ? Direction.WEST : Direction.EAST) : (dz > 0 ? Direction.NORTH : Direction.SOUTH);
    }

    /**
     * The cardinal direction closest to this way.
     */
    static Direction cardinal(final double dx, final double dz)
    {
        return Math.abs(dx) >= Math.abs(dz) ? (dx > 0 ? Direction.EAST : Direction.WEST) : (dz > 0 ? Direction.SOUTH : Direction.NORTH);
    }

    /**
     * One stall on its lot: the 5 × 5 square of the lot's diameter, turned so its front faces the lot's door (toward the
     * fountain), as the controller's C3 sees it. In the stall's own grid, iu 0…4 runs along the front and iv 0 (the back)
     * to 4 (the front); the grid is turned, so the cells of a feature drawn once (a post, a crate, the vendor) are the ones
     * nearest to its place on that grid, and a crate is never drawn twice.
     */
    private static void stall(final Site site, final CiteCirculation.Lot lot, final Etals.Metier metier)
    {
        final Canvas c = site.canvas();
        final double[] s = lot.shape().v();
        final double cx = s[0];
        final double cz = s[1];
        final double half = s[2];
        double ux = lot.door().x() - cx;
        double uz = lot.door().z() - cz;
        final double n = Math.hypot(ux, uz);
        ux /= n;
        uz /= n;
        final Direction in = cardinal(ux, uz);
        final int reach = (int) Math.ceil(half * Math.sqrt(2)) + 1;
        final java.util.Map<Long, Integer> roof = new java.util.HashMap<>();
        for (int x = (int) Math.floor(cx) - reach; x <= (int) Math.floor(cx) + reach; x++)
        {
            for (int z = (int) Math.floor(cz) - reach; z <= (int) Math.floor(cz) + reach; z++)
            {
                final double dx = x + 0.5 - cx;
                final double dz = z + 0.5 - cz;
                final double a = dx * ux + dz * uz;
                final double b = dz * ux - dx * uz;
                if (Math.max(Math.abs(a), Math.abs(b)) > half + 1e-9)
                {
                    continue;
                }
                final int iv = Math.min(4, Math.max(0, (int) Math.floor(a + half)));
                final int g = site.ground(x, z);
                c.set(x, g, z, Palettes.PLANCHER.get());
                roof.put(BlockPos.asLong(x, 0, z), g);
                if (iv == 3)
                {
                    c.set(x, g + 1, z, COUNTER);
                }
            }
        }
        awning(c, roof, in, metier.auvent());
        // Posts at the four corners, a hanging lantern on the two in front
        for (final int iu : new int[] {0, 4})
        {
            for (final int iv : new int[] {0, 4})
            {
                final int[] p = cell(cx, cz, ux, uz, half, iu, iv);
                final int g = site.ground(p[0], p[1]);
                c.set(p[0], g + 1, p[1], Palettes.RAMBARDE.get());
                c.set(p[0], g + 2, p[1], Palettes.RAMBARDE.get());
                c.set(p[0], g + 3, p[1], iv == 4 ? Blocks.LANTERN.defaultBlockState().setValue(LanternBlock.HANGING, true) : Palettes.RAMBARDE.get());
            }
        }
        // A lantern hanging from the back beam
        int[] p = cell(cx, cz, ux, uz, half, 2, 0);
        c.set(p[0], site.ground(p[0], p[1]) + 3, p[1], Blocks.LANTERN.defaultBlockState().setValue(LanternBlock.HANGING, true));
        // The goods on the counter, in front of the customer: the two crates of the trade on either side of the vendor's
        // barrel. Not the kit's etal_marche: that counter is heaped with apples and made every stall look like the fruiterer's
        // On a stall turned at an angle two cells of the grid can fall on the same block: a crate then moves one cell out
        final int[] till = cell(cx, cz, ux, uz, half, 2, 3);
        c.set(till[0], site.ground(till[0], till[1]) + 1, till[1], Blocks.BARREL.defaultBlockState().setValue(BarrelBlock.FACING, Direction.UP));
        final int[] left = freeCell(cx, cz, ux, uz, half, till, null, 1, 0);
        c.set(left[0], site.ground(left[0], left[1]) + 1, left[1], metier.caisseA().get());
        final int[] right = freeCell(cx, cz, ux, uz, half, till, left, 3, 4);
        c.set(right[0], site.ground(right[0], right[1]) + 1, right[1], metier.caisseB().get());
        // Barrels on their side at the back corners, the stall's stock
        p = cell(cx, cz, ux, uz, half, 0, 2);
        c.set(p[0], site.ground(p[0], p[1]) + 1, p[1], Mats.TONNEAU.facing(in.getClockWise()));
        p = cell(cx, cz, ux, uz, half, 4, 2);
        c.set(p[0], site.ground(p[0], p[1]) + 1, p[1], Mats.TONNEAU.facing(in.getCounterClockWise()));
        // The vendor behind the counter, in the middle of the stall, nothing over his head but the awning
        p = cell(cx, cz, ux, uz, half, 2, 2);
        final int g = site.ground(p[0], p[1]);
        c.clear(p[0], g + 1, p[1], p[0], g + 3, p[1]);
        site.vendor(p[0], g + 1, p[1], in, metier.vendeur());
    }

    /**
     * A stall's awning, 4 above the floor of each cell of {@code roof} (packed x, z → ground), as {@link Auvent#etal}
     * lays it: a sloped row at the back and one at the front, flat rows between, the ridge across {@code in} (Duncan's
     * point 17). A stall square to the axes on level ground is {@link Auvent#etal} itself. A stall turned at an angle has
     * staggered edges that no rectangle covers: each line of cells running along {@code in} gets the same profile, sloped
     * at its two ends and flat between, so no sloped block stands behind another.
     */
    private static void awning(final Canvas c, final java.util.Map<Long, Integer> roof, final Direction in, final String couleur)
    {
        int x0 = Integer.MAX_VALUE;
        int z0 = Integer.MAX_VALUE;
        int x1 = Integer.MIN_VALUE;
        int z1 = Integer.MIN_VALUE;
        final Set<Integer> grounds = new java.util.HashSet<>(roof.values());
        for (final long k : roof.keySet())
        {
            x0 = Math.min(x0, BlockPos.getX(k));
            x1 = Math.max(x1, BlockPos.getX(k));
            z0 = Math.min(z0, BlockPos.getZ(k));
            z1 = Math.max(z1, BlockPos.getZ(k));
        }
        if (grounds.size() == 1 && (long) (x1 - x0 + 1) * (z1 - z0 + 1) == roof.size())
        {
            Auvent.etal(c, x0, z0, x1, z1, grounds.iterator().next() + 4, in.getAxis() == Direction.Axis.Z ? Direction.Axis.X : Direction.Axis.Z, couleur);
            return;
        }
        final BlockState toFront = Auvent.incline(couleur).facing(in);
        final BlockState toBack = Auvent.incline(couleur).facing(in.getOpposite());
        final BlockState flat = Auvent.droit(couleur).facing(in);
        for (final var e : roof.entrySet())
        {
            final int x = BlockPos.getX(e.getKey());
            final int z = BlockPos.getZ(e.getKey());
            final boolean front = roof.containsKey(BlockPos.asLong(x + in.getStepX(), 0, z + in.getStepZ()));
            final boolean back = roof.containsKey(BlockPos.asLong(x - in.getStepX(), 0, z - in.getStepZ()));
            c.set(x, e.getValue() + 4, z, front == back ? flat : front ? toBack : toFront);
        }
    }

    /**
     * The block of counter cell (first, 3), or of (second, 3) when the first falls on a block already taken.
     */
    private static int[] freeCell(final double cx, final double cz, final double ux, final double uz, final double half, final int[] taken,
      final int[] other, final int first, final int second)
    {
        final int[] p = cell(cx, cz, ux, uz, half, first, 3);
        final boolean clash = java.util.Arrays.equals(p, taken) || java.util.Arrays.equals(p, other);
        return clash ? cell(cx, cz, ux, uz, half, second, 3) : p;
    }

    /**
     * The block nearest to the centre of cell (iu, iv) of a stall's turned grid.
     */
    static int[] cell(final double cx, final double cz, final double ux, final double uz, final double half, final int iu, final int iv)
    {
        final double a = iv + 0.5 - half;
        final double b = iu + 0.5 - half;
        // b runs along dz·ux − dx·uz: its unit vector is (−uz, ux)
        final double px = cx + a * ux - b * uz;
        final double pz = cz + a * uz + b * ux;
        // The nearest block whose centre is on the stall's floor (a corner's nearest block can fall just outside it)
        int[] best = null;
        double bestDistance = Double.MAX_VALUE;
        for (int x = (int) Math.floor(px) - 1; x <= (int) Math.floor(px) + 1; x++)
        {
            for (int z = (int) Math.floor(pz) - 1; z <= (int) Math.floor(pz) + 1; z++)
            {
                final double dx = x + 0.5 - cx;
                final double dz = z + 0.5 - cz;
                if (Math.max(Math.abs(dx * ux + dz * uz), Math.abs(dz * ux - dx * uz)) > half + 1e-9)
                {
                    continue;
                }
                final double d = Math.hypot(x + 0.5 - px, z + 0.5 - pz);
                if (d < bestDistance - 1e-9)
                {
                    bestDistance = d;
                    best = new int[] {x, z};
                }
            }
        }
        return best != null ? best : new int[] {(int) Math.floor(px), (int) Math.floor(pz)};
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
            if (!clearOfFountain(x, z, 0))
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
        // The two inner beds a degree further out than before, or their benches entered the fountain's square
        final double[] angles = {v[4] + 7, v[4] + 15, v[5] - 15, v[5] - 7};
        for (int i = 0; i < angles.length; i++)
        {
            final double ang = Math.toRadians(angles[i]);
            final int cx = (int) Math.floor(v[0] + Math.cos(ang) * r);
            final int cz = (int) Math.floor(v[1] + Math.sin(ang) * r);
            if (!clearOfFountain(cx, cz, 4.5))
            {
                continue;
            }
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
     * Where a point lies along the crescent's outer edge, laid out as the old row of stalls was: lot k of {@link #UNIT}
     * blocks, {@code along} blocks into its five, {@code depth} blocks in from the rim.
     */
    private static int[] at(final double[] v, final double mid, final int k, final double along, final double depth)
    {
        final double ang = Math.toRadians(v[4]) + (k * UNIT + FIRST + along) / mid;
        final double d = v[3] - depth;
        return new int[] {(int) Math.floor(v[0] + Math.cos(ang) * d), (int) Math.floor(v[1] + Math.sin(ang) * d)};
    }

    /**
     * Animals and a donkey of the crescent, all clear of the fountain's square: parrots, hens pecking, two cats, a donkey
     * with its hay.
     */
    private static void life(final Site site, final double[] v, final double mid)
    {
        final Canvas c = site.canvas();
        int[] p = at(v, mid, 2, 0.5, 0.5);
        site.animal(p[0], site.ground(p[0], p[1]) + 1, p[1], "minecraft:parrot", "perroquet-0");
        p = at(v, mid, 16, 0.5, 0.5);
        site.animal(p[0], site.ground(p[0], p[1]) + 1, p[1], "minecraft:parrot", "perroquet-1");
        for (int i = 0; i < 3; i++)
        {
            p = at(v, mid, 3, 1 + i * 1.5, 5.8);
            site.animal(p[0], site.ground(p[0], p[1]) + 1, p[1], "minecraft:chicken", "poule-" + i);
        }
        p = at(v, mid, 1, 2.5, 2.5);
        site.animal(p[0], site.ground(p[0], p[1]) + 1, p[1], "minecraft:cat", "chat-0");
        p = at(v, mid, 17, 0.5, 2.5);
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
            if (!clearOfFountain(x, z, 0))
            {
                continue;
            }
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
