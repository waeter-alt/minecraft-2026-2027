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
 * a flight of grey stone brick in half blocks over the band, and on each side of it, where the street now stands above the ground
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
        // The feet of the piers of the gate tower: the tower's own blocks, left alone
        final LongOpenHashSet piers = new LongOpenHashSet();
        for (final int[] cell : seuil.cells())
        {
            band.add(key(cell[0], cell[1]));
            final Rempart.CityGate gate = rempart.cityGateAt(cell[0], cell[1]);
            if (gate != null && !PortesDeVille.inPassage(gate, gate.cote().s(cell[0] + 0.5, cell[1] + 0.5)))
            {
                piers.add(key(cell[0], cell[1]));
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
        // The walking surface of the threshold: the band, and the paved banks of a square, each at the top of its column
        final Long2IntOpenHashMap tops = new Long2IntOpenHashMap();
        tops.defaultReturnValue(Integer.MIN_VALUE);
        for (final int[] cell : seuil.cells())
        {
            if (!piers.contains(key(cell[0], cell[1])))
            {
                tops.put(key(cell[0], cell[1]), grid.level(cell[0], cell[1]));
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
                tops.put(e.getLongKey(), top);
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
        // The flight, in half blocks (capture 09, round 1 of B2a): on a wall askew the rows of a stair are rasterised steps, and
        // a cardinal stair on such an edge showed its flank to whoever walked across it, who had to jump. A cell beside a
        // higher one takes a slab on top, so every step between side neighbours is half a block whichever way one walks (two
        // side neighbours are at most a row apart, and a level of the flight is at least two rows deep: no cell has both a
        // higher and a lower one, a stair is kept for that case all the same). Under the vault of the gate nothing may stand
        // on the street, so the riser there stays a stair. The whole flight is in grey stone brick, the top and the foot keep
        // the street's paving.
        for (final Long2IntOpenHashMap.Entry e : tops.long2IntEntrySet())
        {
            final int x = BlockPos.getX(e.getLongKey());
            final int z = BlockPos.getZ(e.getLongKey());
            final int h = e.getIntValue();
            Direction up = null;
            boolean lower = false;
            for (final Direction d : Direction.Plane.HORIZONTAL)
            {
                final int n = topAt(grid, tops, piers, x + d.getStepX(), z + d.getStepZ());
                if (n == Integer.MIN_VALUE)
                {
                    continue;
                }
                if (n > h && up == null)
                {
                    up = d;
                }
                else if (n < h)
                {
                    lower = true;
                }
            }
            final boolean higher = up != null;
            final boolean inside = band.contains(e.getLongKey()) && h > seuil.low() && h < seuil.high();
            if (!higher && !lower && !inside)
            {
                continue;
            }
            c.set(x, h, z, Blocks.STONE_BRICKS.defaultBlockState());
            // Under the vault nothing may stand on the street (PortesDeVilleTest): the riser stays a stair there
            final boolean vault = rempart.cityGateAt(x, z) != null;
            if (higher && !lower && !vault)
            {
                c.set(x, h + 1, z, Blocks.STONE_BRICK_SLAB.defaultBlockState());
            }
            else if (higher)
            {
                c.set(x, h, z, Blocks.STONE_BRICK_STAIRS.defaultBlockState().setValue(StairBlock.FACING, up));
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
        coping(c, plan, grid, terrain, rempart, band);
    }

    /** How far from the band the edges of the terraces get a coping. */
    public static final int COPING_REACH = 16;

    /**
     * The edges of the terraces round a threshold: the generator walls a step of two blocks or more of the city's ground and
     * leaves a grass block on top, whose dirt side showed above the masonry all along the square (capture 09). Within
     * {@link #COPING_REACH} of the band, that edge block becomes the coping of the wall below it.
     */
    private static void coping(final Canvas c, final CitePlan plan, final Grid grid, final CiteTerrain terrain, final Rempart rempart, final LongOpenHashSet band)
    {
        final LongOpenHashSet near = new LongOpenHashSet();
        for (final long k : band)
        {
            final int bx = BlockPos.getX(k);
            final int bz = BlockPos.getZ(k);
            for (int dx = -COPING_REACH; dx <= COPING_REACH; dx++)
            {
                for (int dz = -COPING_REACH; dz <= COPING_REACH; dz++)
                {
                    near.add(key(bx + dx, bz + dz));
                }
            }
        }
        for (final long k : near)
        {
            final int x = BlockPos.getX(k);
            final int z = BlockPos.getZ(k);
            final CiteTerrain.Surface surface = terrain.surface(x, z);
            if ((surface != CiteTerrain.Surface.CITY && surface != CiteTerrain.Surface.PLATFORM) || grid.level(x, z) != Integer.MIN_VALUE || !free(plan, grid, rempart, x, z))
            {
                continue;
            }
            final int g = terrain.ground(x, z);
            int lowest = g;
            for (final Direction d : Direction.Plane.HORIZONTAL)
            {
                lowest = Math.min(lowest, terrain.ground(x + d.getStepX(), z + d.getStepZ()));
            }
            if (g - lowest >= 2)
            {
                c.set(x, g, z, Palettes.PIERRE_CHAINE.get());
            }
        }
    }

    /** The top of a walking column round a threshold: the flight's own, the street's, or none (a pier, the bare ground). */
    private static int topAt(final Grid grid, final Long2IntOpenHashMap tops, final LongOpenHashSet piers, final int x, final int z)
    {
        final long k = key(x, z);
        if (tops.containsKey(k))
        {
            return tops.get(k);
        }
        return piers.contains(k) ? Integer.MIN_VALUE : grid.level(x, z);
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
