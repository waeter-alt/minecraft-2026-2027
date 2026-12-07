package fr.kodistan.interregne.cite.palais;

import com.google.gson.JsonElement;
import fr.kodistan.interregne.cite.CitePlan;
import fr.kodistan.interregne.cite.CitePlan.Element;
import fr.kodistan.interregne.cite.CitePlan.Geo;
import fr.kodistan.interregne.cite.CitePlan.Shape;
import fr.kodistan.interregne.cite.build.Brush;
import fr.kodistan.interregne.cite.build.CiteStructure;
import fr.kodistan.interregne.cite.build.Palettes;
import fr.kodistan.interregne.cite.build.Site;
import fr.kodistan.interregne.cite.decor.MaskedCanvas;
import net.minecraft.core.Direction;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;

import java.util.ArrayList;
import java.util.List;
import java.util.Random;

/**
 * The gardens of the palace platform (plan-palais.json, structure "jardin_palais", one {@code "style"} per element):
 * <ul>
 *   <li>{@code avenue}: the processional way from the palace gate to the high basin;</li>
 *   <li>{@code parterres}: formal embroidery beds in front of the palace, fountains and clipped cones;</li>
 *   <li>{@code labyrinthe}: a hedge maze with a gazebo at its heart;</li>
 *   <li>{@code verger}: cherry and apple orchard, meadow, pond with its bridge;</li>
 *   <li>{@code belvedere}: a paved lookout over the city, a gazebo, flower beds, benches facing the view;</li>
 *   <li>{@code secret}: the rose garden behind the palace, a ring of pergolas round a sundial;</li>
 *   <li>{@code terrasse}: the terrace at the head of the stair.</li>
 * </ul>
 * Drawn column by column in plan coordinates (for symmetry) but only on the platform and never on the canal or the basin; the
 * platform's edge gets a balustrade. Nothing stands on a cell the logical plan keeps for walking (the arms of the stair).
 */
final class Jardins implements CiteStructure
{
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

    /** What every style needs to know about where it draws. */
    private static final class Ctx
    {
        final Site site;
        final Pen p;
        final CitePlan plan;
        final Shape platform;
        /** How close the platform comes to the enclosure (read in the plan): its rim this close to a wall stands against it. */
        final double rampartMargin;
        final int g;
        final long seed;
        final int w;
        final int d;
        /** Cells drawable per formal bed (side, column, row): a bed cut by the canal or the rim is not drawn as a bed. */
        final java.util.Map<Integer, Integer> beds = new java.util.HashMap<>();
        /** Other plots that this one leaves alone (the ground cover goes round the palace, the stair and the other gardens). */
        final List<Shape> holes = new ArrayList<>();

        Ctx(final Site site, final Pen p, final CitePlan plan, final Shape platform)
        {
            this.site = site;
            this.p = p;
            this.plan = plan;
            this.platform = platform;
            this.rampartMargin = rampartMargin(plan, platform);
            this.g = site.y();
            this.seed = site.seed();
            this.w = site.width();
            this.d = site.depth();
        }

        int px(final int lx, final int lz)
        {
            return site.planX(lx, lz);
        }

        int pz(final int lx, final int lz)
        {
            return site.planZ(lx, lz);
        }

        boolean ok(final int lx, final int lz)
        {
            if (lx < 0 || lz < 0 || lx >= w || lz >= d || !site.inside(lx, lz))
            {
                return false;
            }
            if (!platform.containsBlock(px(lx, lz), pz(lx, lz)) || Canaux.occupied(plan, px(lx, lz), pz(lx, lz)))
            {
                return false;
            }
            for (final Shape h : holes)
            {
                if (h.containsBlock(px(lx, lz), pz(lx, lz)))
                {
                    return false;
                }
            }
            return true;
        }

        /** On the platform's rim: a neighbour is off the platform. */
        boolean rim(final int lx, final int lz)
        {
            final int x = px(lx, lz);
            final int z = pz(lx, lz);
            return !platform.containsBlock(x + 1, z) || !platform.containsBlock(x - 1, z) || !platform.containsBlock(x, z + 1) || !platform.containsBlock(x, z - 1);
        }

        /** Whether nothing may stand on a local column: a walking cell of the logical plan (the arms of the stair). */
        boolean kept(final int lx, final int lz)
        {
            return MaskedCanvas.reserved(site, lx, lz);
        }

        /** Whether the square of radius r round a local column is all drawable, off the rim and off the walking cells. */
        boolean room(final int lx, final int lz, final int r)
        {
            for (int dx = -r; dx <= r; dx++)
            {
                for (int dz = -r; dz <= r; dz++)
                {
                    if (!ok(lx + dx, lz + dz) || rim(lx + dx, lz + dz) || kept(lx + dx, lz + dz))
                    {
                        return false;
                    }
                }
            }
            return true;
        }

        double noise(final int lx, final int y, final int lz)
        {
            return Brush.noise(seed, px(lx, lz), y, pz(lx, lz));
        }
    }

