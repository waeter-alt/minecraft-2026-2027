package fr.kodistan.interregne.walls;

import fr.kodistan.interregne.economy.RegionalTreasury;
import it.unimi.dsi.fastutil.longs.Long2IntOpenHashMap;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;

import java.util.Map;

/**
 * What the standing walls of a level hold, for whoever gives ground back or lays some: the columns of their blocks, and the way
 * in and out of their gates, as far as {@link WallApproach} makes sure of it. Past that, the ground may rise or fall one block
 * a row, so that nobody walks out of a gate into a cliff.
 */
public final class WallFootprint
{
    private static final int TALUS = 8;

    /** By column, the lowest block the wall set there. */
    private final Long2IntOpenHashMap murs = new Long2IntOpenHashMap();
    /** By column, the gate's floor plus 2048, times 16, plus how far the ground may stray from it. */
    private final Long2IntOpenHashMap abords = new Long2IntOpenHashMap();

    private WallFootprint()
    {
        murs.defaultReturnValue(Integer.MAX_VALUE);
        abords.defaultReturnValue(-1);
    }

    static WallFootprint of(final ServerLevel level, final Map<String, WallRegistry.Wall> walls)
    {
        final WallFootprint out = new WallFootprint();
        final String ici = RegionalTreasury.keyOf(level.dimension(), 0);
        walls.forEach((key, wall) -> {
            if (!key.startsWith(ici.substring(0, ici.length() - 1)))
            {
                return;
            }
            for (final long packed : wall.placed())
            {
                final long column = BlockPos.asLong(BlockPos.getX(packed), 0, BlockPos.getZ(packed));
                out.murs.put(column, Math.min(out.murs.get(column), BlockPos.getY(packed)));
            }
            final HersesData.Ville ville = HersesData.get(level.getServer()).villes().get(key);
            if (ville != null)
            {
                final int depth = WallLevels.of(wall.level()).thickness() / 2 + 1;
                ville.herses.forEach(herse -> out.abords(herse, depth, wall.closed()));
            }
        });
        return out;
    }

    private void abords(final Herses.Herse herse, final int depth, final boolean ferme)
    {
        final BlockPos milieu = herse.milieu();
        final int loin = depth + WallApproach.DEHORS + TALUS;
        for (int across = -loin; across <= loin; across++)
        {
            final int portee = ferme && across * herse.interieur() > 0 ? WallApproach.DEDANS : WallApproach.DEHORS;
            final int marge = Math.max(0, Math.abs(across) - depth - portee);
            if (marge > TALUS)
            {
                continue;
            }
            for (int along = -WallLayout.PASSAGE_HALF - 1; along <= WallLayout.PASSAGE_HALF + 1; along++)
            {
                final long column = BlockPos.asLong(milieu.getX() + (herse.selonX() ? along : across), 0, milieu.getZ() + (herse.selonX() ? across : along));
                final int known = abords.get(column);
                if (known < 0 || (known & 15) > marge)
                {
                    abords.put(column, herse.pied().getY() - 1 + 2048 << 4 | marge);
                }
            }
        }
    }

    /** The lowest block a wall set in this column, {@link Integer#MAX_VALUE} when it holds none. */
    public int bas(final int x, final int z)
    {
        return murs.get(BlockPos.asLong(x, 0, z));
    }

    public boolean mur(final int x, final int z)
    {
        return bas(x, z) != Integer.MAX_VALUE;
    }

    /** Whether a solid block here would stand in the way of a gate. */
    public boolean barre(final int x, final int y, final int z)
    {
        final int abord = abords.get(BlockPos.asLong(x, 0, z));
        return abord >= 0 && y > (abord >> 4) - 2048 + (abord & 15);
    }

    /** Whether the way to a gate is walked on this block or on what it carries. */
    public boolean porte(final int x, final int y, final int z)
    {
        final int abord = abords.get(BlockPos.asLong(x, 0, z));
        return abord >= 0 && y <= (abord >> 4) - 2048 - (abord & 15);
    }
}
