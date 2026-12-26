package fr.kodistan.interregne.routes;

import fr.kodistan.interregne.walls.Terrain;
import fr.kodistan.interregne.world.TreeFelling;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.tags.BlockTags;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;

/**
 * A path traced by hand, laid cell after cell along its centre line like a trade route is ({@link RouteSite} shows the works):
 * three columns across, each on the ground it finds when its turn comes, the air above it cleared and the natural trees on
 * it felled whole, down to the last leaf they held, giant mushrooms and wild bee nests with them. Nothing a player built is touched and nothing outside the colony is laid.
 */
public final class PathWork implements RouteWork
{
    private static final BlockState AIR = Blocks.AIR.defaultBlockState();
    private static final BlockState DIRT_PATH = Blocks.DIRT_PATH.defaultBlockState();
    private static final BlockState GRAVEL = Blocks.GRAVEL.defaultBlockState();
    /** Blocks over the ground kept clear for whoever walks it. */
    private static final int HEADROOM = 3;

    private final ServerLevel level;
    private final List<HandPath.Cell> line;
    private final HandPath.Claim claim;
    private final HandPath.Ground reader;
    /** Columns already laid: neighbouring cells of the line share their sides. */
    private final Set<Long> laid = new HashSet<>();

    public PathWork(final ServerLevel level, final List<HandPath.Cell> line, final HandPath.Claim claim, final HandPath.Ground reader)
    {
        this.level = level;
        this.line = line;
        this.claim = claim;
        this.reader = reader;
    }

    @Override
    public int cells()
    {
        return line.size();
    }

    @Override
    public BlockPos cell(final int i)
    {
        final HandPath.Cell cell = line.get(i);
        return new BlockPos(cell.x(), cell.ground(), cell.z());
    }

    @Override
    public List<RouteStep> slice(final int i)
    {
        final HandPath.Cell centre = line.get(i);
        final List<RouteStep> out = new ArrayList<>();
        final Set<Long> logs = new HashSet<>();
        final Set<Long> cleared = new HashSet<>();
        final Set<Long> hanging = new HashSet<>();
        final List<RouteStep> surface = new ArrayList<>();
        for (int dz = -HandPath.HALF_WIDTH; dz <= HandPath.HALF_WIDTH; dz++)
        {
            for (int dx = -HandPath.HALF_WIDTH; dx <= HandPath.HALF_WIDTH; dx++)
            {
                final int x = centre.x() + dx;
                final int z = centre.z() + dz;
                if (!laid.add(BlockPos.asLong(x, 0, z)))
                {
                    continue;
                }
                // The claim is read in the chunk (MineColonies): only once the probe knows it is loaded
                final Terrain.Probe probe = reader.at(x, z);
                if (!probe.loaded() || !claim.covers(x, z) || probe.water() || probe.blocked())
                {
                    continue;
                }
                final BlockPos ground = new BlockPos(x, probe.ground(), z);
                for (int h = 1; h <= HEADROOM; h++)
                {
                    final BlockPos above = ground.above(h);
                    final BlockState state = level.getBlockState(above);
                    if (state.isAir())
                    {
                        continue;
                    }
                    if (state.is(BlockTags.LOGS))
                    {
                        // A log without a natural crown is a player's post: never felled
                        if (Terrain.treeLog(level, above))
                        {
                            TreeFelling.trunk(level, above, logs);
                        }
                    }
                    else if (Terrain.clearable(level, above, state))
                    {
                        if (state.is(Blocks.MUSHROOM_STEM))
                        {
                            TreeFelling.mushroom(level, above, hanging);
                        }
                        out.add(new RouteStep(above, AIR));
                        if (state.is(BlockTags.LEAVES))
                        {
                            cleared.add(above.asLong());
                        }
                    }
                }
                final BlockState top = surfaceOf(level.getBlockState(ground));
                if (top != null)
                {
                    surface.add(new RouteStep(ground, top));
                }
            }
        }
        for (final long packed : logs)
        {
            out.add(new RouteStep(BlockPos.of(packed), AIR));
        }
        TreeFelling.nests(level, logs, hanging);
        for (final long packed : hanging)
        {
            out.add(new RouteStep(BlockPos.of(packed), AIR));
        }
        cleared.addAll(logs);
        final Set<Long> leaves = new HashSet<>();
        TreeFelling.unheld(level, cleared, leaves);
        for (final long packed : leaves)
        {
            out.add(new RouteStep(BlockPos.of(packed), AIR));
        }
        // The air is cleared before the surface goes down: a trodden path under a solid block turns back to dirt
        out.addAll(surface);
        return out;
    }

    /**
     * What the ground becomes: soil is trodden into a path, hard ground is covered with gravel, and what already walks like a
     * path (sand, gravel, ice, snow, an earlier path) is left as it is. Null for nothing to set.
     */
    private static BlockState surfaceOf(final BlockState ground)
    {
        if (ground.is(Blocks.DIRT_PATH) || ground.is(BlockTags.SAND) || ground.is(Blocks.GRAVEL) || ground.is(BlockTags.ICE) || ground.is(BlockTags.SNOW))
        {
            return null;
        }
        return ground.is(BlockTags.DIRT) ? DIRT_PATH : GRAVEL;
    }
}