    @Override
    public void build(final Site site)
    {
        final CitePlan plan = site.plan();
        final Element me = site.element();
        final Element platform = plan == null ? null : plan.element("plateforme_du_palais");
        if (plan == null || me == null || platform == null)
        {
            return;
        }
        final JsonElement style = me.data().get("style");
        // The arms of the stair cross the platform: nothing of the gardens stands on them (conception B1 §2.4)
        final Ctx x = new Ctx(site, new Pen(MaskedCanvas.of(site, site.y())), plan, platform.shape());
        final String s = style == null ? "parterres" : style.getAsString();
        if (s.equals("sol"))
        {
            for (final Element other : plan.elements)
            {
                if (other != me && (other.kind().equals("batiment") || other.kind().equals("escalier") || "jardin_palais".equals(other.data().has("structure") ? other.data().get("structure").getAsString() : null)))
                {
                    x.holes.add(other.shape());
                }
            }
        }
        if (s.equals("parterres"))
        {
            for (int lz = 0; lz < x.d; lz++)
            {
                for (int lx = 0; lx < x.w; lx++)
                {
                    if (x.ok(lx, lz) && !x.rim(lx, lz))
                    {
                        x.beds.merge(bedKey(x, lx, lz), 1, Integer::sum);
                    }
                }
            }
        }
        for (int lz = 0; lz < x.d; lz++)
        {
            for (int lx = 0; lx < x.w; lx++)
            {
                if (!x.ok(lx, lz))
                {
                    continue;
                }
                if (x.rim(lx, lz))
                {
                    if (againstRampart(x, x.px(lx, lz), x.pz(lx, lz)))
                    {
                        // Against the north rampart a balustrade would only be a second wall
                        x.p.set(lx, x.g, lz, Blocks.GRASS_BLOCK.defaultBlockState());
                        Decor.hedge(x.p, lx, x.g, lz, 2);
                        continue;
                    }
                    parapet(x, lx, lz);
                    continue;
                }
                switch (s)
                {
                    case "avenue" -> avenue(x, lx, lz);
                    case "parterres" -> parterres(x, lx, lz);
                    case "terrasse" -> terrasse(x, lx, lz);
                    case "belvedere" -> belvedere(x, lx, lz);
                    case "secret" -> secret(x, lx, lz);
                    case "verger" -> verger(x, lx, lz);
                    case "labyrinthe" -> x.p.set(lx, x.g, lz, Blocks.GRASS_BLOCK.defaultBlockState());
                    case "sol" -> sol(x, lx, lz);
                    default -> throw new IllegalStateException("Unknown garden style " + s);
                }
            }
        }
        switch (s)
        {
            case "avenue" -> avenueFeatures(x);
            case "parterres" -> parterreFeatures(x);
            case "terrasse" -> terrasseFeatures(x);
            case "belvedere" -> belvedereFeatures(x);
            case "secret" -> secretFeatures(x);
            case "verger" -> vergerFeatures(x);
            case "labyrinthe" -> labyrinthe(x);
            case "sol" -> solFeatures(x);
            default -> throw new IllegalStateException("Unknown garden style " + s);
        }
        x.p.finishRails();
    }

    // ───────────────────────────────────────────────── common

    /** The platform's rim: a coping, a balustrade, a lantern now and then. */
    private static void parapet(final Ctx x, final int lx, final int lz)
    {
        x.p.set(lx, x.g, lz, Pen.QUARTZ.get());
        x.p.set(lx, x.g + 1, lz, Pen.QUARTZ_B.slab(false));
        x.p.rail(lx, x.g + 2, lz);
        if ((x.px(lx, lz) + x.pz(lx, lz)) % 9 == 0)
        {
            x.p.lamp(lx, x.g + 3, lz);
        }
    }

    private static final Block[][] FLOWER_PAIRS = {{Blocks.RED_TULIP, Blocks.WHITE_TULIP}, {Blocks.ALLIUM, Blocks.PINK_TULIP}, {Blocks.CORNFLOWER, Blocks.OXEYE_DAISY},
      {Blocks.ORANGE_TULIP, Blocks.DANDELION}, {Blocks.POPPY, Blocks.AZURE_BLUET}};

    private static void flower(final Ctx x, final int lx, final int lz, final Block flower)
    {
        x.p.set(lx, x.g, lz, Blocks.GRASS_BLOCK.defaultBlockState());
        x.p.set(lx, x.g + 1, lz, flower.defaultBlockState());
    }

    private static void path(final Ctx x, final int lx, final int lz)
    {
        x.p.set(lx, x.g, lz, x.noise(lx, 0, lz) < 0.15 ? Pen.PAVE_B.get() : Pen.PAVE_A.get());
    }

    // ───────────────────────────────────────────────── ground cover

    /** The rest of the platform: a paved walk round the palace, lawn with wild flowers elsewhere, a few flowering shrubs. */
    private static void sol(final Ctx x, final int lx, final int lz)
    {
        final int px = x.px(lx, lz);
        final int pz = x.pz(lx, lz);
        final boolean walk = px >= -56 && px <= 55 && pz >= -256 && pz <= -186;
        final int t = backBand(x.plan, px, pz);
        if (t >= 6 && t <= 8)
        {
            path(x, lx, lz);
            return;
        }
        if (walk)
        {
            x.p.set(lx, x.g, lz, (px + pz) % 7 == 0 ? Pen.QUARTZ.get() : Pen.PAVE_PLACE.get());
            return;
        }
        massif(x, lx, lz);
    }

    /** Depth of the rear promenade, from the axis of the north rampart to where the gardens stop at the centre of the platform. */
    private static final int BAND = 20;
    /** Rows of the promenade, counted from the rampart axis: the hedge against the wall, and the furthest a lamp or bench may come. */
    private static final int HEDGE_FROM = 8;
    private static final int HEDGE_TO   = 9;
    private static final int FURNITURE  = 10;
    /** The northernmost z tried for the gazebo at the back of the gardens, at the foot of the north bastion. */
    static final int GAZEBO_NORTH = -286;

    /**
     * How far inside the strip between the gardens and the north rampart a plan column lies, counted from the garden side (1 there,
     * BAND on the rampart axis), 0 when it is not in that strip. The strip follows the axis of the two walls that meet at the north
     * point of the enclosure (plan.hexagon), so it moves with them; the gardens and the platform, which stay where they are, cut it
     * where the wall comes close (toward the corner towers only the hedge is left).
     */
    private static int backBand(final CitePlan plan, final int px, final int pz)
    {
        final double wall = northWallZ(plan, px + 0.5);
        if (Double.isNaN(wall))
        {
            return 0;
        }
        final int a = (int) Math.floor(pz - wall);
        return a >= 0 && a < BAND ? BAND - a : 0;
    }

    /** The z of the axis of the north rampart above a plan x: the wall from the north point to the next corner on that side, NaN beyond. */
    private static double northWallZ(final CitePlan plan, final double px)
    {
        final double[][] h = plan.hexagon;
        int n = 0;
        for (int i = 1; i < h.length; i++)
        {
            if (h[i][1] < h[n][1])
            {
                n = i;
            }
        }
        final double[] top = h[n];
        for (final double[] next : new double[][] {h[(n + 1) % h.length], h[(n + h.length - 1) % h.length]})
        {
            final double dx = next[0] - top[0];
            if (dx != 0 && (px - top[0]) / dx >= 0 && (px - top[0]) / dx <= 1)
            {
                return top[1] + (next[1] - top[1]) * (px - top[0]) / dx;
            }
        }
        return Double.NaN;
    }

