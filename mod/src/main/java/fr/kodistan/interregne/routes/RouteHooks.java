package fr.kodistan.interregne.routes;

import com.minecolonies.api.colony.IColony;
import fr.kodistan.interregne.walls.WallLayout;
import fr.kodistan.interregne.walls.WallRegistry;
import fr.kodistan.interregne.walls.WallTrace;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import org.jetbrains.annotations.Nullable;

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

    /** Cells kept in mind past the threshold of a gate: through the wall, and as far as a tower is moved off a road. */
    static final int PASSAGE = 12;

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
            final int far = hook.first() ? cells[0].length - 1 : 0;
            final BlockPos toward = new BlockPos(cells[0][far], hook.at().getY(), cells[1][far]);
            final RouteEnds.End target = RouteEnds.of(level, colony, hook.at(), toward);
            final boolean dedans = wall.closed() && wall.points().size() > 2 && RouteEnds.inside(wall.points(), hook.at().getX(), hook.at().getZ());
            if (through != null || meme(target, hook))
            {
                final int gate = through != null ? through.index() : target.gate();
                registry.rehook(hook, colony.getID(), gate);
                if (!dedans && gate == target.gate())
                {
                    registry.passage(hook.road(), hook.first(), ouverture(level, target));
                }
                changed = true;
                continue;
            }
            if (dedans)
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

    /**
     * The cells through the gate a road's end stops at ({@link RouteRegistry#passage}): another road's when it already goes
     * through there, else straight in. Null at a gate the player drew, which stands without any road.
     */
    @Nullable
    static int[] ouverture(final ServerLevel level, final RouteEnds.End bout)
    {
        final WallTrace.Point gate = automatique(level, bout);
        if (gate == null)
        {
            return null;
        }
        final int[] deja = RouteRegistry.get(level.getServer()).passage(gate.x(), gate.z());
        if (deja != null)
        {
            return deja;
        }
        final int[] out = new int[2 * PASSAGE];
        for (int k = 1; k <= PASSAGE; k++)
        {
            out[2 * k - 2] = bout.lead().x() - k * bout.lead().nx();
            out[2 * k - 1] = bout.lead().z() - k * bout.lead().nz();
        }
        return out;
    }

    /** The gate this end stops at when the wall only has it for its roads, null otherwise. */
    @Nullable
    static WallTrace.Point automatique(final ServerLevel level, final RouteEnds.End bout)
    {
        final WallRegistry.Wall wall = bout.gate() < 0 || bout.lead() == null ? null : RouteEnds.mur(level, bout);
        if (wall == null)
        {
            return null;
        }
        // An end's gate number is a place along the wall, not one in its list of gates
        final WallTrace.Point seuil = new WallTrace.Point(bout.lead().x(), bout.lead().z());
        final WallTrace.Point gate = wall.gates().stream().min(java.util.Comparator.comparingInt(seuil::distanceSq)).orElse(null);
        return gate == null || wall.userGates().contains(gate) ? null : gate;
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
