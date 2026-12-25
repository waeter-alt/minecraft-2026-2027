package fr.kodistan.interregne.walls;

import net.minecraft.core.BlockPos;
import net.minecraft.tags.BlockTags;
import net.minecraft.world.level.LevelReader;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.levelgen.Heightmap;
import org.jetbrains.annotations.Nullable;

import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Deque;
import java.util.List;
import java.util.function.BiPredicate;

/**
 * What one walks on to go through a gate, outside and inside: whether it can be walked, and what the site digs or fills
 * when it cannot. A gate's floor lies at the lowest ground under its passage: on a slope that alone leaves a bank against
 * the way out, although no two neighbouring blocks of the bare ground are more than one apart.
 */
final class WallApproach
{
    /** Blocks that must be walkable past the gatehouse, on each side. */
    static final int DEHORS = 12;
    static final int DEDANS = 5;
    /** Of these, the first ones must be so on the whole width of the passage. */
    private static final int PRES = 3;
    /** The most a site digs or fills in one column: past it, the ground stays as it is. */
    private static final int LIMITE = 6;
    /** The cost of a way that no earthwork opens: a building or water on it, a cliff. */
    static final int BLOQUE = 1_000_000;

    private static final int DEMI = WallLayout.PASSAGE_HALF;

    private WallApproach()
    {
    }

    /**
     * The passage's floor as {@link WallLayout} sets it: the lowest free ground under it.
     */
    private static int floor(final WallTrace.Point at, final int[] u, final int depth, final WallLayout.Ground ground)
    {
        int floor = Integer.MAX_VALUE;
        for (int along = -DEMI; along <= DEMI; along++)
        {
            for (int across = -depth; across <= depth; across++)
            {
                final Terrain.Probe probe = probe(at, u, along, across, ground);
                if (probe.loaded() && !probe.blocked())
                {
                    floor = Math.min(floor, probe.ground());
                }
            }
        }
        return floor;
    }

    private static Terrain.Probe probe(final WallTrace.Point at, final int[] u, final int along, final int across, final WallLayout.Ground ground)
    {
        return ground.at(at.x() + along * u[0] - across * u[1], at.z() + along * u[1] + across * u[0]);
    }

    /** How far this side ({@code -1} or {@code 1} across the wall) must be walked; {@code dehors} 0 when unknown: both as outside. */
    private static int portee(final int side, final int dehors)
    {
        return dehors == 0 || side == dehors ? DEHORS : DEDANS;
    }

    /**
     * Whether a gate set here is walked through from the town to the country without jumping two blocks.
     *
     * @param dehors the side of the wall that looks outside, as {@code across} counts: -1, 1, or 0 when the trace has none
     */
    static boolean franchissable(final WallTrace.Point at, final int[] u, final int depth, final int dehors, final WallLayout.Ground ground)
    {
        final int floor = floor(at, u, depth, ground);
        return floor != Integer.MAX_VALUE && franchissable(at, u, depth, floor, -1, portee(-1, dehors), ground, null)
                 && franchissable(at, u, depth, floor, 1, portee(1, dehors), ground, null);
    }

    /**
     * One side of it, {@code n} blocks far, the first rows being at the heights of {@code rampe} when given.
     */
    private static boolean franchissable(final WallTrace.Point at, final int[] u, final int depth, final int floor, final int side, final int n,
      final WallLayout.Ground ground, @Nullable final List<Integer> rampe)
    {
        final int large = 2 * DEMI + 1;
        final int[][] sol = new int[n + 1][large];
        final boolean[][] atteint = new boolean[n + 1][large];
        final Deque<int[]> file = new ArrayDeque<>();
        for (int a = 0; a < large; a++)
        {
            sol[0][a] = floor;
            atteint[0][a] = true;
            file.add(new int[] {0, a});
            for (int k = 1; k <= n; k++)
            {
                final Terrain.Probe probe = probe(at, u, a - DEMI, side * (depth + k), ground);
                sol[k][a] = !probe.loaded() || probe.blocked() || probe.water() ? Integer.MIN_VALUE
                              : rampe != null && k <= rampe.size() ? rampe.get(k - 1) : probe.ground();
            }
        }
        while (!file.isEmpty())
        {
            final int[] cell = file.poll();
            for (final int[] pas : new int[][] {{1, 0}, {-1, 0}, {0, 1}, {0, -1}})
            {
                final int k = cell[0] + pas[0];
                final int a = cell[1] + pas[1];
                if (k >= 0 && k <= n && a >= 0 && a < large && !atteint[k][a] && sol[k][a] != Integer.MIN_VALUE
                      && Math.abs(sol[k][a] - sol[cell[0]][cell[1]]) <= 1)
                {
                    atteint[k][a] = true;
                    file.add(new int[] {k, a});
                }
            }
        }
        for (int k = 1; k <= Math.min(PRES, n); k++)
        {
            for (int a = 0; a < large; a++)
            {
                if (!atteint[k][a])
                {
                    return false;
                }
            }
        }
        for (int a = 0; a < large; a++)
        {
            if (atteint[n][a])
            {
                return true;
            }
        }
        return false;
    }