    private static double toEnclosure(final CitePlan plan, final double px, final double pz)
    {
        double best = Double.MAX_VALUE;
        for (int i = 0; i < plan.hexagon.length; i++)
        {
            best = Math.min(best, Geo.distToSegment(px, pz, plan.hexagon[i], plan.hexagon[(i + 1) % plan.hexagon.length]));
        }
        return best;
    }

    /** The narrowest gap the platform leaves to the wall axis, from its outline in the plan. */
    private static double rampartMargin(final CitePlan plan, final Shape platform)
    {
        final double[] b = platform.bounds();
        final double[][] corners = platform.poly() != null ? platform.poly() : new double[][] {{b[0], b[1]}, {b[2], b[1]}, {b[2], b[3]}, {b[0], b[3]}};
        double best = Double.MAX_VALUE;
        for (final double[] c : corners)
        {
            best = Math.min(best, toEnclosure(plan, c[0], c[1]));
        }
        return best;
    }

    /** A rim column of the platform that stands against the enclosure, where a balustrade would only be a second wall. */
    private static boolean againstRampart(final Ctx x, final int px, final int pz)
    {
        return toEnclosure(x.plan, px + 0.5, pz + 0.5) <= x.rampartMargin + 2.5;
    }

    private static void rearPromenade(final Ctx x)
    {
        for (int lz = 0; lz < x.d; lz++)
        {
            for (int lx = 0; lx < x.w; lx++)
            {
                final int px = x.px(lx, lz);
                final int pz = x.pz(lx, lz);
                final int t = backBand(x.plan, px, pz);
                if (t == 0 || !x.ok(lx, lz) || x.rim(lx, lz) || Math.abs(px) <= 6)
                {
                    continue;
                }
                final int fromWall = BAND - t;
                if (fromWall >= HEDGE_FROM && fromWall <= HEDGE_TO)
                {
                    x.p.set(lx, x.g, lz, Blocks.GRASS_BLOCK.defaultBlockState());
                    Decor.hedge(x.p, lx, x.g, lz, 1 + (px / 5 & 1));
                }
                else if (fromWall <= FURNITURE)
                {
                    continue;
                }
                else if (t == 5 && Math.floorMod(px, 9) == 0)
                {
                    x.p.set(lx, x.g + 1, lz, Pen.LAMPE.get());
                }
                else if (t == 9 && Math.floorMod(px, 17) == 0)
                {
                    Decor.bench(x.p, lx, x.g, lz, Direction.SOUTH);
                }
                else if (t == 9 && Math.floorMod(px + 8, 17) == 0 && x.room(lx, lz, 1))
                {
                    Decor.planted(x.p, x.seed, lx, x.g, lz, px % 2 == 0 ? Decor.Tree.CERISIER : Decor.Tree.AZALEE);
                }
            }
        }
        // The gazebo at the back of the gardens, on the axis, as far north as it has room. Its old spot, z -286, is inside the ring of
        // the north bastion and where the point of the platform is too narrow: it was always left out without a word.
        final int gx = -x.site.planX(0, 0);
        for (int pz = GAZEBO_NORTH; pz <= GAZEBO_NORTH + 10; pz++)
        {
            final int gz = pz - x.site.planZ(0, 0);
            if (x.room(gx, gz, 5))
            {
                Decor.gazebo(x.p, x.seed, gx, gz, x.g);
                break;
            }
        }
    }

    private static void solFeatures(final Ctx x)
    {
        rearPromenade(x);
        for (int lz = 2; lz < x.d - 2; lz += 3)
        {
            for (int lx = 2; lx < x.w - 2; lx += 3)
            {
                final int px = x.px(lx, lz);
                final int pz = x.pz(lx, lz);
                if (px >= -56 && px <= 55 && pz >= -256 && pz <= -186)
                {
                    continue;
                }
                final double n = x.noise(lx, 15, lz);
                if (n < 0.05 && x.room(lx, lz, 2) && x.p.c.get(lx, x.g, lz).getBlock() == Blocks.GRASS_BLOCK)
                {
                    Decor.tree(x.p, x.seed, lx, x.g, lz, n < 0.025 ? Decor.Tree.CERISIER : Decor.Tree.AZALEE);
                }
                else if (n > 0.9 && x.ok(lx, lz) && !x.rim(lx, lz))
                {
                    Decor.hedge(x.p, lx, x.g, lz, 1);
                }
            }
        }
        groves(x, true);
    }

    // ───────────────────────────────────────────────── organic massifs

    /** Smooth value noise in [0, 1) over plan coordinates, one lattice cell every {@code cell} blocks. */
    private static double blob(final Ctx x, final int px, final int pz, final double cell, final int salt)
    {
        final double fx = px / cell;
        final double fz = pz / cell;
        final int i = (int) Math.floor(fx);
        final int j = (int) Math.floor(fz);
        final double u = Geo.smooth(fx - i);
        final double v = Geo.smooth(fz - j);
        final double a = Brush.noise(x.seed + salt, i, 0, j);
        final double b = Brush.noise(x.seed + salt, i + 1, 0, j);
        final double c = Brush.noise(x.seed + salt, i, 0, j + 1);
        final double d = Brush.noise(x.seed + salt, i + 1, 0, j + 1);
        final double top = a + (b - a) * u;
        final double bottom = c + (d - c) * u;
        return top + (bottom - top) * v;
    }

    private static final Block[][] FAMILIES = {{Blocks.POPPY, Blocks.RED_TULIP, Blocks.ORANGE_TULIP}, {Blocks.CORNFLOWER, Blocks.ALLIUM, Blocks.AZURE_BLUET},
      {Blocks.PINK_TULIP, Blocks.WHITE_TULIP, Blocks.AZURE_BLUET}, {Blocks.DANDELION, Blocks.ORANGE_TULIP, Blocks.OXEYE_DAISY}};
    private static final Block[] TALL = {Blocks.ROSE_BUSH, Blocks.PEONY, Blocks.LILAC};

