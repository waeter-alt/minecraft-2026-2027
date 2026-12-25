package fr.kodistan.interregne.colony;

import com.minecolonies.api.colony.IColonyManager;
import com.minecolonies.api.colony.buildings.IBuilding;
import fr.kodistan.interregne.InterregneMod;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.Level;

/**
 * A hut placed with the build tool starts its construction right away, paid like a click on the hut's Build button.
 */
public final class BuildNow
{
    private BuildNow()
    {
    }

    /**
     * Called after MineColonies handled a survival build tool placement.
     */
    public static void afterPlacement(final Level world, final Player player, final BlockPos pos)
    {
        if (!(player instanceof ServerPlayer serverPlayer))
        {
            return;
        }
        // Only a hut that was just created: a pasted, already built hut or a refused placement leaves nothing to start
        final IBuilding building = IColonyManager.getInstance().getBuilding(world, pos);
        if (building == null || building.getBuildingLevel() > 0)
        {
            InterregneMod.LOGGER.info("BuildNow: rien à lancer en {} (bâtiment {})", pos, building == null ? "absent" : "niveau " + building.getBuildingLevel());
            return;
        }
        BuildContext.begin(serverPlayer);
        try
        {
            building.requestUpgrade(serverPlayer, BlockPos.ZERO);
            FarmChoice.neuve(serverPlayer, building);
        }
        finally
        {
            BuildContext.end();
        }
    }
}
