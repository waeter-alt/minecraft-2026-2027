package fr.kodistan.interregne.cite.decor;

import fr.kodistan.interregne.cite.CitePlan;
import fr.kodistan.interregne.cite.CitePlan.Element;
import fr.kodistan.interregne.cite.CitePlan.Line;
import fr.kodistan.interregne.cite.CiteTerrain;
import fr.kodistan.interregne.cite.build.CiteRegistry;
import fr.kodistan.interregne.cite.build.CiteStructure;
import fr.kodistan.interregne.cite.build.Site;
import fr.kodistan.interregne.cite.rues.Rues;
import net.minecraft.core.Direction;

import java.util.List;
import java.util.Set;

/**
 * "decor" layer, across the plan: the people of the streets. Along every street inside the walls, about every forty blocks,
 * a passer-by (or two, talking, face to face) at the kerb, and a guard on the main roads. They are markers for the "pnj" layer;
 * the passers-by then stroll a few blocks around where they were put.
 */
public final class Foule implements CiteStructure
{
    public static final String ID = "foule_rues";

    private static final int EVERY = 38;
    private static final Set<String> NO_ONE_ON = Set.of("batiment", "porte", "pont", "escalier", "plateforme", "parcelle", "place", "marche");
    private static final String[] WHO = {"passant", "passante", "bourgeois", "ouvrier", "passante", "passant"};

    public static void register(final CiteRegistry r)
    {
        r.structure(ID, CiteRegistry.DECOR, new Foule());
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
        final List<Element> blocked = plan.elements.stream().filter(e -> NO_ONE_ON.contains(e.kind())).toList();
        int side = 1;
        int n = 0;
        for (final Line road : plan.roads)
        {
            final double[][] p = road.points();
            double run = 0;
            double next = EVERY / 3.0;
            for (int i = 0; i + 1 < p.length; i++)
            {
                final double dx = p[i + 1][0] - p[i][0];
                final double dz = p[i + 1][1] - p[i][1];
                final double len = Math.hypot(dx, dz);
                while (len > 0 && next <= run + len)
                {
                    final double t = (next - run) / len;
                    final double off = road.width() / 2 - 2.5;
                    final double px = p[i][0] + dx * t - dz / len * side * off;
                    final double pz = p[i][1] + dz * t + dx / len * side * off;
                    side = -side;
                    next += EVERY;
                    final Direction along = Math.abs(dx) >= Math.abs(dz) ? (dx > 0 ? Direction.EAST : Direction.WEST) : (dz > 0 ? Direction.SOUTH : Direction.NORTH);
                    place(site, terrain, plan, blocked, px, pz, along, n++);
                }
                run += len;
            }
        }
    }

    private static void place(final Site site, final CiteTerrain terrain, final CitePlan plan, final List<Element> blocked, final double px, final double pz,
      final Direction along, final int n)
    {
        final String who = WHO[n % WHO.length];
        final boolean pair = n % 3 == 1;
        final int x = (int) Math.floor(px);
        final int z = (int) Math.floor(pz);
        if (!ok(terrain, plan, blocked, x, z))
        {
            return;
        }
        if (n % 9 == 4)
        {
            site.planFigurant(x, terrain.ground(x, z) + 1, z, along.getClockWise(), "garde_imperial", "rue" + n);
            return;
        }
        site.planFigurant(x, terrain.ground(x, z) + 1, z, pair ? along : along.getOpposite(), who, "rue" + n);
        if (pair)
        {
            // A second one two blocks on, turned toward the first: a conversation
            final int x2 = x + along.getStepX() * 2;
            final int z2 = z + along.getStepZ() * 2;
            if (ok(terrain, plan, blocked, x2, z2))
            {
                site.planFigurant(x2, terrain.ground(x2, z2) + 1, z2, along.getOpposite(), WHO[(n + 2) % WHO.length], "rue" + n + "b");
            }
        }
    }

    private static boolean ok(final CiteTerrain terrain, final CitePlan plan, final List<Element> blocked, final int x, final int z)
    {
        return terrain.insideWalls(x + 0.5, z + 0.5) && Rues.onRoad(plan, x + 0.5, z + 0.5) && Rues.nearCanal(plan, x + 0.5, z + 0.5) == null
                 && !Rues.within(blocked, x + 0.5, z + 0.5);
    }
}
