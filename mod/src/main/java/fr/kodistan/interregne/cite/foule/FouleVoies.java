package fr.kodistan.interregne.cite.foule;

import fr.kodistan.interregne.cite.CitePlan;
import fr.kodistan.interregne.cite.CitePlan.Element;
import fr.kodistan.interregne.cite.CitePlan.Line;
import fr.kodistan.interregne.cite.CiteTerrain;
import fr.kodistan.interregne.cite.foule.FouleGraphe.Voie;
import fr.kodistan.interregne.cite.rues.Rues;
import fr.kodistan.interregne.cite.rues.Rues.Grid;
import fr.kodistan.interregne.cite.rues.Rues.Seuil;
import it.unimi.dsi.fastutil.longs.LongOpenHashSet;

import java.util.ArrayList;
import java.util.List;
import java.util.Set;

/**
 * The ways of the crowd, drawn from the plan: two lanes along every street inside the walls and a loop round each square,
 * cut wherever a body could not walk. Nothing of the plan's fixed geometry is ever on a way: no building, gate, bridge,
 * market stall, stair, platform or plot, no flight of a threshold (the crowd turns back there instead of climbing its
 * half blocks), no water and no quay's edge. What the plan cannot know (a lamp post, a bench, a cart) is left to a
 * {@link Sol}, which asks the world or the scene.
 * <p>
 * {@link #build} gives the raw graph, saved with the world; {@link #clip} cuts it by the vendors' zones, at the moment
 * the zones are known (they move with the NPC editor), and is pure.
 */
public final class FouleVoies
{
    /** Kinds of plan elements no way goes through. */
    public static final Set<String> HORS = Set.of("batiment", "porte", "pont", "marche", "escalier", "plateforme", "parcelle");
    /** A way shorter than this many cells is dropped: a passer-by would only turn on the spot there. */
    public static final int MIN_CELLULES = 4;
    /**
     * Cells closer than R + this to a zone's centre are cut: a body walking between two kept cells never comes nearer to
     * the centre than R (a diagonal step of 1.42 blocks sags by less than 0.1 block at R = 4).
     */
    public static final double MARGE = 0.5;

    /** Whether a body's feet can stand in this cell: feet and head free, something to stand on, no water. */
    @FunctionalInterface
    public interface Sol
    {
        Sol PARTOUT = (x, y, z) -> true;

        boolean debout(int x, int y, int z);
    }

    /** The cell a body's feet stand in on this column, or {@link Integer#MIN_VALUE} where nobody walks. */
    @FunctionalInterface
    public interface Pieds
    {
        int pieds(int x, int z);
    }

    private FouleVoies()
    {
    }

    /** The raw graph of the whole city, in plan coordinates. */
    public static FouleGraphe build(final CitePlan plan, final CiteTerrain terrain, final Sol sol)
    {
        final Grid grid = Rues.grid(plan);
        final LongOpenHashSet flights = new LongOpenHashSet();
        for (final Seuil seuil : grid.seuils)
        {
            if (seuil.laid())
            {
                for (final int[] cell : seuil.cells())
                {
                    flights.add(cle(cell[0], cell[1]));
                }
            }
        }
        final List<Element> hors = plan.elements.stream().filter(e -> HORS.contains(e.kind())).toList();
        final Pieds pieds = (x, z) -> {
            final double cx = x + 0.5;
            final double cz = z + 0.5;
            if (!terrain.insideWalls(cx, cz) || flights.contains(cle(x, z)) || Rues.nearCanal(plan, cx, cz) != null || Rues.within(hors, cx, cz))
            {
                return Integer.MIN_VALUE;
            }
            final int level = grid.level(x, z);
            if (level == Integer.MIN_VALUE || !grid.paved(x, z))
            {
                return Integer.MIN_VALUE;
            }
            return sol.debout(x, level + 1, z) ? level + 1 : Integer.MIN_VALUE;
        };
        final List<Voie> voies = new ArrayList<>();
        for (final Line road : plan.roads)
        {
            for (final double offset : couloirs(road.width()))
            {
                voies.addAll(trace(cellules(road.points(), false, offset), pieds));
            }
        }
        for (final Element e : plan.elements)
        {
            if (e.kind().equals("place"))
            {
                final double[][] boucle = boucle(e.shape());
                if (boucle != null)
                {
                    voies.addAll(trace(cellules(boucle, true, 0), pieds));
                }
            }
        }
        return new FouleGraphe(List.copyOf(voies));
    }

    /** The lanes of a street of this width, as offsets from its centre line: one each side, or one in the middle. */
    static double[] couloirs(final double width)
    {
        if (width >= 6)
        {
            final double off = width / 2 - 2;
            return new double[] {-off, off};
        }
        return new double[] {0};
    }

    /** A loop inside a square: at six tenths of its size, round its centre, where the stalls and the fountain leave room. */
    static double[][] boucle(final CitePlan.Shape shape)
    {
        final double[] v = shape.v();
        return switch (shape.type())
        {
            case "circle" -> cercle(v[0], v[1], v[2] * 0.6);
            case "ring", "arc" -> null;
            case "rect" -> {
                final double cx = (v[0] + v[2]) / 2;
                final double cz = (v[1] + v[3]) / 2;
                final double hx = (v[2] - v[0]) / 2 * 0.6;
                final double hz = (v[3] - v[1]) / 2 * 0.6;
                yield new double[][] {{cx - hx, cz - hz}, {cx + hx, cz - hz}, {cx + hx, cz + hz}, {cx - hx, cz + hz}};
            }
            default -> {
                final double[][] poly = shape.poly();
                if (poly == null || poly.length < 3)
                {
                    yield null;
                }
                double cx = 0;
                double cz = 0;
                for (final double[] p : poly)
                {
                    cx += p[0];
                    cz += p[1];
                }
                cx /= poly.length;
                cz /= poly.length;
                final double[][] in = new double[poly.length][];
                for (int i = 0; i < poly.length; i++)
                {
                    in[i] = new double[] {cx + (poly[i][0] - cx) * 0.6, cz + (poly[i][1] - cz) * 0.6};
                }
                yield in;
            }
        };
    }

