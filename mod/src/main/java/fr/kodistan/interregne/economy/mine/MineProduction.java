package fr.kodistan.interregne.economy.mine;

import com.minecolonies.api.colony.IColony;
import com.minecolonies.api.colony.buildings.IBuilding;
import fr.kodistan.interregne.InterregneMod;
import fr.kodistan.interregne.production.HutProduction;
import fr.kodistan.interregne.production.Huts;
import fr.kodistan.interregne.war.WarAssaults;
import net.minecraft.server.level.ServerLevel;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.event.tick.ServerTickEvent;

import java.util.ArrayList;

/**
 * Every few seconds, each staffed Mine à couronnes adds its production to its stock, slowed down by its workers' hunger
 * and sickness (the same average slowdown as the other production huts, {@link HutProduction#slowdown}), up to its cap.
 * Unlike the other huts, the mine also produces while its chunk is not loaded (NOT VALIDATED: a passive income, like a
 * Clash of Clans gold mine), and the slowdown divides the gain instead of skipping a round at random, so the gold flows
 * evenly. An assault's ruin produces nothing until it is rebuilt.
 * <p>
 * Then the gold heaps in its bin are laid again when what they should show has changed and the mine's chunk is loaded.
 */
@EventBusSubscriber(modid = InterregneMod.MODID)
public final class MineProduction
{
    private static long now;

    private MineProduction()
    {
    }

    @SubscribeEvent
    public static void onServerTick(final ServerTickEvent.Post event)
    {
        if (fr.kodistan.interregne.admin.Pause.active())
        {
            return;
        }
        if (++now % MineTuning.TICK_INTERVAL != 0)
        {
            return;
        }
        for (final IColony colony : Huts.colonies())
        {
            if (!(colony.getWorld() instanceof ServerLevel level))
            {
                continue;
            }
            for (final IBuilding building : new ArrayList<>(colony.getBuildingManager().getBuildings().values()))
            {
                if (!(building instanceof BuildingMineCouronnes mine) || mine.getBuildingLevel() < 1)
                {
                    continue;
                }
                try
                {
                    tick(level, mine, MineTuning.TICK_INTERVAL);
                }
                catch (final RuntimeException e)
                {
                    InterregneMod.LOGGER.error("Mine à couronnes at {} failed", mine.getPosition(), e);
                }
            }
        }
    }

    /**
     * One round of the mine: production, then its heaps. Public for the GameTests.
     */
    public static void tick(final ServerLevel level, final BuildingMineCouronnes mine, final long ticks)
    {
        if (mine.producing())
        {
            mine.setStockMilli(MineStock.produce(mine.stockMilli(), mine.getBuildingLevel(), HutProduction.slowdown(mine), ticks));
        }
        final boolean assault = WarAssaults.hasAssault(mine.getColony());
        if (assault != mine.shownAssault)
        {
            // The window greys its collect button during an assault
            mine.shownAssault = assault;
            mine.markDirty();
        }
        showHeaps(level, mine);
    }

    /**
     * Lay the mine's heaps again if they show something else than its stock, once its chunk is loaded, no site is open on
     * it (the builder would fight them) and it is not an assault's ruin (its bin may be gone).
     */
    static void showHeaps(final ServerLevel level, final BuildingMineCouronnes mine)
    {
        if (!level.isLoaded(mine.getPosition()) || mine.hasWorkOrder() || mine.ruined())
        {
            return;
        }
        final int units = MinePiles.units(mine, level.getServer());
        if (units != mine.shownHeaps || mine.getBuildingLevel() != mine.shownLevel)
        {
            MinePiles.refresh(level, mine);
            mine.shownHeaps = units;
            mine.shownLevel = mine.getBuildingLevel();
        }
    }
}
