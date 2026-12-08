package fr.kodistan.interregne.cite.rues;

import fr.kodistan.interregne.cite.CitePlan;
import fr.kodistan.interregne.cite.CitePlan.Element;
import fr.kodistan.interregne.cite.CiteTerrain;
import fr.kodistan.interregne.cite.build.Brush;
import fr.kodistan.interregne.cite.build.Canvas;
import fr.kodistan.interregne.cite.build.CiteStructure;
import fr.kodistan.interregne.cite.build.Palettes;
import fr.kodistan.interregne.cite.build.Site;
import fr.kodistan.interregne.cite.murailles.PortesDeVille;
import fr.kodistan.interregne.cite.murailles.Rempart;
import fr.kodistan.interregne.cite.rues.Rues.Grid;
import fr.kodistan.interregne.cite.rues.Rues.Seuil;
import it.unimi.dsi.fastutil.longs.Long2IntOpenHashMap;
import it.unimi.dsi.fastutil.longs.LongOpenHashSet;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.StairBlock;

/**
 * Dresses the thresholds of the inner walls' passages, whose heights {@link Rues} has already laid (conception B2a §4.2):
 * the same stone stair on every riser of the band, and on each side of it, where the street now stands above the ground
 * beside it, a bank that comes down a block per block over three blocks (paved steps on a square, grass elsewhere), or a
 * retaining wall with its coping where three blocks are not enough. Never changes the street's own heights, never digs,
 * never builds on a wall, a gate tower, a reserved way or another structure's ground.
 */
public final class Seuils implements CiteStructure
{
    public static final String ID = "seuils";

