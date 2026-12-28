package fr.kodistan.interregne.dev.gametest;

import fr.kodistan.interregne.colony.ConstructionManager;
import fr.kodistan.interregne.commerce.ImperialRoutes;
import fr.kodistan.interregne.routes.AllianceRoad;
import fr.kodistan.interregne.routes.HandPaths;
import fr.kodistan.interregne.routes.PosteCommercialBlock;
import fr.kodistan.interregne.routes.RoadUpgrade;
import fr.kodistan.interregne.routes.RoutePlanning;
import fr.kodistan.interregne.routes.TerresVeille;
import fr.kodistan.interregne.routes.WarRoad;
import net.minecraft.server.MinecraftServer;

/** The roads being studied or built, which outlive the test that ordered them. */
public final class RoutesEnCours
{
    private RoutesEnCours()
    {
    }

    /**
     * Between two batches: a test declaring war is over in 80 ticks, its war road takes 1200 more and goes some 300 blocks,
     * whichever way the runner's draw of the ground sends it. Its bank ran over the wall of aPlankWallIsPiercedByOneNarrowCorridor
     * (the troop walked in on it, no block broken) and across the new wall of anUpgradeGoesThroughClutterAndWater.
     */
    public static void abandonner(final MinecraftServer server)
    {
        RoutePlanning.onServerStopping(null);
        ConstructionManager.abandonRoads();
        ImperialRoutes.refundUnbuilt(server);
        WarRoad.refundUnbuilt(server);
        AllianceRoad.refundUnbuilt(server);
        PosteCommercialBlock.onServerStopping(null);
        RoadUpgrade.onServerStopping(null);
        HandPaths.onServerStopping(null);
        TerresVeille.abandonner();
    }
}
