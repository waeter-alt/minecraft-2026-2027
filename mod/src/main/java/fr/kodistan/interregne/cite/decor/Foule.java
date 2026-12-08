package fr.kodistan.interregne.cite.decor;

import fr.kodistan.interregne.cite.CitePlan;
import fr.kodistan.interregne.cite.CitePlan.Element;
import fr.kodistan.interregne.cite.CitePlan.Line;
import fr.kodistan.interregne.cite.CiteTerrain;
import fr.kodistan.interregne.cite.build.CiteRegistry;
import fr.kodistan.interregne.cite.build.CiteStructure;
import fr.kodistan.interregne.cite.build.Site;
import fr.kodistan.interregne.cite.rues.Rues;
import fr.kodistan.interregne.cite.rues.Rues.Grid;
import fr.kodistan.interregne.cite.rues.Rues.Seuil;
import it.unimi.dsi.fastutil.longs.LongOpenHashSet;
import net.minecraft.core.BlockPos;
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
        final Street street = new Street(plan, new CiteTerrain(plan));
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
                    place(site, street, plan, blocked, px, pz, along, n++);
                }
                run += len;
            }
        }
    }

    /**
     * Where a figurant stands on a street: on its paving, which {@link Rues} lifts above the terrain to level the ways (a
     * figurant put at the terrain's height stood inside a step of the street, and the "pnj" layer had to move it), and
     * never on the flight of a threshold, whose half blocks and stairs are no place to stand about.
     */
    private record Street(CiteTerrain terrain, Grid grid, LongOpenHashSet flights)
    {
        Street(final CitePlan plan, final CiteTerrain terrain)
        {
            this(terrain, Rues.grid(plan), new LongOpenHashSet());
            for (final Seuil seuil : grid.seuils)
            {
                if (seuil.laid())
                {
                    for (final int[] cell : seuil.cells())
                    {
                        flights.add(BlockPos.asLong(cell[0], 0, cell[1]));
                    }
                }
            }
        }

        /** The cell a body stands in: just above the paving, or above the terrain where the streets draw nothing. */
        int feet(final int x, final int z)
        {
            final int level = grid.level(x, z);
            return (level != Integer.MIN_VALUE ? level : terrain.ground(x, z)) + 1;
        }

        boolean flight(final int x, final int z)
        {
            return flights.contains(BlockPos.asLong(x, 0, z));
        }
    }

    private static void place(final Site site, final Street street, final CitePlan plan, final List<Element> blocked, final double px, final double pz,
      final Direction along, final int n)
    {
        final String who = WHO[n % WHO.length];
        final boolean pair = n % 3 == 1;
        final int x = (int) Math.floor(px);
        final int z = (int) Math.floor(pz);
        if (!ok(street, plan, blocked, x, z))
        {
            return;
        }
        if (n % 9 == 4)
        {
            site.planFigurant(x, street.feet(x, z), z, along.getClockWise(), "garde_imperial", "rue" + n);
            return;
        }
        site.planFigurant(x, street.feet(x, z), z, pair ? along : along.getOpposite(), who, "rue" + n);
        if (pair)
        {
            // A second one two blocks on, turned toward the first: a conversation
            final int x2 = x + along.getStepX() * 2;
            final int z2 = z + along.getStepZ() * 2;
            if (ok(street, plan, blocked, x2, z2))
            {
                site.planFigurant(x2, street.feet(x2, z2), z2, along.getOpposite(), WHO[(n + 2) % WHO.length], "rue" + n + "b");
            }
        }
    }

    private static boolean ok(final Street street, final CitePlan plan, final List<Element> blocked, final int x, final int z)
    {
        return street.terrain().insideWalls(x + 0.5, z + 0.5) && !street.flight(x, z) && Rues.onRoad(plan, x + 0.5, z + 0.5) && Rues.nearCanal(plan, x + 0.5, z + 0.5) == null
                 && !Rues.within(blocked, x + 0.5, z + 0.5);
    }
}
