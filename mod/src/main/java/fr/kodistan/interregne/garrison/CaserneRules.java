package fr.kodistan.interregne.garrison;

import com.minecolonies.api.colony.IColony;
import com.minecolonies.api.colony.buildings.IBuilding;
import net.minecraft.core.BlockPos;
import net.minecraft.util.Tuple;
import org.jetbrains.annotations.Nullable;

/**
 * Server rules for barracks orders ({@code InstantBuilder}): no work on the barracks during an assault (the garrison that
 * defends is the one the colony had, as for buying guards), and no barracks whose footprint, towers included, spills out
 * of the colony.
 */
public final class CaserneRules
{
    private CaserneRules()
    {
    }

    /**
     * Why an order on this building is refused, or null (also for any other building).
     */
    @Nullable
    public static String refusal(final IColony colony, @Nullable final IBuilding building)
    {
        if (!Caserne.is(building))
        {
            return null;
        }
        if (fr.kodistan.interregne.war.WarAssaults.hasAssault(colony))
        {
            return "Impossible pendant un assaut : la garnison est figée, la caserne attendra la fin du combat.";
        }
        if (building.getBuildingLevel() == 0 && !insideColony(colony, building))
        {
            return "La caserne et ses quatre tours doivent tenir entièrement dans la colonie : déplacez-la vers le centre.";
        }
        return null;
    }

    /**
     * The four corners of the barracks' footprint, at the hut's height, are all claimed by the colony.
     */
    static boolean insideColony(final IColony colony, final IBuilding building)
    {
        final Tuple<BlockPos, BlockPos> corners = building.getCorners();
        if (corners == null)
        {
            return true;
        }
        final BlockPos a = corners.getA();
        final BlockPos b = corners.getB();
        final int y = building.getPosition().getY();
        for (final BlockPos corner : new BlockPos[] {new BlockPos(a.getX(), y, a.getZ()), new BlockPos(b.getX(), y, a.getZ()), new BlockPos(a.getX(), y, b.getZ()),
          new BlockPos(b.getX(), y, b.getZ())})
        {
            if (!colony.isCoordInColony(colony.getWorld(), corner))
            {
                return false;
            }
        }
        return true;
    }
}