    /**
     * Lawn that was neither a formal bed nor a walk: islands of flowers in rounded blobs, rising from a low edge to a core of
     * tall roses and peonies and flowering shrubs, each island in its own colours, and gravel walks that wind between them
     * along the contour of a slow noise, so that nothing here lines up with the strict beds beside it.
     */
    private static void massif(final Ctx x, final int lx, final int lz)
    {
        final int px = x.px(lx, lz);
        final int pz = x.pz(lx, lz);
        final double f = blob(x, px, pz, 10, 41);
        final double ribbon = Math.abs(blob(x, px + 40, pz, 17, 43) - 0.5);
        x.p.set(lx, x.g, lz, Blocks.GRASS_BLOCK.defaultBlockState());
        if (f > 0.56)
        {
            final double t = (f - 0.56) / 0.44;
            final Block[] family = FAMILIES[(int) (Brush.noise(x.seed + 7, Math.floorDiv(px, 12), 0, Math.floorDiv(pz, 12)) * FAMILIES.length)];
            final double n = x.noise(lx, 3, lz);
            if (t > 0.62)
            {
                x.p.set(lx, x.g, lz, Blocks.MOSS_BLOCK.defaultBlockState());
                if (n < 0.34)
                {
                    Decor.tall(x.p, lx, x.g, lz, TALL[(int) (blob(x, px, pz, 5, 47) * TALL.length) % TALL.length]);
                }
                else if (n < 0.5)
                {
                    x.p.set(lx, x.g + 1, lz, (n < 0.42 ? Blocks.FLOWERING_AZALEA : Blocks.AZALEA).defaultBlockState());
                }
                else
                {
                    x.p.set(lx, x.g + 1, lz, family[(int) (n * 7) % family.length].defaultBlockState());
                }
            }
            else if (t > 0.22)
            {
                if (n < 0.82)
                {
                    x.p.set(lx, x.g + 1, lz, family[(int) (n * 11) % family.length].defaultBlockState());
                }
            }
            else if (n < 0.45)
            {
                x.p.set(lx, x.g + 1, lz, n < 0.3 ? Brush.flower(x.seed, px, 13, pz) : Blocks.SHORT_GRASS.defaultBlockState());
            }
        }
        else if (ribbon < 0.028)
        {
            path(x, lx, lz);
        }
        else
        {
            final double n = x.noise(lx, 14, lz);
            if (n < 0.07)
            {
                x.p.set(lx, x.g + 1, lz, Brush.flower(x.seed, px, 14, pz));
            }
            else if (n < 0.13)
            {
                x.p.set(lx, x.g + 1, lz, Blocks.SHORT_GRASS.defaultBlockState());
            }
        }
    }

    /** Whether a column is bare lawn or low planting: a grass (or moss) block with at most a small plant above. */
    private static boolean lawn(final Ctx x, final int lx, final int lz)
    {
        if (!x.ok(lx, lz) || x.rim(lx, lz))
        {
            return false;
        }
        final Block ground = x.p.c.get(lx, x.g, lz).getBlock();
        final Block above = x.p.c.get(lx, x.g + 1, lz).getBlock();
        return (ground == Blocks.GRASS_BLOCK || ground == Blocks.MOSS_BLOCK) && (above == Blocks.AIR || above instanceof net.minecraft.world.level.block.FlowerBlock
                                                                                   || above == Blocks.SHORT_GRASS);
    }

    /**
     * Small groves of flowering trees where the lawn is wide enough: a loose group in each patch of a slow noise, never on a
     * bed, a walk or the palace's own paving.
     */
    private static void groves(final Ctx x, final boolean skipPalaceWalk)
    {
        for (int lz = 3; lz < x.d - 3; lz += 4)
        {
            for (int lx = 3; lx < x.w - 3; lx += 4)
            {
                final int px = x.px(lx, lz);
                final int pz = x.pz(lx, lz);
                if (skipPalaceWalk && px >= -56 && px <= 55 && pz >= -256 && pz <= -186)
                {
                    continue;
                }
                if (blob(x, px, pz, 22, 53) < 0.68 || x.noise(lx, 19, lz) > 0.34)
                {
                    continue;
                }
                boolean wide = true;
                for (int dx = -2; dx <= 2 && wide; dx++)
                {
                    for (int dz = -2; dz <= 2 && wide; dz++)
                    {
                        wide = lawn(x, lx + dx, lz + dz);
                    }
                }
                if (!wide)
                {
                    continue;
                }
                for (int dx = -2; dx <= 2; dx++)
                {
                    for (int dz = -2; dz <= 2; dz++)
                    {
                        x.p.air(lx + dx, x.g + 1, lz + dz, lx + dx, x.g + 1, lz + dz);
                    }
                }
                Decor.tree(x.p, x.seed, lx, x.g, lz, x.noise(lx, 23, lz) < 0.6 ? Decor.Tree.CERISIER : Decor.Tree.POMMIER);
            }
        }
    }

    // ───────────────────────────────────────────────── avenue

    /** x 0…19, z 0…35 (the palace's gate at z = 0, the basin at z = 36): a paved centre lane, side lanes, hedges. */
    private static void avenue(final Ctx x, final int lx, final int lz)
    {
        final int a = Math.min(lx, x.w - 1 - lx);
        if (a <= 1)
        {
            x.p.set(lx, x.g, lz, Blocks.GRASS_BLOCK.defaultBlockState());
            Decor.hedge(x.p, lx, x.g, lz, a == 0 ? 2 : 1);
        }
        else if (a >= 6)
        {
            x.p.set(lx, x.g, lz, a == 6 || ((lz / 2 + lx) & 1) == 0 ? Pen.QUARTZ.get() : Pen.PAVE_PLACE.get());
        }
        else
        {
            path(x, lx, lz);
        }
    }

