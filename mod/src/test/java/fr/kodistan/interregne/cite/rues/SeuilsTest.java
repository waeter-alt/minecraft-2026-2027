package fr.kodistan.interregne.cite.rues;

import fr.kodistan.interregne.cite.CitePlan;
import fr.kodistan.interregne.cite.CitePlan.Line;
import fr.kodistan.interregne.cite.CiteTerrain;
import fr.kodistan.interregne.cite.build.CiteRegistry;
import fr.kodistan.interregne.cite.build.CiteShots;
import fr.kodistan.interregne.cite.build.MemoryCanvas;
import fr.kodistan.interregne.cite.murailles.Rempart;
import fr.kodistan.interregne.cite.rues.Rues.Seuil;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.level.EmptyBlockGetter;
import net.minecraft.world.level.block.state.BlockState;
import org.junit.jupiter.api.Test;

import java.io.File;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.TreeMap;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * The thresholds of the inner walls' passages (conception B2a §4.3): the slope over the length, not two neighbours a
 * block apart, which {@code Rues.level} already gave and which proved nothing. On every passage of an inner wall, along
 * the street: (a) every riser of a block is followed by at least {@code run - 1} flat rows; (b) the threshold is at least
 * {@code run} times as long as its rise; (c) nothing is left more than a block below the band on its edges; (d) no passage
 * is left as a cliff unless it is listed here. The report (rise, run, length of each) is in build/cite-shots/seuils.txt.
 */
class SeuilsTest
{
    /** Passages knowingly left as a step, by "road (mur n)": none today. */
    private static final Set<String> LEFT_AS_A_STEP = Set.of();

    private static final CitePlan    PLAN    = CitePlan.load();
    private static final CiteTerrain TERRAIN = new CiteTerrain(PLAN);
    private static final Rempart     REMPART = new Rempart(PLAN, TERRAIN::ground);

    /** The walls, the gate towers, the streets and their dressing, the later one over the earlier as the world gets them. */
    private static List<MemoryCanvas> scene;

    private static List<MemoryCanvas> scene()
    {
        if (scene == null)
        {
            final Set<String> wanted = new HashSet<>(List.of("portes_de_ville", Rues.ID, Seuils.ID));
            for (final Rempart.CityGate g : REMPART.cityGates())
            {
                wanted.add("courtine_" + g.cote().index);
            }
            final List<MemoryCanvas> parts = new ArrayList<>();
            for (final CiteRegistry.Job job : CiteRegistry.get().allJobs(PLAN))
            {
                if (wanted.contains(job.name()))
                {
                    parts.add(job.build(PLAN, TERRAIN));
                }
            }
            scene = parts;
        }
        return scene;
    }

    private static boolean solid(final int x, final int y, final int z)
    {
        final List<MemoryCanvas> parts = scene();
        for (int i = parts.size() - 1; i >= 0; i--)
        {
            if (parts.get(i).drawn(x, y, z))
            {
                final BlockState s = parts.get(i).get(x, y, z);
                return !s.getCollisionShape(EmptyBlockGetter.INSTANCE, BlockPos.ZERO).isEmpty();
            }
        }
        return y <= TERRAIN.ground(x, z);
    }

    /** The highest solid block of a column at or under {@code from}. */
    private static int topUnder(final int x, final int z, final int from)
    {
        for (int y = from; y > from - 40; y--)
        {
            if (solid(x, y, z))
            {
                return y;
            }
        }
        return Integer.MIN_VALUE;
    }

    private static Line road(final String name)
    {
        for (final Line l : PLAN.roads)
        {
            if (l.name().equals(name))
            {
                return l;
            }
        }
        throw new IllegalStateException("no road " + name);
    }

    /** The street's height row by row on its middle line, rows counted from the wall toward the low side. */
    private static TreeMap<Integer, Integer> profile(final Seuil seuil)
    {
        final Rues.Grid grid = Rues.grid(PLAN);
        final Line road = road(seuil.road());
        final TreeMap<Integer, Integer> h = new TreeMap<>();
        final TreeMap<Integer, Double> best = new TreeMap<>();
        for (final int[] cell : seuil.cells())
        {
            if (Integer.signum(cell[2]) != seuil.lowSide() && cell[2] != 0)
            {
                continue;
            }
            final double across = Rues.project(road.points(), cell[0] + 0.5, cell[1] + 0.5)[1];
            final int row = Math.abs(cell[2]);
            if (!best.containsKey(row) || across < best.get(row))
            {
                best.put(row, across);
                h.put(row, grid.level(cell[0], cell[1]));
            }
        }
        return h;
    }

    @Test
    void dropAndRunLengthKeepTheirPromises()
    {
        assertEquals(12, Rues.runLength(3, Rues.RAMP_RUN));
        assertEquals(8, Rues.runLength(4, Rues.STAIR_RUN));
        // A flight: two rows a step, and after every fourth step a landing of at least three rows
        int flat = 0;
        int steps = 0;
        for (int n = 1; n <= 60; n++)
        {
            if (Rues.drop(n, Rues.STAIR_RUN) > Rues.drop(n - 1, Rues.STAIR_RUN))
            {
                steps++;
                if (steps > 1 && (steps - 1) % 4 == 0)
                {
                    assertTrue(flat >= Rues.LANDING, "landing of " + flat + " before step " + steps);
                }
                flat = 0;
            }
            else
            {
                flat++;
            }
        }
        for (int rise = 1; rise <= Rues.MAX_THRESHOLD; rise++)
        {
            assertTrue(Rues.runLength(rise, Rues.STAIR_RUN) >= Rues.STAIR_RUN * rise);
            assertTrue(Rues.runLength(rise, Rues.RAMP_RUN) >= Rues.RAMP_RUN * rise);
        }
    }

