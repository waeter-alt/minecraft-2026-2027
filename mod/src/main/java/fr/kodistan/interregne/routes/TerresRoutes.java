package fr.kodistan.interregne.routes;

import com.minecolonies.api.colony.IColony;
import com.minecolonies.api.colony.IColonyManager;
import com.minecolonies.api.colony.claim.IChunkClaimData;
import fr.kodistan.interregne.routes.plan.RoutePlan;
import fr.kodistan.interregne.walls.WallRegistry;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.ChunkPos;

import java.util.Map;

/**
 * Where a road may lie on the towns' lands. On the ground or on a deck, only on the stretch from the border to the gate of
 * a town it leads to: the town is one of its two ends, has a gate there, the cell is outside the wall's ring, and every
 * cell from it to that end is on the town's land too. A tunnel may run under any town.
 */
public final class TerresRoutes
{
    /** The town a column belongs to, 0 for nobody's land. */
    @FunctionalInterface
    public interface Terres
    {
        int de(int x, int z);
    }

    /** Whether a column lies inside a town's wall. */
    @FunctionalInterface
    public interface Enceinte
    {
        boolean contient(int x, int z);
    }

    /**
     * One end of a road.
     *
     * @param ville the town it leads to through a gate, 0 when there is none: the road then stays off every land
     */
    public record Bout(int ville, Enceinte enceinte)
    {
        public static final Bout LIBRE = new Bout(0, (x, z) -> false);
    }

    private TerresRoutes()
    {
    }

    /**
     * Per cell of a line, the town whose land it may lie on, 0 for none.
     */
    public static int[] permis(final int[] x, final int[] z, final Terres terres, final Bout a, final Bout b)
    {
        final int[] out = new int[x.length];
        for (int i = 0; i < x.length && a.ville() > 0 && terres.de(x[i], z[i]) == a.ville() && !a.enceinte().contient(x[i], z[i]); i++)
        {
            out[i] = a.ville();
        }
        for (int i = x.length - 1; i >= 0 && b.ville() > 0 && terres.de(x[i], z[i]) == b.ville() && !b.enceinte().contient(x[i], z[i]); i--)
        {
            out[i] = b.ville();
        }
        return out;
    }

    /**
     * Whether what is laid beside a cell may stand in this column: nobody's land, or that of the town the cell is let onto,
     * outside its wall.
     *
     * @param permis the cell's ({@link #permis})
     */
    static boolean admet(final Terres terres, final int x, final int z, final int permis, final Bout a, final Bout b)
    {
        final int ville = terres.de(x, z);
        return ville == 0 || ville == permis && !(a.ville() == ville && a.enceinte().contient(x, z)) && !(b.ville() == ville && b.enceinte().contient(x, z));
    }

    /**
     * The cells of a line that lie on a town's land against the rule.
     */
    public static boolean[] interdites(final int[] x, final int[] z, final byte[] mode, final Terres terres, final Bout a, final Bout b)
    {
        final int[] permis = permis(x, z, terres, a, b);
        final boolean[] out = new boolean[x.length];
        for (int i = 0; i < x.length; i++)
        {
            final int ville = terres.de(x[i], z[i]);
            out[i] = ville > 0 && ville != permis[i] && mode[i] != RoutePlan.TUNNEL;
        }
        return out;
    }

    /**
     * The lands of a level as MineColonies knows them, whether or not their chunks are loaded.
     */
    public static Terres terres(final ServerLevel level)
    {
        final Map<ChunkPos, IChunkClaimData> claims = IColonyManager.getInstance().getClaimData(level.dimension());
        return claims == null ? (x, z) -> 0 : (x, z) -> {
            final IChunkClaimData claim = claims.get(new ChunkPos(x >> 4, z >> 4));
            return claim == null ? 0 : Math.max(0, claim.getOwningColony());
        };
    }

    /**
     * @param gate the gate the road is hooked to there, -1 for none
     */
    public static Bout bout(final ServerLevel level, final int ville, final int gate)
    {
        final IColony colony = ville <= 0 || gate < 0 ? null : IColonyManager.getInstance().getColonyByWorld(ville, level);
        final WallRegistry.Wall wall = colony == null ? null : WallRegistry.get(level.getServer()).of(colony);
        if (wall == null || wall.gates().isEmpty())
        {
            return Bout.LIBRE;
        }
        final boolean ring = wall.closed() && wall.points().size() > 2;
        return new Bout(ville, (x, z) -> ring && RouteEnds.inside(wall.points(), x, z));
    }

    public static Bout bout(final ServerLevel level, final RouteEnds.End end)
    {
        return end == null ? Bout.LIBRE : bout(level, end.colony(), end.gate());
    }
}
