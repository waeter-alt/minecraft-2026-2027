package fr.kodistan.interregne.cite.murailles;

import fr.kodistan.interregne.cite.CiteWalls.Opening;
import fr.kodistan.interregne.cite.build.Brush;
import fr.kodistan.interregne.cite.build.Canvas;
import fr.kodistan.interregne.cite.build.Palettes;
import fr.kodistan.interregne.cite.murailles.Rempart.Cote;
import net.minecraft.core.Direction;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;

import java.util.ArrayList;
import java.util.List;

/**
 * Stairs inside the thickness of a wall (mural stairs): a door in the city face opens on a lit passage that climbs along
 * the wall and comes out on the walk. Nothing is built in the city for them, so they fit anywhere along a wall.
 */
final class Escaliers
{
    private static final BlockState AIR = Blocks.AIR.defaultBlockState();

    /** A stair: its first step at s0, going toward dir (+1 or -1) for length steps from the street level ground. */
    record Run(double s0, int dir, int length, int ground, int bandLo, int bandHi)
    {
        /** Number of the step at s: -1 the entrance hall, 0 the first step, length - 1 the last; out of the run otherwise. */
        int step(final double s)
        {
            return dir > 0 ? (int) Math.floor(s - s0) : (int) Math.floor(s0 - s);
        }

        /** From the slice before the hall (see {@link #behindDoor}) to the last step. */
        boolean covers(final double s)
        {
            final int i = step(s);
            return i >= -2 && i < length;
        }
    }

    private Escaliers()
    {
    }

    static List<Run> runs(final Rempart r, final Cote w)
    {
        final List<Run> runs = new ArrayList<>();
        final int n = Math.max(1, (int) Math.round(w.seg.length / (w.outer ? 105 : 85)));
        final double half = w.thickness / 2.0;
        final int bandHi = 2;
        for (int i = 0; i < n; i++)
        {
            final double centre = w.seg.length * (i + 0.5) / n;
            final int dir = i % 2 == 0 ? 1 : -1;
            // The further shifts only serve a short wall crowded by a flank tower and a gate, which had no stair at all
            for (final double shift : new double[] {0, 6, -6, 12, -12, 18, -18, 24, -24, 30, -30, 36, -36, 42, -42})
            {
                final double s0 = Math.round(centre + shift);
                final double[] foot = w.at(s0 - dir, -half - 1.5);
                // On a terre-plein the door opens at the platform level, a few steps under the walk
                final int g = Math.max(r.ground.applyAsInt((int) Math.floor(foot[0]), (int) Math.floor(foot[1])), r.bank(w, s0 - dir));
                int length = 16;
                for (int k = 0; k < 4; k++)
                {
                    length = w.walkAt(s0 + dir * length) - g;
                }
                if (length < 3 || length > 28)
                {
                    continue;
                }
                final double a = Math.min(s0, s0 + dir * length) - 4;
                final double b = Math.max(s0, s0 + dir * length) + 4;
                if (a < 8 || b > w.seg.length - 8 || clash(r, w, a, b))
                {
                    continue;
                }
                runs.add(new Run(s0, dir, length, g, 1, bandHi));
                break;
            }
        }
        return runs;
    }

    private static boolean clash(final Rempart r, final Cote w, final double a, final double b)
    {
        for (final Opening o : w.seg.openings)
        {
            if (o.s() + o.half() + 3 > a && o.s() - o.half() - 3 < b)
            {
                return true;
            }
        }
        for (double s = a; s <= b; s += 2)
        {
            final double[] p = w.at(s, 0);
            if (r.roundAt((int) Math.floor(p[0]), (int) Math.floor(p[1]), 4) != null || Rempart.inGate(p[0], p[1], 3))
            {
                return true;
            }
        }
        return false;
    }

    static Run at(final List<Run> runs, final double s)
    {
        for (final Run run : runs)
        {
            if (run.covers(s))
            {
                return run;
            }
        }
        return null;
    }

