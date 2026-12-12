package fr.kodistan.interregne.cite.decor;

import fr.kodistan.interregne.cite.CitePlan;
import fr.kodistan.interregne.cite.CitePlan.Element;
import fr.kodistan.interregne.cite.CitePlan.Line;
import fr.kodistan.interregne.cite.CiteTerrain;
import fr.kodistan.interregne.cite.build.CiteRegistry;
import fr.kodistan.interregne.cite.build.CiteStructure;
import fr.kodistan.interregne.cite.build.Site;
import fr.kodistan.interregne.cite.foule.FouleMode;
import fr.kodistan.interregne.cite.rues.Rues;
import fr.kodistan.interregne.cite.rues.Rues.Grid;
import fr.kodistan.interregne.cite.rues.Rues.Seuil;
import it.unimi.dsi.fastutil.longs.LongOpenHashSet;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;

import java.util.ArrayList;
import java.util.List;
import java.util.Set;

/**
 * "decor" layer, across the plan: the guards of the streets. Along every street inside the walls, about every forty blocks,
 * a slot at the kerb; about one slot in nine (picked by its place) holds a guard, a marker for the "pnj" layer. The passers-by of the other slots are
 * no entities any more: the crowd walks on the clients ({@code cite/foule}). With the measuring switch
 * ({@link FouleMode#entites()}) the other slots get their old strollers back, one or two talking face to face.
 * <p>
 * A slot's key is where it stands on the plan ({@code rue:<x>:<z>}, {@code b} for the second of a pair), not its rank in
 * the list of streets: the NPC editor files its offsets by key, and redrawing one street must not move the others'.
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
        for (final Pose pose : poses(plan, plan.roads, FouleMode.entites()))
        {
            site.planFigurant(pose.x(), pose.y(), pose.z(), pose.facing(), pose.who(), pose.tag());
        }
    }

    /** One figurant of the streets: where, facing where, who, and the tag that makes its key. */
    public record Pose(int x, int y, int z, Direction facing, String who, String tag)
    {
    }

    /**
     * The figurants of these streets. Each street counts its own slots and alternates its own sides, so a street drawn
     * anew changes nothing on the others; {@code strollers} adds the passers-by of the old crowd.
     */
    public static List<Pose> poses(final CitePlan plan, final List<Line> roads, final boolean strollers)
    {
        final Street street = new Street(plan, new CiteTerrain(plan));
        final List<Element> blocked = plan.elements.stream().filter(e -> NO_ONE_ON.contains(e.kind())).toList();
        final List<Pose> poses = new ArrayList<>();
        for (final Line road : roads)
        {
            int side = 1;
            int n = 0;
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
                    place(poses, street, plan, blocked, px, pz, along, n++, strollers);
                }
                run += len;
            }
        }
        return poses;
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

    private static void place(final List<Pose> poses, final Street street, final CitePlan plan, final List<Element> blocked, final double px, final double pz,
      final Direction along, final int n, final boolean strollers)
    {
        final String who = WHO[n % WHO.length];
        final boolean pair = n % 3 == 1;
        final int x = (int) Math.floor(px);
        final int z = (int) Math.floor(pz);
        if (!ok(street, plan, blocked, x, z))
        {
            return;
        }
        final String tag = "rue:" + x + ":" + z;
        // One slot in nine, picked by its place rather than its rank: counted street by street, the short streets never
        // reached their fourth slot and the city kept a single guard
        if (guard(x, z))
        {
            poses.add(new Pose(x, street.feet(x, z), z, along.getClockWise(), "garde_imperial", tag));
            return;
        }
        if (!strollers)
        {
            return;
        }
        poses.add(new Pose(x, street.feet(x, z), z, pair ? along : along.getOpposite(), who, tag));
        if (pair)
        {
            // A second one two blocks on, turned toward the first: a conversation
            final int x2 = x + along.getStepX() * 2;
            final int z2 = z + along.getStepZ() * 2;
            if (ok(street, plan, blocked, x2, z2))
            {
                poses.add(new Pose(x2, street.feet(x2, z2), z2, along.getOpposite(), WHO[(n + 2) % WHO.length], tag + "b"));
            }
        }
    }

    static boolean guard(final int x, final int z)
    {
        long h = x * 0x9E3779B97F4A7C15L ^ z * 0xC2B2AE3D27D4EB4FL;
        h ^= h >>> 29;
        h *= 0xBF58476D1CE4E5B9L;
        h ^= h >>> 32;
        return Math.floorMod(h, 9L) == 0;
    }

    private static boolean ok(final Street street, final CitePlan plan, final List<Element> blocked, final int x, final int z)
    {
        return street.terrain().insideWalls(x + 0.5, z + 0.5) && !street.flight(x, z) && Rues.onRoad(plan, x + 0.5, z + 0.5) && Rues.nearCanal(plan, x + 0.5, z + 0.5) == null
                 && !Rues.within(blocked, x + 0.5, z + 0.5);
    }
}
