package fr.kodistan.interregne.walls;

import fr.kodistan.interregne.terrain.RegleSol;
import fr.kodistan.interregne.terrain.SondeSol;
import net.minecraft.world.level.LevelReader;
import net.minecraft.world.level.levelgen.structure.BoundingBox;

import java.util.List;
import java.util.function.LongPredicate;

/**
 * The ground as a wall reads it, the same in the planner and on the server. Only a building of the town stops a wall:
 * inside its footprint (its box at its highest level, one block wider, the terraforming's own rule
 * {@link RegleSol#intouchable}) the cell is blocked. Anywhere else the wall stands on the natural ground and replaces
 * whatever a player left on it. Along a trade road the paving is the ground, and the road's core is flagged.
 */
public final class WallGround
{
    private WallGround()
    {
    }

    /**
     * The footprints a wall may not enter, from the town's buildings' boxes (each already at its highest level).
     */
    public static SondeSol.Intouchable emprises(final List<BoundingBox> boxes)
    {
        return RegleSol.intouchable(null, boxes);
    }

    /**
     * @param own   the cell may hold blocks of the town's own wall: the ground is read through them
     * @param roads whether a trade road's centre line passes on this cell ({@code WallRegistry.cell})
     */
    public static Terrain.Probe probe(final LevelReader level, final int x, final int z, final SondeSol.Intouchable emprises, final boolean own,
      final LongPredicate roads)
    {
        if (emprises.test(x, z))
        {
            final Terrain.Probe seen = Terrain.probe(level, x, z);
            return seen.loaded() ? new Terrain.Probe(seen.ground(), true, seen.water(), true) : Terrain.Probe.UNKNOWN;
        }
        if (WallLayout.nearRoad(x, z, roads))
        {
            final Terrain.Probe seen = Terrain.probe(level, x, z, own ? WallBlocks::isWallBlock : null);
            return seen.loaded() ? WallLayout.overRoad(seen, x, z, roads) : Terrain.LIBRE;
        }
        return Terrain.through(level, x, z, own ? WallBlocks::isWallBlock : null);
    }
}