    /** Whether the entrance door of a run is next to this s (the foot of the wall keeps clear there). */
    static boolean entrance(final List<Run> runs, final double s)
    {
        for (final Run run : runs)
        {
            if (Math.abs(s - (run.s0() - run.dir())) < 2.5)
            {
                return true;
            }
        }
        return false;
    }

    /** Whether the block one step into the wall from the door of the run is this one. */
    private static boolean behindDoor(final Cote w, final Run run, final int x, final int z)
    {
        final Direction in = w.out();
        final double dx = x - in.getStepX() + 0.5;
        final double dz = z - in.getStepZ() + 0.5;
        return (int) Math.floor(w.d(dx, dz) + w.thickness / 2.0) == 0 && run.step(w.s(dx, dz)) == -1;
    }

    /**
     * The hall behind the door: flat, with headroom, but never cut into the walk's floor: where the walk is only three
     * above the street the hall is two high, so the door does not stand under the open sky on both sides
     * (CiteDoorsTest.noDoubleEntry).
     */
    private static void hall(final Canvas c, final Run run, final int x, final int z, final int walk)
    {
        c.set(x, run.ground(), z, Palettes.PAVE.get());
        for (int y = run.ground() + 1; y <= Math.min(run.ground() + 3, walk - 1); y++)
        {
            c.set(x, y, z, AIR);
        }
    }

    private static Direction cardinal(final double dx, final double dz)
    {
        return Math.abs(dx) >= Math.abs(dz) ? (dx > 0 ? Direction.EAST : Direction.WEST) : (dz > 0 ? Direction.SOUTH : Direction.NORTH);
    }

    /**
     * Cuts the stair into a block column of the wall body.
     *
     * @return true when this block holds a part of the stair (so the furniture of the walk stays off it).
     */
    static boolean carve(final Canvas c, final Cote w, final Run run, final int x, final int z, final double s, final int k, final int walk)
    {
        final int i = run.step(s);
        final Direction up = cardinal(run.dir() * w.tx, run.dir() * w.tz);
        final Direction toCity = w.out(x, z).getOpposite();
        if (k == 0 && i == -1 && (int) Math.floor(w.d(x + 0.5 + toCity.getStepX(), z + 0.5 + toCity.getStepZ()) + w.thickness / 2.0) == 0)
        {
            // On a slanting wall the face layer can be two blocks deep here: only the one on the street gets the door, this
            // one is the hall behind it (two doors in a row, the inner one backwards: CiteDoorsTest)
            hall(c, run, x, z, walk);
            return true;
        }
        if (k == 0 && i == -1)
        {
            // The doorway in the city face: a door, a dressed lintel
            final int y = run.ground();
            c.set(x, y + 1, z, AIR);
            c.set(x, y + 2, z, AIR);
            c.set(x, y + 3, z, Pierre.course());
            Brush.door(c, x, y + 1, z, w.out(x, z).getOpposite(), Palettes.PORTE_SOMBRE, false);
            return false;
        }
        if ((i < -1 || k < run.bandLo() || k > run.bandHi()) && behindDoor(w, run, x, z))
        {
            // On a slanting wall the hall can touch the door only by a corner: the block straight behind the door is opened too
            c.set(x, run.ground(), z, Palettes.PAVE.get());
            c.set(x, run.ground() + 1, z, AIR);
            c.set(x, run.ground() + 2, z, AIR);
            return true;
        }
        if (i < -1 || k < run.bandLo() || k > run.bandHi())
        {
            return false;
        }
        if (i == -1)
        {
            hall(c, run, x, z, walk);
            return true;
        }
        final int y = run.ground() + 1 + i;
        for (int yy = y + 1; yy <= y + 3; yy++)
        {
            c.set(x, yy, z, AIR);
        }
        c.set(x, y, z, Blocks.STONE_BRICK_STAIRS.defaultBlockState().setValue(BlockStateProperties.HORIZONTAL_FACING, up));
        // A lantern in the vault now and then
        if (Math.floorMod(i, 5) == 2 && y + 4 <= walk && k == run.bandLo())
        {
            Brush.hangingLantern(c, x, y + 3, z);
        }
        return true;
    }
}