    /**
     * The heights to give the first rows of one side so that it can be walked: the ground's own as soon as one step from
     * the row before reaches it. No more rows than needed (none when it is already walkable); null when no earthwork does it.
     */
    @Nullable
    private static List<Integer> rampe(final WallTrace.Point at, final int[] u, final int depth, final int floor, final int side, final int n,
      final WallLayout.Ground ground)
    {
        final List<Integer> rampe = new ArrayList<>();
        int avant = floor;
        while (!franchissable(at, u, depth, floor, side, n, ground, rampe))
        {
            if (rampe.size() == n)
            {
                return null;
            }
            final int[] sols = new int[2 * DEMI + 1];
            for (int along = -DEMI; along <= DEMI; along++)
            {
                final Terrain.Probe probe = probe(at, u, along, side * (depth + rampe.size() + 1), ground);
                if (!probe.loaded() || probe.blocked() || probe.water())
                {
                    return null;
                }
                sols[along + DEMI] = probe.ground();
            }
            Arrays.sort(sols);
            avant = Math.max(avant - 1, Math.min(avant + 1, sols[DEMI]));
            if (Math.max(sols[sols.length - 1] - avant, avant - sols[0]) > LIMITE)
            {
                return null;
            }
            rampe.add(avant);
        }
        return rampe;
    }

    /**
     * The blocks to dig and fill to open the way of a gate set here, {@link #BLOQUE} when nothing opens it.
     */
    static int travaux(final WallTrace.Point at, final int[] u, final int depth, final int dehors, final WallLayout.Ground ground)
    {
        final int floor = floor(at, u, depth, ground);
        if (floor == Integer.MAX_VALUE)
        {
            return BLOQUE;
        }
        int total = 0;
        for (final int side : new int[] {-1, 1})
        {
            final List<Integer> rampe = rampe(at, u, depth, floor, side, portee(side, dehors), ground);
            if (rampe == null)
            {
                return BLOQUE;
            }
            for (int k = 1; k <= rampe.size(); k++)
            {
                for (int along = -DEMI; along <= DEMI; along++)
                {
                    total += Math.abs(probe(at, u, along, side * (depth + k), ground).ground() - rampe.get(k - 1));
                }
            }
        }
        return total;
    }

    /**
     * The earthwork in front of the gates and behind them, read on the ground as it stands: nothing where one already
     * walks, so that building the same wall again changes nothing more.
     *
     * @param libre whether the site may touch this cell (nobody else's land, no building, no road, no part of a wall)
     */
    static List<WallBlocks.Step> steps(final LevelReader level, final WallLayout layout, final BiPredicate<Integer, Integer> libre)
    {
        final List<WallBlocks.Step> steps = new ArrayList<>();
        final WallLayout.Ground sol = (x, z) -> {
            final Terrain.Probe probe = Terrain.probe(level, x, z);
            return probe.loaded() && !probe.blocked() && (!libre.test(x, z) || pose(level, x, probe.ground(), z))
                     ? new Terrain.Probe(probe.ground(), true, probe.water(), true) : probe;
        };
        // A trunk or low leaves stop a walker as well
        final WallLayout.Ground degage = (x, z) -> {
            final Terrain.Probe probe = sol.at(x, z);
            return probe.loaded() && !probe.blocked() && encombre(level, x, probe.ground(), z) ? new Terrain.Probe(probe.ground(), true, probe.water(), true) : probe;
        };
        for (final WallLayout.Gate gate : layout.gates())
        {
            if (gate.status() != WallLayout.Status.OK)
            {
                continue;
            }
            final WallTrace.Point at = new WallTrace.Point(gate.x(), gate.z());
            final int[] u = {gate.ux(), gate.uz()};
            final int dehors = layout.dehors(at, u, gate.depth());
            for (final int side : new int[] {-1, 1})
            {
                final int n = portee(side, dehors);
                if (franchissable(at, u, gate.depth(), gate.floor(), side, n, degage, null))
                {
                    continue;
                }
                final List<Integer> rampe = rampe(at, u, gate.depth(), gate.floor(), side, n, sol);
                if (rampe == null || eauAuDessus(at, u, gate.depth(), side, rampe, sol))
                {
                    continue;
                }
                for (int k = 1; k <= n; k++)
                {
                    for (int along = -DEMI - 1; along <= DEMI + 1; along++)
                    {
                        final boolean talus = Math.abs(along) > DEMI;
                        final Terrain.Probe probe = probe(at, u, along, side * (gate.depth() + k), sol);
                        if (!probe.loaded() || probe.blocked() || probe.water() || talus && k > rampe.size())
                        {
                            continue;
                        }
                        // Beside the way, the bank steps down to it instead of standing sheer
                        final int cible = k > rampe.size() ? probe.ground() : talus ? Math.min(probe.ground(), rampe.get(k - 1) + 1) : rampe.get(k - 1);
                        final int x = at.x() + along * u[0] - side * (gate.depth() + k) * u[1];
                        final int z = at.z() + along * u[1] + side * (gate.depth() + k) * u[0];
                        colonne(level, steps, x, z, probe.ground(), cible, gate.index() * 2 + 1);
                    }
                }
            }
        }
        return steps;
    }