    private static void avenueFeatures(final Ctx x)
    {
        // Lamps on either side of the lane, statues of the Empire's guard on pedestals, orange trees in planters
        for (int lz = 2; lz < x.d - 1; lz += 6)
        {
            if (x.ok(4, lz) && !x.kept(4, lz) && !x.kept(x.w - 5, lz))
            {
                x.p.set(4, x.g + 1, lz, Pen.LAMPE.get());
                x.p.set(x.w - 5, x.g + 1, lz, Pen.LAMPE.get());
            }
        }
        for (int lz = 5; lz < x.d - 4; lz += 12)
        {
            for (final int lx : new int[] {3, x.w - 4})
            {
                if (x.room(lx, lz, 1))
                {
                    x.p.set(lx, x.g + 1, lz, Pen.QUARTZ.get());
                    x.p.set(lx, x.g + 2, lz, Pen.QUARTZ.get());
                    x.p.set(lx, x.g + 3, lz, Pen.MANNEQUIN.facing(lx < 10 ? Direction.EAST : Direction.WEST));
                }
            }
        }
        for (final int lz : new int[] {11, 23, 33})
        {
            for (final int lx : new int[] {2, x.w - 3})
            {
                if (x.room(lx, lz, 2))
                {
                    Decor.planted(x.p, x.seed, lx, x.g, lz, Decor.Tree.ORANGER);
                }
            }
        }
        // A pair of banners on gilded poles at the gate end
        for (final int lx : new int[] {6, x.w - 7})
        {
            if (x.ok(lx, 1) && !x.kept(lx, 1) && !x.kept(lx, 2))
            {
                x.p.box(lx, x.g + 1, 1, lx, x.g + 6, 1, Pen.LOG);
                x.p.set(lx, x.g + 7, 1, Pen.GOLD.get());
                x.p.set(lx, x.g + 5, 2, Pen.BANNIERE.facing(Direction.SOUTH));
            }
        }
        Vie.animal(x.site, x.w / 2, x.g + 1, 20, "minecraft:cat", "chat-de-l-avenue");
    }

    // ───────────────────────────────────────────────── parterres

    private static int bedKey(final Ctx x, final int lx, final int lz)
    {
        final int u = ax(x.px(lx, lz)) - 10;
        final int v = x.pz(lx, lz) + 190;
        return ((x.px(lx, lz) < 0 ? 0 : 1) * 64 + u / 23) * 64 + v / 23;
    }

    private static boolean fullBed(final Ctx x, final int lx, final int lz)
    {
        return x.beds.getOrDefault(bedKey(x, lx, lz), 0) >= 400;
    }

    private static int ax(final int px)
    {
        return px < 0 ? -px - 1 : px;
    }

    /** Beds of 20 × 20 between three-wide gravel walks, each in concentric rings: hedge, walk, flowers, hedge, flowers, walk, flowers. */
    private static void parterres(final Ctx x, final int lx, final int lz)
    {
        final int u = ax(x.px(lx, lz)) - 10;
        final int v = x.pz(lx, lz) + 190;
        final int uu = Math.floorMod(u, 23);
        final int vv = Math.floorMod(v, 23);
        if (uu < 3 || vv < 3)
        {
            path(x, lx, lz);
            return;
        }
        final int bx = u / 23;
        final int by = v / 23;
        if (!fullBed(x, lx, lz))
        {
            // A bed cut by the canal: not a formal bed but a natural border of massifs and winding paths
            massif(x, lx, lz);
            return;
        }
        final Block[] pair = FLOWER_PAIRS[Math.floorMod(bx * 3 + by * 2 + (x.px(lx, lz) < 0 ? 0 : 1), FLOWER_PAIRS.length)];
        final double p = uu - 3 - 9.5;
        final double q = vv - 3 - 9.5;
        final int k = (int) Math.max(Math.abs(p), Math.abs(q));
        switch (k)
        {
            case 9 -> {
                x.p.set(lx, x.g, lz, Blocks.GRASS_BLOCK.defaultBlockState());
                Decor.hedge(x.p, lx, x.g, lz, 1);
            }
            case 8, 2 -> path(x, lx, lz);
            case 7, 6 -> flower(x, lx, lz, x.noise(lx, 1, lz) < 0.8 ? pair[0] : Blocks.AIR);
            case 5 -> {
                x.p.set(lx, x.g, lz, Blocks.GRASS_BLOCK.defaultBlockState());
                Decor.hedge(x.p, lx, x.g, lz, 1);
            }
            case 4, 3 -> flower(x, lx, lz, x.noise(lx, 2, lz) < 0.8 ? pair[1] : Blocks.AIR);
            default -> flower(x, lx, lz, Blocks.DANDELION);
        }
    }

    private static void parterreFeatures(final Ctx x)
    {
        groves(x, false);
        for (int lz = 0; lz < x.d; lz++)
        {
            for (int lx = 0; lx < x.w; lx++)
            {
                if (!x.ok(lx, lz))
                {
                    continue;
                }
                final int u = ax(x.px(lx, lz)) - 10;
                final int v = x.pz(lx, lz) + 190;
                final int uu = Math.floorMod(u, 23);
                final int vv = Math.floorMod(v, 23);
                if (uu == 12 && vv == 12 && fullBed(x, lx, lz))
                {
                    // Bed centre: a basin on every other bed, a clipped cone on the others
                    if (((u / 23) + (v / 23)) % 2 == 0)
                    {
                        Decor.basin(x.p, lx, lz, x.g, 2, true);
                    }
                    else
                    {
                        x.p.set(lx, x.g, lz, Pen.QUARTZ.get());
                        Decor.topiary(x.p, lx, x.g + 1, lz);
                    }
                }
                else if (uu == 1 && vv == 1)
                {
                    x.p.set(lx, x.g + 1, lz, Pen.LAMPE.get());
                }
                else if (uu == 1 && vv == 12 && (u / 23 + v / 23) % 2 == 1)
                {
                    Decor.bench(x.p, lx, x.g, lz, Direction.EAST);
                }
            }
        }
    }

    // ───────────────────────────────────────────────── terrace of the stair

    private static void terrasse(final Ctx x, final int lx, final int lz)
    {
        final boolean line = x.px(lx, lz) % 5 == 0 || x.pz(lx, lz) % 5 == 0;
        x.p.set(lx, x.g, lz, line ? Pen.QUARTZ.get() : Pen.PAVE_PLACE.get());
    }