    /** How far a bank reaches out from the street before it meets the ground. */
    public static final int BANK = 3;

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
        final Grid grid = Rues.grid(plan);
        final CiteTerrain terrain = new CiteTerrain(plan);
        final Rempart rempart = Rempart.of(site);
        final Canvas c = site.planCanvas();
        final long seed = site.seed();
        for (final Seuil seuil : grid.seuils)
        {
            if (seuil.laid())
            {
                dress(c, plan, grid, terrain, rempart, seuil, seed);
            }
        }
    }

    private static long key(final int x, final int z)
    {
        return BlockPos.asLong(x, 0, z);
    }

    private static void dress(final Canvas c, final CitePlan plan, final Grid grid, final CiteTerrain terrain, final Rempart rempart, final Seuil seuil, final long seed)
    {
        final LongOpenHashSet band = new LongOpenHashSet();
        for (final int[] cell : seuil.cells())
        {
            band.add(key(cell[0], cell[1]));
        }
        // Risers: one kind of stair across the whole width, climbing away from the lower cell
        for (final int[] cell : seuil.cells())
        {
            final Rempart.CityGate gate = rempart.cityGateAt(cell[0], cell[1]);
            if (gate != null && !PortesDeVille.inPassage(gate, gate.cote().s(cell[0] + 0.5, cell[1] + 0.5)))
            {
                // The foot of a pier of the gate tower
                continue;
            }
            final int h = grid.level(cell[0], cell[1]);
            for (final Direction d : Direction.Plane.HORIZONTAL)
            {
                final int nx = cell[0] + d.getStepX();
                final int nz = cell[1] + d.getStepZ();
                if (band.contains(key(nx, nz)) && grid.level(nx, nz) == h - 1)
                {
                    footing(c, terrain, seed, cell[0], h, cell[1]);
                    c.set(cell[0], h, cell[1], Blocks.STONE_BRICK_STAIRS.defaultBlockState().setValue(StairBlock.FACING, d.getOpposite()));
                    break;
                }
            }
        }
        // The banks: for every cell beside the band, the height it must come up to (the highest any neighbour asks)
        final Long2IntOpenHashMap raise = new Long2IntOpenHashMap();
        raise.defaultReturnValue(Integer.MIN_VALUE);
        final Long2IntOpenHashMap walls = new Long2IntOpenHashMap();
        walls.defaultReturnValue(Integer.MIN_VALUE);
        for (final int[] cell : seuil.cells())
        {
            final int h = grid.level(cell[0], cell[1]);
            for (final Direction d : Direction.Plane.HORIZONTAL)
            {
                final int nx = cell[0] + d.getStepX();
                final int nz = cell[1] + d.getStepZ();
                if (band.contains(key(nx, nz)) || !free(plan, grid, rempart, nx, nz))
                {
                    continue;
                }
                final int step = h - surface(grid, terrain, nx, nz);
                if (step <= 1)
                {
                    continue;
                }
                if (step > BANK + 1)
                {
                    // Too high for a bank: a retaining wall up to the street, a coping above it
                    walls.put(key(nx, nz), Math.max(walls.get(key(nx, nz)), h));
                    continue;
                }
                for (int j = 1; j <= BANK; j++)
                {
                    final int qx = cell[0] + d.getStepX() * j;
                    final int qz = cell[1] + d.getStepZ() * j;
                    if (band.contains(key(qx, qz)) || !free(plan, grid, rempart, qx, qz) || h - j <= surface(grid, terrain, qx, qz))
                    {
                        break;
                    }
                    raise.put(key(qx, qz), Math.max(raise.get(key(qx, qz)), h - j));
                }
            }
        }
        for (final Long2IntOpenHashMap.Entry e : raise.long2IntEntrySet())
        {
            final int x = BlockPos.getX(e.getLongKey());
            final int z = BlockPos.getZ(e.getLongKey());
            if (walls.containsKey(e.getLongKey()))
            {
                continue;
            }
            final int top = e.getIntValue();
            final int from = surface(grid, terrain, x, z);
            final boolean paved = grid.paved(x, z);
            footing(c, terrain, seed, x, from + 1, z);
            for (int y = from + 1; y < top; y++)
            {
                c.set(x, y, z, paved ? Palettes.PIERRE.get() : Blocks.DIRT.defaultBlockState());
            }
            if (paved)
            {
                c.set(x, top, z, Palettes.PAVE.get());
                // A paved bank is a flight of its own: a stair where the next cell out is a block lower
                for (final Direction d : Direction.Plane.HORIZONTAL)
                {
                    final int nx = x + d.getStepX();
                    final int nz = z + d.getStepZ();
                    final int next = raise.containsKey(key(nx, nz)) ? raise.get(key(nx, nz)) : band.contains(key(nx, nz)) ? Integer.MIN_VALUE : surface(grid, terrain, nx, nz);
                    if (next == top - 1)
                    {
                        c.set(x, top, z, Blocks.STONE_BRICK_STAIRS.defaultBlockState().setValue(StairBlock.FACING, d.getOpposite()));
                        break;
                    }
                }
            }
            else
            {
                c.set(x, top, z, Blocks.GRASS_BLOCK.defaultBlockState());
                if (Brush.noise(seed, x, top, z) < 0.2 && !plan.clearance().reservedNear(x, z, 1))
                {
                    c.set(x, top + 1, z, Brush.flower(seed, x, top + 1, z));
                }
            }
        }
        for (final Long2IntOpenHashMap.Entry e : walls.long2IntEntrySet())
        {
            final int x = BlockPos.getX(e.getLongKey());
            final int z = BlockPos.getZ(e.getLongKey());
            final int top = e.getIntValue();
            final int from = surface(grid, terrain, x, z);
            footing(c, terrain, seed, x, from, z);
            for (int y = from; y <= top; y++)
            {
                c.set(x, y, z, y == from ? Palettes.PIERRE_USEE.get() : y == top ? Palettes.PIERRE_CHAINE.get() : Palettes.PIERRE.get());
            }
            c.set(x, top + 1, z, Blocks.STONE_BRICK_WALL.defaultBlockState());
        }
    }

    /**
     * The fill under a block of the threshold, from the terrain up to just below {@code below}: the same stone as the
     * raised street's ({@link Rues}), so a step on a street that Rues lifted stands on this structure's own blocks too.
     */
    private static void footing(final Canvas c, final CiteTerrain terrain, final long seed, final int x, final int below, final int z)
    {
        for (int y = terrain.ground(x, z) + 1; y < below; y++)
        {
            c.set(x, y, z, Brush.noise(seed, x, y, z) < 0.2 ? Palettes.PIERRE_USEE.get() : Palettes.PIERRE.get());
        }
    }

    /** The top of a column beside a threshold, before it is dressed: the street's paving, or the terrain. */
    private static int surface(final Grid grid, final CiteTerrain terrain, final int x, final int z)
    {
        final int level = grid.level(x, z);
        return level != Integer.MIN_VALUE ? level : terrain.ground(x, z);
    }

    /**
     * Whether a bank may be built on this cell: a street cell, or bare ground no structure of the plan stands on, never on a
     * canal, a reserved way, a wall, a tower or a gate tower.
     */
    private static boolean free(final CitePlan plan, final Grid grid, final Rempart rempart, final int x, final int z)
    {
        if (grid.canal(x, z) || plan.clearance().reserved(x, z) || rempart.roundAt(x, z, 0.5) != null || rempart.cityGateAt(x, z) != null)
        {
            return false;
        }
        for (final Rempart.Cote w : rempart.cotes)
        {
            final double s = w.s(x + 0.5, z + 0.5);
            if (s >= -1 && s <= w.seg.length + 1 && Math.abs(w.d(x + 0.5, z + 0.5)) < w.thickness / 2.0 + 1)
            {
                return false;
            }
        }
        if (grid.paved(x, z))
        {
            return true;
        }
        if (grid.level(x, z) != Integer.MIN_VALUE)
        {
            return false;
        }
        for (final Element e : plan.elements)
        {
            if (e.shape().contains(x + 0.5, z + 0.5) && !e.kind().equals("zone_libre"))
            {
                return false;
            }
        }
        return true;
    }
}