    /** Water beside the way, higher than it: digging would let it in. */
    private static boolean eauAuDessus(final WallTrace.Point at, final int[] u, final int depth, final int side, final List<Integer> rampe, final WallLayout.Ground sol)
    {
        for (int k = 1; k <= rampe.size() + 1; k++)
        {
            for (int along = -DEMI - 2; along <= DEMI + 2; along++)
            {
                final Terrain.Probe probe = probe(at, u, along, side * (depth + k), sol);
                if (probe.water() && probe.ground() > rampe.get(Math.min(k, rampe.size()) - 1))
                {
                    return true;
                }
            }
        }
        return false;
    }

    /**
     * Whether somebody put a block in what the site could dig or clear of this column. The probe alone does not tell: it
     * sees neither what stops no one (a torch, a sign, a carpet) nor what lies under the ground.
     */
    private static boolean pose(final LevelReader level, final int x, final int ground, final int z)
    {
        for (int y = dessus(level, x, ground, z); y > Math.max(ground - LIMITE, level.getMinBuildHeight()); y--)
        {
            final BlockPos pos = new BlockPos(x, y, z);
            final BlockState state = level.getBlockState(pos);
            if (!Terrain.natural(state) && !Terrain.clearable(level, pos, state))
            {
                return true;
            }
        }
        return false;
    }

    /** The highest block cleared in this column: two above the heightmap, which does not count the grass and flowers. */
    private static int dessus(final LevelReader level, final int x, final int ground, final int z)
    {
        return Math.max(ground, level.getHeight(Heightmap.Types.MOTION_BLOCKING, x, z)) + 2;
    }

    private static boolean encombre(final LevelReader level, final int x, final int ground, final int z)
    {
        for (int y = ground + 1; y <= ground + 2; y++)
        {
            final BlockPos pos = new BlockPos(x, y, z);
            if (!level.getBlockState(pos).getCollisionShape(level, pos).isEmpty() && !level.getBlockState(pos).is(Blocks.SNOW))
            {
                return true;
            }
        }
        return false;
    }

    /**
     * One column brought from {@code ground} to {@code cible}: dug or filled, its own soil back on top, and the tree that
     * stood on it gone.
     */
    private static void colonne(final LevelReader level, final List<WallBlocks.Step> steps, final int x, final int z, final int ground, final int cible, final int order)
    {
        if (cible != ground || encombre(level, x, ground, z))
        {
            for (int y = dessus(level, x, ground, z); y > cible; y--)
            {
                final BlockPos pos = new BlockPos(x, y, z);
                if (!level.getBlockState(pos).isAir())
                {
                    steps.add(new WallBlocks.Step(pos, Blocks.AIR.defaultBlockState(), order));
                }
            }
        }
        if (cible == ground)
        {
            return;
        }
        final BlockState surface = level.getBlockState(new BlockPos(x, ground, z));
        final boolean terre = surface.is(BlockTags.DIRT) || surface.is(Blocks.DIRT_PATH);
        for (int y = ground + 1; y < cible; y++)
        {
            steps.add(new WallBlocks.Step(new BlockPos(x, y, z), Blocks.DIRT.defaultBlockState(), order));
        }
        final BlockPos dessus = new BlockPos(x, cible, z);
        final BlockState la = level.getBlockState(dessus);
        if (terre)
        {
            steps.add(new WallBlocks.Step(dessus, Blocks.GRASS_BLOCK.defaultBlockState(), order));
        }
        else if (cible > ground)
        {
            steps.add(new WallBlocks.Step(dessus, surface, order));
        }
        else if (!Terrain.natural(la) || !la.getFluidState().isEmpty())
        {
            // A cave opened by the digging
            steps.add(new WallBlocks.Step(dessus, Blocks.DIRT.defaultBlockState(), order));
        }
    }
}
