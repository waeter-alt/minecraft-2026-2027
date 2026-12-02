package fr.kodistan.interregne.cite.rues;

import fr.kodistan.interregne.cite.CitePlan;
import fr.kodistan.interregne.cite.CitePlan.Element;
import fr.kodistan.interregne.cite.CitePlan.Geo;
import fr.kodistan.interregne.cite.CitePlan.Line;
import fr.kodistan.interregne.cite.CiteTerrain;
import fr.kodistan.interregne.cite.build.Brush;
import fr.kodistan.interregne.cite.build.Canvas;
import fr.kodistan.interregne.cite.build.CiteRegistry;
import fr.kodistan.interregne.cite.build.CiteStructure;
import fr.kodistan.interregne.cite.build.Palettes;
import fr.kodistan.interregne.cite.build.Site;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;

import org.jetbrains.annotations.Nullable;

import java.util.List;
import java.util.Set;

/**
 * Socle work site, "rues" layer: the plan's streets paved with irregular cobbles inside the walls (beaten earth and
 * gravel outside), its squares paved, and its canals dug as stone channels a block below the street, with a footbridge
 * every 24 blocks. Buildings, gates, bridges and the great stair keep their own ground.
 */
public final class Rues implements CiteStructure
{
    public static final String ID = "rues";

    private static final int MIN_X = -520;
    private static final int MAX_X = 560;
    private static final int MIN_Z = -440;
    private static final int MAX_Z = 470;
    private static final int BRIDGE_EVERY = 24;
    /** Plots whose ground belongs to their own structure. */
    private static final Set<String> OWN_GROUND = Set.of("batiment", "porte", "pont", "escalier", "plateforme", "marche");

    private Rues()
    {
    }

    public static void register(final CiteRegistry r)
    {
        r.structure(ID, CiteRegistry.RUES, new Rues());
        r.pass(ID);
    }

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
        final CiteTerrain terrain = new CiteTerrain(plan);
        final Canvas c = site.canvas();
        final List<Element> places = plan.elements.stream().filter(e -> e.kind().equals("place")).toList();
        final List<Element> owned = plan.elements.stream().filter(e -> OWN_GROUND.contains(e.kind())).toList();
        final long seed = site.seed();
        for (int x = MIN_X; x <= MAX_X; x++)
        {
            for (int z = MIN_Z; z <= MAX_Z; z++)
            {
                final double cx = x + 0.5;
                final double cz = z + 0.5;
                final boolean inside = terrain.insideWalls(cx, cz);
                final Line canal = inside ? nearCanal(plan, cx, cz) : null;
                final boolean place = canal == null && inside && within(places, cx, cz);
                final boolean road = canal == null && !place && onRoad(plan, cx, cz);
                if ((canal == null && !place && !road) || within(owned, cx, cz) || terrain.water(x, z) != Integer.MIN_VALUE)
                {
                    continue;
                }
                final int g = terrain.ground(x, z);
                if (canal != null)
                {
                    canal(canal, c, x, z, g, seed);
                }
                else if (place)
                {
                    c.set(x, g, z, square(seed, x, g, z));
                }
                else
                {
                    c.set(x, g, z, inside ? cobble(seed, x, g, z) : track(seed, x, g, z));
                }
            }
        }
    }

    private static boolean within(final List<Element> elements, final double x, final double z)
    {
        for (final Element e : elements)
        {
            if (e.shape().contains(x, z))
            {
                return true;
            }
        }
        return false;
    }

    private static boolean onRoad(final CitePlan plan, final double x, final double z)
    {
        for (final Line road : plan.roads)
        {
            if (Geo.distToPolyline(road.points(), false, x, z) <= road.width() / 2)
            {
                return true;
            }
        }
        return false;
    }

    @Nullable
    private static Line nearCanal(final CitePlan plan, final double x, final double z)
    {
        for (final Line canal : plan.canals)
        {
            if (Geo.distToPolyline(canal.points(), false, x, z) <= canal.width() / 2 + 1)
            {
                return canal;
            }
        }
        return null;
    }

    /**
     * Water a block below the street between stone curbs; a stone footbridge every {@link #BRIDGE_EVERY} blocks.
     */
    private static void canal(final Line canal, final Canvas c, final int x, final int z, final int g, final long seed)
    {
        final double[] hit = closest(canal.points(), x + 0.5, z + 0.5);
        final boolean bridge = Math.floorMod((int) Math.floor(hit[1]), BRIDGE_EVERY) < 3;
        if (hit[0] <= canal.width() / 2)
        {
            c.set(x, g - 3, z, Palettes.PIERRE.get());
            c.set(x, g - 2, z, Blocks.WATER.defaultBlockState());
            c.set(x, g - 1, z, Blocks.WATER.defaultBlockState());
            c.set(x, g, z, bridge ? Palettes.PIERRE.get() : Blocks.AIR.defaultBlockState());
        }
        else
        {
            for (int y = g - 3; y <= g; y++)
            {
                c.set(x, y, z, Brush.noise(seed, x, y, z) < 0.2 ? Palettes.PIERRE_USEE.get() : Palettes.PIERRE.get());
            }
        }
    }

    /**
     * {distance to the polyline, distance along it to the closest point}.
     */
    private static double[] closest(final double[][] pts, final double x, final double z)
    {
        double best = Double.MAX_VALUE;
        double along = 0;
        double run = 0;
        for (int i = 0; i + 1 < pts.length; i++)
        {
            final double[] a = pts[i];
            final double[] b = pts[i + 1];
            final double dx = b[0] - a[0];
            final double dz = b[1] - a[1];
            final double len = Math.hypot(dx, dz);
            final double t = len == 0 ? 0 : Math.max(0, Math.min(1, ((x - a[0]) * dx + (z - a[1]) * dz) / (len * len)));
            final double d = Geo.dist(x, z, a[0] + t * dx, a[1] + t * dz);
            if (d < best)
            {
                best = d;
                along = run + t * len;
            }
            run += len;
        }
        return new double[] {best, along};
    }

    private static BlockState cobble(final long seed, final int x, final int y, final int z)
    {
        final double n = Brush.noise(seed, x, y, z);
        return n < 0.40 ? Palettes.PAVE.get() : n < 0.58 ? Blocks.STONE_BRICKS.defaultBlockState() : n < 0.72 ? Blocks.ANDESITE.defaultBlockState()
          : n < 0.84 ? Blocks.MOSSY_COBBLESTONE.defaultBlockState() : n < 0.93 ? Blocks.TUFF.defaultBlockState() : Blocks.PACKED_MUD.defaultBlockState();
    }

    private static BlockState track(final long seed, final int x, final int y, final int z)
    {
        final double n = Brush.noise(seed, x, y, z);
        return n < 0.6 ? Blocks.DIRT_PATH.defaultBlockState() : n < 0.8 ? Blocks.COARSE_DIRT.defaultBlockState() : Blocks.GRAVEL.defaultBlockState();
    }

    private static BlockState square(final long seed, final int x, final int y, final int z)
    {
        // Large slabs in a grid of joints, with a few odd stones
        if (Math.floorMod(x, 5) == 0 || Math.floorMod(z, 5) == 0)
        {
            return Blocks.POLISHED_ANDESITE.defaultBlockState();
        }
        final double n = Brush.noise(seed, x, y, z);
        return n < 0.55 ? Blocks.STONE_BRICKS.defaultBlockState() : n < 0.75 ? Blocks.SMOOTH_STONE.defaultBlockState() : n < 0.9 ? Palettes.PAVE.get()
          : Blocks.CRACKED_STONE_BRICKS.defaultBlockState();
    }
}