    private static double[][] cercle(final double cx, final double cz, final double r)
    {
        final int n = Math.max(12, (int) (r * 2 * Math.PI / 3));
        final double[][] p = new double[n][];
        for (int i = 0; i < n; i++)
        {
            final double a = 2 * Math.PI * i / n;
            p[i] = new double[] {cx + r * Math.cos(a), cz + r * Math.sin(a)};
        }
        return p;
    }

    /**
     * The cells under a polyline moved sideways by {@code offset} (to the left of its direction when positive), one after
     * the other, every two in a row neighbours.
     */
    public static List<int[]> cellules(final double[][] points, final boolean ferme, final double offset)
    {
        final List<int[]> cells = new ArrayList<>();
        final int n = points.length;
        final int segments = ferme ? n : n - 1;
        for (int i = 0; i < segments; i++)
        {
            final double[] a = points[i];
            final double[] b = points[(i + 1) % n];
            final double dx = b[0] - a[0];
            final double dz = b[1] - a[1];
            final double len = Math.hypot(dx, dz);
            if (len < 1e-6)
            {
                continue;
            }
            final double nx = -dz / len * offset;
            final double nz = dx / len * offset;
            final int steps = (int) Math.ceil(len / 0.5);
            for (int k = 0; k <= steps; k++)
            {
                final double t = (double) k / steps;
                pousser(cells, (int) Math.floor(a[0] + dx * t + nx), (int) Math.floor(a[1] + dz * t + nz));
            }
        }
        return cells;
    }

    /** Adds a cell, stepping through the cells in between when it is not a neighbour of the last one. */
    private static void pousser(final List<int[]> cells, final int x, final int z)
    {
        if (cells.isEmpty())
        {
            cells.add(new int[] {x, z});
            return;
        }
        int[] last = cells.get(cells.size() - 1);
        while (last[0] != x || last[1] != z)
        {
            final int nx = last[0] + Integer.signum(x - last[0]);
            final int nz = last[1] + Integer.signum(z - last[1]);
            last = new int[] {nx, nz};
            cells.add(last);
        }
    }

    /**
     * The ways along a row of cells: cut where nobody walks or where the ground steps by more than one block, each run
     * long enough kept.
     */
    public static List<Voie> trace(final List<int[]> cells, final Pieds pieds)
    {
        final List<Voie> voies = new ArrayList<>();
        final List<int[]> run = new ArrayList<>();
        for (final int[] c : cells)
        {
            final int y = pieds.pieds(c[0], c[1]);
            if (y == Integer.MIN_VALUE || !run.isEmpty() && Math.abs(y - run.get(run.size() - 1)[1]) > 1)
            {
                fermer(run, voies);
            }
            if (y != Integer.MIN_VALUE)
            {
                run.add(new int[] {c[0], y, c[1]});
            }
        }
        fermer(run, voies);
        return voies;
    }

    private static void fermer(final List<int[]> run, final List<Voie> voies)
    {
        if (run.size() >= MIN_CELLULES)
        {
            voies.add(voie(run));
        }
        run.clear();
    }

    private static Voie voie(final List<int[]> run)
    {
        final int[] x = new int[run.size()];
        final int[] y = new int[run.size()];
        final int[] z = new int[run.size()];
        for (int i = 0; i < run.size(); i++)
        {
            x[i] = run.get(i)[0];
            y[i] = run.get(i)[1];
            z[i] = run.get(i)[2];
        }
        return new Voie(x, y, z);
    }

    /**
     * The raw graph cut by the zones: every cell nearer than R + {@link #MARGE} to a zone's centre goes, a way cut in two
     * becomes two ways, and a passer-by turns back at their ends. A piece shorter than {@link #MIN_CELLULES} goes too.
     */
    public static FouleGraphe clip(final FouleGraphe brut, final FouleZones zones)
    {
        if (zones.zones().isEmpty())
        {
            return brut;
        }
        final List<Voie> voies = new ArrayList<>();
        final List<int[]> run = new ArrayList<>();
        for (final Voie v : brut.voies())
        {
            for (int i = 0; i < v.size(); i++)
            {
                if (zones.distanceMin(v.x()[i] + 0.5, v.z()[i] + 0.5, FouleZones.R + MARGE) < FouleZones.R + MARGE)
                {
                    fermerCoupe(run, voies);
                }
                else
                {
                    run.add(new int[] {v.x()[i], v.y()[i], v.z()[i]});
                }
            }
            fermerCoupe(run, voies);
        }
        return new FouleGraphe(List.copyOf(voies));
    }

    private static void fermerCoupe(final List<int[]> run, final List<Voie> voies)
    {
        if (run.size() >= MIN_CELLULES)
        {
            voies.add(voie(run));
        }
        run.clear();
    }

    private static long cle(final int x, final int z)
    {
        return ((long) x << 32) ^ (z & 0xffffffffL);
    }
}