    private static void terrasseFeatures(final Ctx x)
    {
        for (int lz = 0; lz < x.d; lz++)
        {
            for (int lx = 0; lx < x.w; lx++)
            {
                if (!x.ok(lx, lz) || x.rim(lx, lz))
                {
                    continue;
                }
                final int px = x.px(lx, lz);
                final int pz = x.pz(lx, lz);
                if (pz == -137 && (px == -30 || px == 29 || px == -22 || px == 21))
                {
                    Decor.bench(x.p, lx, x.g, lz, Direction.SOUTH);
                }
                if (pz == -135 && (px == -34 || px == 33))
                {
                    x.p.set(lx, x.g + 1, lz, Pen.QUARTZ.get());
                    x.p.set(lx, x.g + 2, lz, Pen.POT.get());
                }
                if (pz == -134 && (px == -16 || px == 15))
                {
                    x.p.box(lx, x.g + 1, lz, lx, x.g + 4, lz, Pen.STONE);
                    x.p.set(lx, x.g + 5, lz, Pen.TRIM.get());
                    x.p.set(lx, x.g + 6, lz, Pen.LAMPE.get());
                }
            }
        }
    }

    // ───────────────────────────────────────────────── belvedere

    private static void belvedere(final Ctx x, final int lx, final int lz)
    {
        final int px = x.px(lx, lz);
        final int pz = x.pz(lx, lz);
        x.p.set(lx, x.g, lz, ((px / 3 + pz / 3) & 1) == 0 ? Pen.QUARTZ.get() : Pen.PAVE_PLACE.get());
    }

    private static void belvedereFeatures(final Ctx x)
    {
        // A gazebo near the centre of the terrace, flower beds on its sides, benches facing the edge, lamps
        int cx = 0;
        int cz = 0;
        int n = 0;
        for (int lz = 0; lz < x.d; lz++)
        {
            for (int lx = 0; lx < x.w; lx++)
            {
                if (x.ok(lx, lz))
                {
                    cx += lx;
                    cz += lz;
                    n++;
                }
            }
        }
        if (n == 0)
        {
            return;
        }
        cx /= n;
        cz /= n;
        if (x.room(cx, cz, 5))
        {
            Decor.gazebo(x.p, x.seed, cx, cz, x.g);
        }
        final Random r = new Random(x.seed);
        for (int i = 0; i < 40; i++)
        {
            final int lx = r.nextInt(x.w);
            final int lz = r.nextInt(x.d);
            if (Math.hypot(lx - cx, lz - cz) < 8 || !x.room(lx, lz, 2))
            {
                continue;
            }
            switch (i % 4)
            {
                case 0 -> x.p.set(lx, x.g + 1, lz, Pen.LAMPE.get());
                case 1 -> {
                    x.p.set(lx, x.g + 1, lz, Pen.QUARTZ.get());
                    x.p.set(lx, x.g + 2, lz, Pen.QUARTZ.get());
                    x.p.set(lx, x.g + 3, lz, i % 8 == 1 ? Pen.MANNEQUIN.facing(Direction.SOUTH) : Pen.GEMME.get());
                }
                case 2 -> bed(x, lx, lz);
                default -> Decor.planted(x.p, x.seed, lx, x.g, lz, i % 8 == 3 ? Decor.Tree.CERISIER : Decor.Tree.AZALEE);
            }
        }
    }

    /** A small hedged flower bed, 3 × 3. */
    private static void bed(final Ctx x, final int cx, final int cz)
    {
        final Block[] pair = FLOWER_PAIRS[(int) (x.noise(cx, 4, cz) * FLOWER_PAIRS.length)];
        for (int dx = -1; dx <= 1; dx++)
        {
            for (int dz = -1; dz <= 1; dz++)
            {
                x.p.set(cx + dx, x.g, cz + dz, Blocks.GRASS_BLOCK.defaultBlockState());
                if (dx == 0 && dz == 0)
                {
                    x.p.set(cx, x.g + 1, cz, pair[0].defaultBlockState());
                }
                else
                {
                    x.p.set(cx + dx, x.g + 1, cz + dz, Math.abs(dx) + Math.abs(dz) == 1 ? pair[1].defaultBlockState() : Palettes.HAIE.get());
                }
            }
        }
    }

    // ───────────────────────────────────────────────── secret garden

    private static void secret(final Ctx x, final int lx, final int lz)
    {
        final int px = x.px(lx, lz);
        final int pz = x.pz(lx, lz);
        final double dx = px + 0.5;
        final double dz = pz + 0.5 + 261;
        final double d = Math.hypot(dx, dz);
        x.p.set(lx, x.g, lz, Blocks.GRASS_BLOCK.defaultBlockState());
        if (d > 13)
        {
            if (x.noise(lx, 5, lz) < 0.12)
            {
                x.p.set(lx, x.g + 1, lz, Brush.flower(x.seed, px, 5, pz));
            }
            return;
        }
        if (Math.abs(dx) < 1.5 || Math.abs(dz) < 1.5)
        {
            path(x, lx, lz);
            return;
        }
        // Inside the rose circle: rings of roses, peonies and lilacs, a hedge at the rim, a walk round the sundial
        final int ring = (int) d;
        if (ring >= 12)
        {
            Decor.hedge(x.p, lx, x.g, lz, 1);
        }
        else if (ring >= 10)
        {
            Decor.tall(x.p, lx, x.g, lz, ring == 11 ? Blocks.ROSE_BUSH : Blocks.PEONY);
        }
        else if (ring == 9)
        {
            path(x, lx, lz);
        }
        else if (ring >= 6)
        {
            Decor.tall(x.p, lx, x.g, lz, ring % 2 == 0 ? Blocks.LILAC : Blocks.ROSE_BUSH);
        }
        else if (ring >= 4)
        {
            x.p.set(lx, x.g + 1, lz, Brush.flower(x.seed, px, 6, pz));
        }
        else
        {
            path(x, lx, lz);
        }
    }

