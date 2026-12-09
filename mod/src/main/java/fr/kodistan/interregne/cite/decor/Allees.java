package fr.kodistan.interregne.cite.decor;

import fr.kodistan.interregne.cite.CitePlan;
import fr.kodistan.interregne.cite.CitePlan.Element;
import fr.kodistan.interregne.cite.CitePlan.Geo;
import fr.kodistan.interregne.cite.CitePlan.Line;
import fr.kodistan.interregne.cite.CiteTerrain;
import fr.kodistan.interregne.cite.build.Canvas;
import fr.kodistan.interregne.cite.build.CiteRegistry;
import fr.kodistan.interregne.cite.build.CiteStructure;
import fr.kodistan.interregne.cite.build.Site;
import fr.kodistan.interregne.cite.rues.Rues;
import net.minecraft.core.Direction;
import net.minecraft.world.level.block.Blocks;

import java.util.List;
import java.util.Set;

/**
 * "decor" layer, across the plan: a row of poplars on each side of every canal that runs through a street or a square,
 * one every 13 blocks, each in a small pit of earth on the paving just beyond the quay, never at a bridge, and never with
 * its crown (three blocks round the trunk) over a cell the logical plan keeps for walking. A gutter (one row of water, no
 * quay) has no poplars.
 */
public final class Allees implements CiteStructure
{
    public static final String ID = "peupliers_canaux";

    private static final int EVERY = 13;
    private static final double QUAY = Rues.QUAY;
    private static final Set<String> OWN_GROUND = Set.of("batiment", "porte", "pont", "escalier", "plateforme", "parcelle", "zone_libre");

    public static void register(final CiteRegistry r)
    {
        r.structure(ID, CiteRegistry.DECOR, new Allees());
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
        final List<Element> owned = plan.elements.stream().filter(e -> OWN_GROUND.contains(e.kind())).toList();
        final List<Element> places = plan.elements.stream().filter(e -> e.kind().equals("place")).toList();
        for (final Line canal : plan.canals)
        {
            if (plan.circulation != null && plan.circulation.gutters.contains(canal.name()))
            {
                continue;
            }
            final double[][] p = canal.points();
            double run = 0;
            double next = 3;
            for (int i = 0; i + 1 < p.length; i++)
            {
                final double dx = p[i + 1][0] - p[i][0];
                final double dz = p[i + 1][1] - p[i][1];
                final double len = Math.hypot(dx, dz);
                while (len > 0 && next <= run + len)
                {
                    final double t = (next - run) / len;
                    final int phase = Math.floorMod((int) next - Rues.BRIDGE_AT, Rues.BRIDGE_EVERY);
                    final boolean nearBridge = phase < Rues.BRIDGE_LEN + 3 || phase > Rues.BRIDGE_EVERY - 3;
                    for (final int side : new int[] {-1, 1})
                    {
                        final double off = (canal.width() / 2 + 2.5) * side;
                        final double px = p[i][0] + dx * t - dz / len * off;
                        final double pz = p[i][1] + dz * t + dx / len * off;
                        if (!nearBridge)
                        {
                            plant(c, plan, terrain, owned, places, (int) Math.floor(px), (int) Math.floor(pz));
                        }
                    }
                    next += EVERY;
                }
                run += len;
            }
            if (canal.name().equals("Canal sud"))
            {
                furniture(c, plan, terrain, owned, places, canal);
            }
        }
    }

    /**
     * Lamps and benches on the quays of the boulevard: a lamp every 18 blocks and a bench facing the water every 26.
     */
    private static void furniture(final Canvas c, final CitePlan plan, final CiteTerrain terrain, final List<Element> owned, final List<Element> places, final Line canal)
    {
        final double[][] p = canal.points();
        final double length = Math.hypot(p[p.length - 1][0] - p[0][0], p[p.length - 1][1] - p[0][1]);
        for (double s = 0; s <= length; s += 1)
        {
            final int phase = Math.floorMod((int) s - Rues.BRIDGE_AT, Rues.BRIDGE_EVERY);
            if (phase < Rues.BRIDGE_LEN + 3 || phase > Rues.BRIDGE_EVERY - 3)
            {
                continue;
            }
            final boolean lamp = (int) s % 18 == 9;
            final boolean bench = (int) s % 26 == 17;
            if (!lamp && !bench)
            {
                continue;
            }
            final double t = s / length;
            final double x = p[0][0] + (p[p.length - 1][0] - p[0][0]) * t;
            final double z = p[0][1] + (p[p.length - 1][1] - p[0][1]) * t;
            for (final int side : new int[] {-1, 1})
            {
                final double off = lamp ? canal.width() / 2 + 1 + QUAY - 0.5 : canal.width() / 2 + 2.5;
                final int bx = (int) Math.floor(x + side * off);
                final int bz = (int) Math.floor(z);
                final double cx = bx + 0.5;
                final double cz = bz + 0.5;
                if (!terrain.insideWalls(cx, cz) || Rues.within(owned, cx, cz) || Rues.within(places, cx, cz) || !Rues.quay(plan, cx, cz) || Rues.nearCanal(plan, cx, cz) != null
                      || plan.clearance().reserved(bx, bz) || plan.clearance().reserved(bx, bz + 1))
                {
                    continue;
                }
                final int g = terrain.ground(bx, bz);
                if (lamp)
                {
                    Lampadaires.lamp(c, bx, g, bz);
                }
                else
                {
                    c.set(bx, g + 1, bz, Mats.BANC.facing(side > 0 ? Direction.WEST : Direction.EAST));
                    c.set(bx, g + 1, bz + 1, Mats.JARDINIERE.facing(side > 0 ? Direction.WEST : Direction.EAST));
                }
            }
        }
    }

    /** Blocks kept free of trees round the great stair: its gate piers stand clear against the sky, seen from the square. */
    private static final double STAIR_MARGIN = 9;

    private static boolean nearGreatStair(final CitePlan plan, final double x, final double z)
    {
        final Element stair = plan.element("grand_escalier");
        if (stair == null)
        {
            return false;
        }
        final double[] b = stair.shape().bounds();
        return x > b[0] - STAIR_MARGIN && x < b[2] + STAIR_MARGIN && z > b[1] - STAIR_MARGIN && z < b[3] + STAIR_MARGIN;
    }

    private static void plant(final Canvas c, final CitePlan plan, final CiteTerrain terrain, final List<Element> owned, final List<Element> places, final int x,
      final int z)
    {
        final double cx = x + 0.5;
        final double cz = z + 0.5;
        if (!terrain.insideWalls(cx, cz) || Rues.within(owned, cx, cz) || (!Rues.onRoad(plan, cx, cz) && !Rues.quay(plan, cx, cz) && !Rues.within(places, cx, cz))
              || plan.clearance().reservedNear(x, z, 3) || nearGreatStair(plan, cx, cz))
        {
            return;
        }
        for (final Line other : plan.canals)
        {
            if (Geo.distToPolyline(other.points(), false, cx, cz) < other.width() / 2 + 1.6)
            {
                return;
            }
        }
        final int g = terrain.ground(x, z);
        c.set(x, g, z, Blocks.GRASS_BLOCK.defaultBlockState());
        Trees.poplar(c, x, g, z, Site.seed("peuplier" + x + "," + z));
    }
}
