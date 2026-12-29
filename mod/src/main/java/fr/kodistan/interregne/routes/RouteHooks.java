package fr.kodistan.interregne.routes;

import com.minecolonies.api.colony.IColony;
import fr.kodistan.interregne.walls.WallLayout;
import fr.kodistan.interregne.walls.WallRegistry;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;

/**
 * Keeps the roads hooked to a colony's gates when its wall changes (rebuilt larger, moved, or put up where the road
 * used to stop at the edge of its land).
 */
public final class RouteHooks
{
    /** A road passing this close to a gate goes through it. */
    private static final int THROUGH = 3;
    /** A new end this close to the old one needs no connector. */
    private static final int SAME = 2;

    private RouteHooks()
    {
    }

    /**
     * Once a wall is built: a road the new trace crosses goes through the gate set there, and {@link TerresVeille} takes out
     * its stretch inside the wall. A road whose end no longer meets a gate gets a short connector to the nearest one.
     */
    public static void onWallBuilt(final ServerLevel level, final IColony colony, final WallLayout layout)
    {
        final RouteRegistry registry = RouteRegistry.get(level.getServer());
        final WallRegistry.Wall wall = WallRegistry.get(level.getServer()).of(colony);
        if (wall == null || layout.gates().isEmpty())
        {
            return;
        }
        boolean changed = false;
        for (final RouteRegistry.Hook hook : registry.hooks(colony.getID()))
        {
            final int[][] cells = registry.cells(hook.road());
            final WallLayout.Gate through = through(layout, cells);
            if (through != null)
            {
                registry.rehook(hook, colony.getID(), through.index());
                changed = true;
                continue;
            }
            final int far = hook.first() ? cells[0].length - 1 : 0;
            final BlockPos toward = new BlockPos(cells[0][far], hook.at().getY(), cells[1][far]);
            final RouteEnds.End target = RouteEnds.of(level, colony, hook.at(), toward);
            if (meme(target, hook))
            {
                registry.rehook(hook, colony.getID(), target.gate());
                changed = true;
                continue;
            }
            if (wall.closed() && wall.points().size() > 2 && RouteEnds.inside(wall.points(), hook.at().getX(), hook.at().getZ()))
            {
                // The road stops inside the new ring without crossing it: TerresVeille draws it back
                continue;
            }
            TerresVeille.versPorte(level, hook.road(), hook.first());
        }
        if (changed)
        {
            registry.broadcast();
        }
    }

    static boolean meme(final RouteEnds.End target, final RouteRegistry.Hook hook)
    {
        return Math.abs(target.at().getX() - hook.at().getX()) <= SAME && Math.abs(target.at().getZ() - hook.at().getZ()) <= SAME;
    }

    private static WallLayout.Gate through(final WallLayout layout, final int[][] cells)
    {
        for (final WallLayout.Gate gate : layout.gates())
        {
            for (int i = 0; i < cells[0].length; i++)
            {
                if (Math.abs(cells[0][i] - gate.x()) <= THROUGH && Math.abs(cells[1][i] - gate.z()) <= THROUGH)
                {
                    return gate;
                }
            }
        }
        return null;
    }
}