    @Test
    void everyPassageOfAnInnerWallHasAGentleThreshold() throws IOException
    {
        final List<Seuil> seuils = Rues.grid(PLAN).seuils;
        final List<String> report = new ArrayList<>();
        final List<String> problems = new ArrayList<>();
        assertEquals(REMPART.cityGates().size(), seuils.size(), "one threshold per gate tower of an inner wall");
        assertTrue(!seuils.isEmpty(), "no passage through an inner wall");
        for (final Seuil seuil : seuils)
        {
            final String name = seuil.road() + " (mur " + seuil.cote() + ")";
            report.add(seuil.describe());
            if (!seuil.laid())
            {
                // (d) a passage left as a step is a known one, or a failure
                if (seuil.rise() > 1 && !LEFT_AS_A_STEP.contains(name))
                {
                    problems.add(name + " : laissé en falaise sans être listé : " + seuil.why());
                }
                continue;
            }
            final TreeMap<Integer, Integer> whole = profile(seuil);
            // The threshold itself: from the wall to a little past its foot (the street may climb again further on)
            int crest = 0;
            for (final var e : whole.entrySet())
            {
                if (e.getValue() >= seuil.high())
                {
                    crest = Math.max(crest, e.getKey());
                }
            }
            int foot = Integer.MAX_VALUE;
            for (final var e : whole.tailMap(crest).entrySet())
            {
                if (e.getValue() <= seuil.low())
                {
                    foot = Math.min(foot, e.getKey());
                }
            }
            final TreeMap<Integer, Integer> h = new TreeMap<>(whole.headMap(foot == Integer.MAX_VALUE ? Integer.MAX_VALUE : foot + 3));
            report.add("  profil (rang → hauteur) : " + h);
            // (a) along the street, from the foot up: every riser is a single block, followed by run - 1 flat rows
            final List<Integer> rows = new ArrayList<>(h.descendingKeySet());
            int lastRise = Integer.MIN_VALUE;
            int lastHigh = Integer.MIN_VALUE;
            int firstLow = Integer.MAX_VALUE;
            for (int i = 1; i < rows.size(); i++)
            {
                final int below = h.get(rows.get(i - 1));
                final int here = h.get(rows.get(i));
                if (rows.get(i - 1) - rows.get(i) != 1)
                {
                    problems.add(name + " : rang " + rows.get(i) + " manquant sur le profil");
                }
                if (here < below)
                {
                    problems.add(name + " : la rue redescend au rang " + rows.get(i) + " (" + below + " → " + here + ")");
                }
                if (here > below + 1)
                {
                    problems.add(name + " : marche de " + (here - below) + " au rang " + rows.get(i));
                }
                if (here == below + 1)
                {
                    if (lastRise != Integer.MIN_VALUE && below < seuil.high() && lastRise - rows.get(i) < seuil.run())
                    {
                        problems.add(name + " : " + (lastRise - rows.get(i) - 1) + " case(s) plate(s) seulement après la contremarche du rang " + lastRise
                          + " (il en faut " + (seuil.run() - 1) + ")");
                    }
                    lastRise = rows.get(i);
                }
            }
            for (final int row : rows)
            {
                if (h.get(row) >= seuil.high())
                {
                    lastHigh = Math.max(lastHigh, row);
                }
                if (h.get(row) <= seuil.low())
                {
                    firstLow = Math.min(firstLow, row);
                }
            }
            // (b) the length, from the last row at the top to the first one at the foot
            final int length = firstLow - lastHigh;
            report.add("  longueur mesurée : " + length + " (au moins " + seuil.run() * seuil.rise() + ")");
            if (lastHigh == Integer.MIN_VALUE || firstLow == Integer.MAX_VALUE || length < seuil.run() * seuil.rise())
            {
                problems.add(name + " : seuil de " + length + " pour une dénivelée de " + seuil.rise() + " à 1 pour " + seuil.run());
            }
            // (c) the edges of the band, over the slope: nothing more than a block below the street beside it
            final Set<Long> band = new HashSet<>();
            seuil.cells().forEach(c -> band.add(BlockPos.asLong(c[0], 0, c[1])));
            int edges = 0;
            for (final int[] cell : seuil.cells())
            {
                final int row = Math.abs(cell[2]);
                if (Integer.signum(cell[2]) != seuil.lowSide() || row < lastHigh || row > firstLow)
                {
                    continue;
                }
                final int street = Rues.grid(PLAN).level(cell[0], cell[1]);
                for (final Direction d : Direction.Plane.HORIZONTAL)
                {
                    final int nx = cell[0] + d.getStepX();
                    final int nz = cell[1] + d.getStepZ();
                    if (band.contains(BlockPos.asLong(nx, 0, nz)))
                    {
                        continue;
                    }
                    edges++;
                    final int top = topUnder(nx, nz, street + 2);
                    if (top < street - 1 && problems.size() < 40)
                    {
                        problems.add(name + " : bord à " + (street - top) + " blocs sous la rue en " + nx + " " + nz + " (rue à " + street + ")");
                    }
                }
            }
            report.add("  bords contrôlés : " + edges);
        }
        Files.writeString(new File(CiteShots.folder(""), "seuils.txt").toPath(), String.join("\n", report) + "\n\n" + String.join("\n", problems) + "\n",
          StandardCharsets.UTF_8);
        System.out.println("SEUILS\n" + String.join("\n", report));
        assertTrue(problems.isEmpty(), String.join("\n", report) + "\n" + String.join("\n", problems));
    }
}
