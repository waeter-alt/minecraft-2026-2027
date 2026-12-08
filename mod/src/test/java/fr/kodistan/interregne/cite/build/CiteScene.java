package fr.kodistan.interregne.cite.build;

import fr.kodistan.interregne.cite.CitePlan;
import fr.kodistan.interregne.cite.CiteTerrain;
import fr.kodistan.interregne.cite.CiteWalls;
import fr.kodistan.interregne.cite.build.CiteRegistry.Job;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.level.EmptyBlockGetter;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.shapes.VoxelShape;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/**
 * The whole city in memory: every job's canvas plus the terrain and the rampart model, so that "is this block solid" has
 * one answer for the camera tests. A pose checked against a single building's canvas ends inside the wall or the tower
 * next to it; checked against the scene it cannot.
 */
public final class CiteScene
{
    public record Part(Job job, MemoryCanvas canvas, int[] bounds)
    {
    }

    public final CitePlan plan;
    public final CiteTerrain terrain;
    public final CiteWalls walls;
    public final List<Part> parts = new ArrayList<>();

    private static CiteScene instance;

    public static synchronized CiteScene get()
    {
        if (instance == null)
        {
            instance = new CiteScene();
        }
        return instance;
    }

    private CiteScene()
    {
        plan = CitePlan.load();
        terrain = new CiteTerrain(plan);
        walls = new CiteWalls(plan, terrain);
        for (final Job job : CiteRegistry.get().allJobs(plan))
        {
            final MemoryCanvas canvas = job.build(plan, terrain);
            final int[] b = canvas.bounds();
            if (b != null)
            {
                parts.add(new Part(job, canvas, b));
            }
        }
    }

    public Part part(final String jobName)
    {
        for (final Part p : parts)
        {
            if (p.job().name().equals(jobName))
            {
                return p;
            }
        }
        return null;
    }

    /** Whether a camera or a body would be stopped by this block. */
    public boolean solid(final int x, final int y, final int z)
    {
        return solidState(x, y, z) != null;
    }

    /** The blocking block at this cell, or null when the cell is free. */
    public BlockState solidState(final int x, final int y, final int z)
    {
        boolean drawnAir = false;
        for (final Part p : parts)
        {
            final int[] b = p.bounds();
            if (x < b[0] || x > b[3] || y < b[1] || y > b[4] || z < b[2] || z > b[5])
            {
                continue;
            }
            final MemoryCanvas c = p.canvas();
            if (c.drawn(x, y, z))
            {
                final BlockState s = c.get(x, y, z);
                if (!s.isAir() && s.canOcclude())
                {
                    return s;
                }
                drawnAir |= s.isAir();
            }
        }
        if (drawnAir)
        {
            // A building that cleared this cell: the terrain under it is not in the way either
            return null;
        }
        final int g = terrain.ground(x, z);
        if (y <= g)
        {
            return net.minecraft.world.level.block.Blocks.GRASS_BLOCK.defaultBlockState();
        }
        if (walls.near(x, z))
        {
            final CiteWalls.Column col = walls.column(x, z);
            if (col != null && y <= col.top())
            {
                return col.passage() <= 0 || y > g + col.passage() ? net.minecraft.world.level.block.Blocks.STONE_BRICKS.defaultBlockState() : null;
            }
        }
        return null;
    }

    public boolean free(final int x, final int y, final int z)
    {
        return !solid(x, y, z);
    }

    private Map<Long, List<Part>> index;

    /** The parts whose bounds cross this 16×16 column, so a walk over the whole city does not test every part per cell. */
    private synchronized List<Part> partsAt(final int x, final int z)
    {
        if (index == null)
        {
            index = new HashMap<>();
            for (final Part p : parts)
            {
                final int[] b = p.bounds();
                for (int cx = b[0] >> 4; cx <= b[3] >> 4; cx++)
                {
                    for (int cz = b[2] >> 4; cz <= b[5] >> 4; cz++)
                    {
                        index.computeIfAbsent(columnKey(cx, cz), k -> new ArrayList<>()).add(p);
                    }
                }
            }
        }
        return index.getOrDefault(columnKey(x >> 4, z >> 4), List.of());
    }

    private static long columnKey(final int cx, final int cz)
    {
        return ((long) cx << 32) ^ (cz & 0xffffffffL);
    }

    /**
     * How high a body stands on this cell: the top of the block's collision shape (0 when it has none, 1 for a full block,
     * 0.5 for a slab, 0.0625 for a carpet). Unlike {@link #solid}, fences, walls, lantern posts, leaves and pots count: they
     * do not hide the view but they stop a walker. Several parts on one cell: the highest wins; a cell a part cleared to
     * air has no terrain either, as in {@link #solidState}.
     */
    public double collision(final int x, final int y, final int z)
    {
        double top = 0;
        boolean drawn = false;
        boolean drawnAir = false;
        for (final Part p : partsAt(x, z))
        {
            final int[] b = p.bounds();
            if (x < b[0] || x > b[3] || y < b[1] || y > b[4] || z < b[2] || z > b[5] || !p.canvas().drawn(x, y, z))
            {
                continue;
            }
            final BlockState s = p.canvas().get(x, y, z);
            if (s.isAir())
            {
                drawnAir = true;
                continue;
            }
            drawn = true;
            final VoxelShape shape = s.getCollisionShape(EmptyBlockGetter.INSTANCE, BlockPos.ZERO);
            top = Math.max(top, shape.isEmpty() ? 0 : shape.max(Direction.Axis.Y));
        }
        if (drawn || drawnAir)
        {
            return top;
        }
        final int g = terrain.ground(x, z);
        if (y <= g)
        {
            return 1;
        }
        if (walls.near(x, z))
        {
            final CiteWalls.Column col = walls.column(x, z);
            if (col != null && y <= col.top() && (col.passage() <= 0 || y > g + col.passage()))
            {
                return 1;
            }
        }
        return 0;
    }