    private static void secretFeatures(final Ctx x)
    {
        // The sundial: a quartz stepped base, a gilded gnomon; four benches; pergolas along the cross walks
        for (int lz = 0; lz < x.d; lz++)
        {
            for (int lx = 0; lx < x.w; lx++)
            {
                final int px = x.px(lx, lz);
                final int pz = x.pz(lx, lz);
                if (px == 0 && pz == -261 && x.room(lx, lz, 3))
                {
                    for (int dx = -2; dx <= 2; dx++)
                    {
                        for (int dz = -2; dz <= 2; dz++)
                        {
                            x.p.set(lx + dx, x.g, lz + dz, Pen.QUARTZ.get());
                            if (Math.max(Math.abs(dx), Math.abs(dz)) <= 1)
                            {
                                x.p.set(lx + dx, x.g + 1, lz + dz, Pen.QUARTZ.get());
                            }
                        }
                    }
                    x.p.box(lx, x.g + 2, lz, lx, x.g + 4, lz, Pen.PILLAR);
                    x.p.set(lx, x.g + 5, lz, Pen.GOLD.get());
                    x.p.set(lx, x.g + 6, lz, Pen.GEMME.get());
                    for (final Direction d : Direction.Plane.HORIZONTAL)
                    {
                        Decor.bench(x.p, lx + d.getStepX() * 4, x.g, lz + d.getStepZ() * 4, d.getOpposite());
                    }
                }
            }
        }
        // Pergolas along the east-west walk, outside the circle
        final int lz0 = -261 - x.site.planZ(0, 0);
        for (final int[] run : new int[][] {{-26, -15}, {15, 26}})
        {
            final int from = run[0] - x.site.planX(0, 0);
            final int to = run[1] - x.site.planX(0, 0);
            if (x.ok(from, lz0) && x.ok(to, lz0) && x.room(from + 2, lz0, 3) && x.room(to - 2, lz0, 3))
            {
                Decor.pergola(x.p, from, lz0, to, lz0, x.g);
            }
        }
        Vie.animal(x.site, x.w / 2, x.g + 1, x.d - 12, "minecraft:parrot", "perroquet-du-jardin");
        Vie.animal(x.site, x.w / 2 + 3, x.g + 1, x.d - 14, "minecraft:parrot", "perroquet-des-roses");
        Vie.animal(x.site, x.w / 2 - 4, x.g + 1, x.d - 10, "minecraft:cat", "chat-des-roses");
    }

    // ───────────────────────────────────────────────── orchard

    private static void verger(final Ctx x, final int lx, final int lz)
    {
        final double pond = Math.hypot((lx - x.w * 0.55) / 11.0, (lz - x.d * 0.45) / 7.0);
        final double walk = Math.abs(lz - (x.d * 0.5 + 6 * Math.sin(lx / 9.0)));
        if (pond < 1.0)
        {
            x.p.set(lx, x.g, lz, Blocks.WATER.defaultBlockState());
            x.p.set(lx, x.g - 1, lz, Pen.STONE.get());
            if (x.noise(lx, 8, lz) < 0.12)
            {
                x.p.set(lx, x.g + 1, lz, Blocks.LILY_PAD.defaultBlockState());
            }
        }
        else if (pond < 1.12)
        {
            x.p.set(lx, x.g, lz, x.noise(lx, 9, lz) < 0.5 ? Blocks.MOSSY_COBBLESTONE.defaultBlockState() : Blocks.COBBLESTONE.defaultBlockState());
        }
        else if (walk < 1.2)
        {
            path(x, lx, lz);
        }
        else
        {
            x.p.set(lx, x.g, lz, Blocks.GRASS_BLOCK.defaultBlockState());
            final double n = x.noise(lx, 10, lz);
            if (n < 0.25)
            {
                x.p.set(lx, x.g + 1, lz, n < 0.04 ? Blocks.SHORT_GRASS.defaultBlockState() : Brush.flower(x.seed, x.px(lx, lz), 3, x.pz(lx, lz)));
            }
        }
    }

    private static void vergerFeatures(final Ctx x)
    {
        int placed = 0;
        for (int lz = 2; lz < x.d - 2; lz += 7)
        {
            for (int lx = 3 + (lz / 7 % 2) * 3; lx < x.w - 2; lx += 7)
            {
                if (!x.room(lx, lz, 2) || x.p.c.get(lx, x.g, lz).getBlock() != Blocks.GRASS_BLOCK || x.noise(lx, 13, lz) < 0.22)
                {
                    continue;
                }
                final double n = x.noise(lx, 11, lz);
                Decor.tree(x.p, x.seed, lx, x.g, lz, n < 0.55 ? Decor.Tree.CERISIER : n < 0.85 ? Decor.Tree.POMMIER : Decor.Tree.AZALEE);
                if (n > 0.55 && n < 0.62)
                {
                    x.p.set(lx + 1, x.g + 2, lz, Blocks.BEEHIVE.defaultBlockState().setValue(net.minecraft.world.level.block.BeehiveBlock.FACING, Direction.EAST));
                }
                if (++placed % 7 == 0)
                {
                    Decor.bench(x.p, lx, x.g, lz + 2, Direction.NORTH);
                }
            }
        }
        // A small round gazebo by the pond, and animals of the meadow
        final int gx = (int) (x.w * 0.55);
        final int gz = (int) (x.d * 0.45);
        Vie.animal(x.site, gx - 14, x.g + 1, gz + 3, "minecraft:rabbit", "lapin-du-verger");
        Vie.animal(x.site, gx + 15, x.g + 1, gz - 6, "minecraft:rabbit", "lapin-du-pre");
        Vie.animal(x.site, gx - 12, x.g + 1, gz - 9, "minecraft:sheep", "mouton-du-verger");
        Vie.animal(x.site, gx + 12, x.g + 1, gz + 8, "minecraft:sheep", "mouton-du-pre");
        Vie.animal(x.site, gx, x.g + 1, gz + 12, "minecraft:chicken", "poule-du-verger");
    }

    // ───────────────────────────────────────────────── maze

