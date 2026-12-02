package fr.kodistan.interregne.client.build;

import com.minecolonies.api.colony.IColonyManager;
import com.minecolonies.api.colony.IColonyView;
import com.minecolonies.api.colony.buildings.views.IBuildingView;
import com.minecolonies.api.tileentities.AbstractTileEntityColonyBuilding;
import fr.kodistan.interregne.client.ui.Ui;
import fr.kodistan.interregne.colony.UniqueHuts;
import net.minecraft.core.BlockPos;
import net.minecraft.util.Tuple;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.levelgen.Heightmap;
import net.minecraft.world.level.levelgen.structure.BoundingBox;
import org.jetbrains.annotations.Nullable;

import java.util.ArrayList;
import java.util.List;

/**
 * What the client can tell, before the order goes out, of the spot where a building would stand. Only advice: the server
 * is the judge (and checks more, such as the buildings at their maximum level), so a doubtful spot is amber and a sure
 * refusal red, and neither forbids confirming.
 */
final class PlacementCheck
{
    /** A drop of this many blocks between points of the footprint is worth a word. */
    private static final int STEEP = 6;

    /** One line of the report: its colour and what it says. */
    record Row(Ui.State state, String text)
    {
    }

    private PlacementCheck()
    {
    }

    static List<Row> of(final Level level, final BoundingBox box, @Nullable final BlockPos anchor, final String buildingId, final boolean hut)
    {
        final List<Row> rows = new ArrayList<>();
        final BlockPos centre = new BlockPos(box.getCenter().getX(), anchor == null ? box.minY() : anchor.getY(), box.getCenter().getZ());
        final IColonyView colony = IColonyManager.getInstance().getClosestColonyView(level, centre);

        if ("townhall".equals(buildingId))
        {
            rows.add(new Row(Ui.State.OK, "Fondation d'une colonie"));
        }
        else if (colony == null)
        {
            rows.add(new Row(Ui.State.WAIT, "Aucune colonie à proximité"));
        }
        else if (!inColony(level, colony, box, centre.getY()))
        {
            // The server refuses a barracks whose towers spill out (CaserneRules); any other building only claims more land
            rows.add(fr.kodistan.interregne.garrison.Caserne.ID.equals(buildingId) ? new Row(Ui.State.BAD, "Déborde de la colonie : la caserne sera refusée")
              : new Row(Ui.State.WAIT, "Déborde de la colonie"));
        }
        else
        {
            rows.add(new Row(Ui.State.OK, "Dans la colonie"));
        }

        if (colony != null && !"townhall".equals(buildingId))
        {
            final String touched = touched(level, colony, box, anchor);
            rows.add(touched == null ? new Row(Ui.State.OK, "Emplacement libre") : new Row(Ui.State.BAD, "Touche : " + touched));
            if (hut && UniqueHuts.isUnique(buildingId) && exists(colony, buildingId))
            {
                rows.add(new Row(Ui.State.BAD, "Un seul par colonie : déjà construit"));
            }
        }

        final int drop = slope(level, box);
        if (drop >= STEEP)
        {
            rows.add(new Row(Ui.State.WAIT, "Terrain en pente : " + drop + " blocs"));
        }
        else if (drop >= 0)
        {
            rows.add(new Row(Ui.State.OK, "Terrain praticable"));
        }
        return rows;
    }

    private static boolean inColony(final Level level, final IColonyView colony, final BoundingBox box, final int y)
    {
        final int[][] points = {
          {box.minX(), box.minZ()}, {box.maxX(), box.minZ()}, {box.minX(), box.maxZ()}, {box.maxX(), box.maxZ()},
          {box.getCenter().getX(), box.getCenter().getZ()}};
        for (final int[] point : points)
        {
            if (!colony.isCoordInColony(level, new BlockPos(point[0], y, point[1])))
            {
                return false;
            }
        }
        return true;
    }

    /**
     * The name of a building whose present extent the footprint touches, or null.
     */
    @Nullable
    private static String touched(final Level level, final IColonyView colony, final BoundingBox box, @Nullable final BlockPos anchor)
    {
        for (final IBuildingView building : colony.getBuildings())
        {
            // The same hut put down again where it stands is MineColonies' own business, not an overlap
            if (building.getPosition().equals(anchor) || !(level.getBlockEntity(building.getPosition()) instanceof AbstractTileEntityColonyBuilding hutBlock))
            {
                continue;
            }
            final Tuple<BlockPos, BlockPos> corners = hutBlock.getSchematicCorners();
            if (corners == null)
            {
                continue;
            }
            if (box.intersects(BoundingBox.fromCorners(corners.getA(), corners.getB())))
            {
                return building.getBuildingType().getRegistryName().getPath().replace('_', ' ');
            }
        }
        return null;
    }

    private static boolean exists(final IColonyView colony, final String buildingId)
    {
        for (final IBuildingView building : colony.getBuildings())
        {
            if (building.getBuildingType().getRegistryName().getPath().equals(buildingId))
            {
                return true;
            }
        }
        return false;
    }

    /**
     * The greatest difference in ground height between the corners and the centre of the footprint, -1 when it is not loaded.
     */
    private static int slope(final Level level, final BoundingBox box)
    {
        final int[][] points = {
          {box.minX(), box.minZ()}, {box.maxX(), box.minZ()}, {box.minX(), box.maxZ()}, {box.maxX(), box.maxZ()},
          {box.getCenter().getX(), box.getCenter().getZ()}};
        int low = Integer.MAX_VALUE;
        int high = Integer.MIN_VALUE;
        for (final int[] point : points)
        {
            if (!level.hasChunk(point[0] >> 4, point[1] >> 4))
            {
                return -1;
            }
            final int height = level.getHeight(Heightmap.Types.MOTION_BLOCKING, point[0], point[1]);
            low = Math.min(low, height);
            high = Math.max(high, height);
        }
        return high - low;
    }
}