    /** The block drawn here (the highest-collision one when parts overlap), or null when nothing is drawn. */
    public BlockState drawnState(final int x, final int y, final int z)
    {
        BlockState best = null;
        double top = -1;
        for (final Part p : partsAt(x, z))
        {
            final int[] b = p.bounds();
            if (x < b[0] || x > b[3] || y < b[1] || y > b[4] || z < b[2] || z > b[5] || !p.canvas().drawn(x, y, z))
            {
                continue;
            }
            final BlockState s = p.canvas().get(x, y, z);
            final VoxelShape shape = s.getCollisionShape(EmptyBlockGetter.INSTANCE, BlockPos.ZERO);
            final double h = shape.isEmpty() ? 0 : shape.max(Direction.Axis.Y);
            if (best == null || h > top || (best.isAir() && !s.isAir()))
            {
                best = s;
                top = h;
            }
        }
        return best;
    }

    /** Whether this cell holds water or lava (a drawn canal, or the river outside the walls). */
    public boolean fluid(final int x, final int y, final int z)
    {
        for (final Part p : partsAt(x, z))
        {
            final int[] b = p.bounds();
            if (x < b[0] || x > b[3] || y < b[1] || y > b[4] || z < b[2] || z > b[5] || !p.canvas().drawn(x, y, z))
            {
                continue;
            }
            if (!p.canvas().get(x, y, z).getFluidState().isEmpty())
            {
                return true;
            }
        }
        final int w = terrain.water(x, z);
        return w != Integer.MIN_VALUE && y > terrain.ground(x, z) && y <= w;
    }

    /** How far, in blocks, a ray from the eye goes before it meets something (capped). */
    public double rayLength(final double ex, final double ey, final double ez, final double yaw, final double pitch, final double max)
    {
        final double cp = Math.cos(Math.toRadians(pitch));
        final double dx = -Math.sin(Math.toRadians(yaw)) * cp;
        final double dy = -Math.sin(Math.toRadians(pitch));
        final double dz = Math.cos(Math.toRadians(yaw)) * cp;
        for (double t = 0.5; t < max; t += 0.5)
        {
            if (solid((int) Math.floor(ex + dx * t), (int) Math.floor(ey + dy * t), (int) Math.floor(ez + dz * t)))
            {
                return t;
            }
        }
        return max;
    }

    /** The block a ray from the eye meets first within max blocks, or null. */
    public BlockState rayHit(final double ex, final double ey, final double ez, final double yaw, final double pitch, final double max)
    {
        final double cp = Math.cos(Math.toRadians(pitch));
        final double dx = -Math.sin(Math.toRadians(yaw)) * cp;
        final double dy = -Math.sin(Math.toRadians(pitch));
        final double dz = Math.cos(Math.toRadians(yaw)) * cp;
        for (double t = 0.5; t < max; t += 0.5)
        {
            final BlockState s = solidState((int) Math.floor(ex + dx * t), (int) Math.floor(ey + dy * t), (int) Math.floor(ez + dz * t));
            if (s != null)
            {
                return s;
            }
        }
        return null;
    }

    /** True when the segment from the eye to the target crosses no solid block (the last block before the target is ignored). */
    public boolean sees(final double ex, final double ey, final double ez, final double tx, final double ty, final double tz)
    {
        return sees(ex, ey, ez, tx, ty, tz, 0.75);
    }

    /** Same, ignoring the last {@code skip} blocks: the target itself (a pillar, a statue) may be solid. */
    public boolean sees(final double ex, final double ey, final double ez, final double tx, final double ty, final double tz, final double skip)
    {
        final double len = Math.sqrt((tx - ex) * (tx - ex) + (ty - ey) * (ty - ey) + (tz - ez) * (tz - ez));
        final int n = (int) (len * 4);
        for (int i = 1; i < n - skip * 4; i++)
        {
            final double t = (double) i / n;
            if (blocks(ex + (tx - ex) * t, ey + (ty - ey) * t, ez + (tz - ez) * t))
            {
                return false;
            }
        }
        return true;
    }

    /** Whether this very point is inside a block's collision shape (a counter's bottom slab does not hide a face above it). */
    public boolean blocks(final double px, final double py, final double pz)
    {
        final int x = (int) Math.floor(px);
        final int y = (int) Math.floor(py);
        final int z = (int) Math.floor(pz);
        final BlockState s = solidState(x, y, z);
        if (s == null)
        {
            return false;
        }
        if (s.is(net.minecraft.world.level.block.Blocks.GRASS_BLOCK))
        {
            return true;
        }
        final double fx = px - x;
        final double fy = py - y;
        final double fz = pz - z;
        for (final net.minecraft.world.phys.AABB box : s.getCollisionShape(net.minecraft.world.level.EmptyBlockGetter.INSTANCE, net.minecraft.core.BlockPos.ZERO).toAabbs())
        {
            if (box.contains(fx, fy, fz))
            {
                return true;
            }
        }
        return false;
    }

    /** A camera cell: the eye cell and a one-block margin around it are free, so the near plane cuts into nothing. */
    public boolean roomyEye(final double ex, final double ey, final double ez)
    {
        final int x = (int) Math.floor(ex);
        final int y = (int) Math.floor(ey);
        final int z = (int) Math.floor(ez);
        for (int dx = -1; dx <= 1; dx++)
        {
            for (int dy = -1; dy <= 1; dy++)
            {
                for (int dz = -1; dz <= 1; dz++)
                {
                    if (solid(x + dx, y + dy, z + dz))
                    {
                        return false;
                    }
                }
            }
        }
        return true;
    }
}