    /** A hedge maze on cells of three blocks (a two-wide walk, a one-wide hedge two high), a gazebo in the middle. */
    private static void labyrinthe(final Ctx x)
    {
        final int nx = (x.w - 1) / 3;
        final int nz = (x.d - 1) / 3;
        final boolean[][] cell = new boolean[nx][nz];
        for (int i = 0; i < nx; i++)
        {
            for (int j = 0; j < nz; j++)
            {
                cell[i][j] = x.room(i * 3 + 2, j * 3 + 2, 1);
            }
        }
        // walls[i][j][0] = east wall of the cell, [1] = south wall; true = standing
        final boolean[][][] wall = new boolean[nx][nz][2];
        for (final boolean[][] col : wall)
        {
            for (final boolean[] w : col)
            {
                w[0] = true;
                w[1] = true;
            }
        }
        final Random r = new Random(x.seed);
        final boolean[][] seen = new boolean[nx][nz];
        // Carve from the cell nearest the palace side (greatest or least x, by the polygon's own side)
        final int start = x.px(x.w - 1, x.d / 2) > x.px(0, x.d / 2) ? nx - 1 : 0;
        int sj = nz / 2;
        while (sj > 0 && !cell[start][sj])
        {
            sj--;
        }
        final List<int[]> stack = new ArrayList<>();
        stack.add(new int[] {start, sj});
        seen[start][sj] = true;
        while (!stack.isEmpty())
        {
            final int[] c = stack.get(stack.size() - 1);
            final List<int[]> options = new ArrayList<>();
            for (final int[] d : new int[][] {{1, 0}, {-1, 0}, {0, 1}, {0, -1}})
            {
                final int ni = c[0] + d[0];
                final int nj = c[1] + d[1];
                if (ni >= 0 && nj >= 0 && ni < nx && nj < nz && cell[ni][nj] && !seen[ni][nj])
                {
                    options.add(new int[] {ni, nj, d[0], d[1]});
                }
            }
            if (options.isEmpty())
            {
                stack.remove(stack.size() - 1);
                continue;
            }
            final int[] o = options.get(r.nextInt(options.size()));
            // Knock the wall between the two cells down
            if (o[2] == 1)
            {
                wall[c[0]][c[1]][0] = false;
            }
            else if (o[2] == -1)
            {
                wall[o[0]][o[1]][0] = false;
            }
            else if (o[3] == 1)
            {
                wall[c[0]][c[1]][1] = false;
            }
            else
            {
                wall[o[0]][o[1]][1] = false;
            }
            seen[o[0]][o[1]] = true;
            stack.add(new int[] {o[0], o[1]});
        }
        // The heart: a 3 × 3 block of cells opened up, with a gazebo
        final int hi = nx / 2;
        final int hj = nz / 2;
        for (int i = hi - 1; i <= hi + 1; i++)
        {
            for (int j = hj - 1; j <= hj + 1; j++)
            {
                if (i >= 0 && j >= 0 && i < nx && j < nz)
                {
                    wall[i][j][0] = i == hi + 1 ? wall[i][j][0] : false;
                    wall[i][j][1] = j == hj + 1 ? wall[i][j][1] : false;
                }
            }
        }
        final int ex = start == nx - 1 ? nx * 3 : 0;
        for (int lz = 0; lz < x.d; lz++)
        {
            for (int lx = 0; lx < x.w; lx++)
            {
                if (!x.ok(lx, lz) || x.rim(lx, lz))
                {
                    continue;
                }
                // 0 = a walk, 1 = hedge, 2 = lawn
                int mode = 2;
                if (lx <= nx * 3 && lz <= nz * 3)
                {
                    final boolean wx = lx % 3 == 0;
                    final boolean wz = lz % 3 == 0;
                    if (wx && wz)
                    {
                        final int i = lx / 3;
                        final int j = lz / 3;
                        mode = cellOk(cell, i - 1, j - 1) || cellOk(cell, i, j - 1) || cellOk(cell, i - 1, j) || cellOk(cell, i, j) ? 1 : 2;
                    }
                    else if (wx)
                    {
                        final int i = lx / 3;
                        final int j = (lz - 1) / 3;
                        final boolean a = cellOk(cell, i - 1, j);
                        final boolean b = cellOk(cell, i, j);
                        mode = !a && !b ? 2 : !(a && b) || wall[i - 1][j][0] ? 1 : 0;
                    }
                    else if (wz)
                    {
                        final int i = (lx - 1) / 3;
                        final int j = lz / 3;
                        final boolean a = cellOk(cell, i, j - 1);
                        final boolean b = cellOk(cell, i, j);
                        mode = !a && !b ? 2 : !(a && b) || wall[i][j - 1][1] ? 1 : 0;
                    }
                    else
                    {
                        mode = cellOk(cell, (lx - 1) / 3, (lz - 1) / 3) ? 0 : 2;
                    }
                    if (lx == ex && lz > sj * 3 && lz <= sj * 3 + 2)
                    {
                        mode = 0;
                    }
                }
                x.p.set(lx, x.g, lz, mode == 0 ? Pen.PAVE_A.get() : Blocks.GRASS_BLOCK.defaultBlockState());
                if (mode == 1)
                {
                    Decor.hedge(x.p, lx, x.g, lz, 2);
                }
            }
        }
        final int cx = hi * 3 + 1;
        final int cz = hj * 3 + 1;
        if (x.room(cx + 1, cz + 1, 5))
        {
            for (int dx = -5; dx <= 5; dx++)
            {
                for (int dz = -5; dz <= 5; dz++)
                {
                    x.p.air(cx + 1 + dx, x.g + 1, cz + 1 + dz, cx + 1 + dx, x.g + 5, cz + 1 + dz);
                    x.p.set(cx + 1 + dx, x.g, cz + 1 + dz, Pen.PAVE_A.get());
                }
            }
            Decor.gazebo(x.p, x.seed, cx + 1, cz + 1, x.g);
            for (final Direction d : Direction.Plane.HORIZONTAL)
            {
                x.p.set(cx + 1 + d.getStepX() * 6, x.g + 1, cz + 1 + d.getStepZ() * 6, Pen.LAMPE.get());
            }
        }
        Vie.animal(x.site, cx, x.g + 1, cz + 3, "minecraft:cat", "chat-du-labyrinthe");
    }

    private static boolean cellOk(final boolean[][] cell, final int i, final int j)
    {
        return i >= 0 && j >= 0 && i < cell.length && j < cell[0].length && cell[i][j];
    }
}
