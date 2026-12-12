package fr.kodistan.interregne.tutorial;

import com.minecolonies.api.colony.IColony;
import com.minecolonies.api.colony.buildings.IBuilding;
import com.minecolonies.api.colony.workorders.IServerWorkOrder;
import com.minecolonies.api.colony.workorders.WorkOrderType;
import com.minecolonies.core.colony.workorders.WorkOrderBuilding;
import fr.kodistan.interregne.economy.RegionalTreasury;
import fr.kodistan.interregne.production.Huts;
import net.minecraft.server.MinecraftServer;
import org.jetbrains.annotations.Nullable;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

/**
 * The course's first constructions go faster (conception 2.3): divided by {@link #FACTOR}, rounded up, at least
 * {@link #MIN_SECONDS}. At ×4 a level 1 site lasts 8 s instead of 30: long enough to see the show and understand that
 * building takes time, short enough to keep the course near 15 minutes (352 s of waiting down to 93 s).
 * <p>
 * Only a BUILD or UPGRADE order for an objective of the course the colony has not reached yet is sped up: the first
 * warehouse at level 1, not a second one, not a level 2 one, not a repair. Skipping the tutorial does not stop it: it
 * belongs to the colony, so a player who skips never slows down his teammates.
 */
public final class TutorialSpeed
{
    public static final int FACTOR = 4;
    public static final int MIN_SECONDS = 5;

    private TutorialSpeed()
    {
    }

    /**
     * The duration shown or used for a site of this base duration, sped up or not. Shared by the server and every duration
     * the client shows, so the catalogue never announces 30 s for an 8 s site. Never longer than the base.
     */
    public static int apply(final int base, final boolean accelerated)
    {
        if (!accelerated || base <= MIN_SECONDS)
        {
            return base;
        }
        return Math.max(MIN_SECONDS, (base + FACTOR - 1) / FACTOR);
    }

    /**
     * Duration of this order's site for this colony, from its base duration.
     */
    public static int seconds(final IColony colony, final IServerWorkOrder order, final int base)
    {
        return apply(base, accelerated(colony, order));
    }

    /**
     * Whether this order is one of the course's constructions still to do in this colony.
     */
    public static boolean accelerated(final IColony colony, final IServerWorkOrder order)
    {
        // Tutorial off in the config: objectives are no longer ticked, so without this every first site would stay fast
        if (!Tutorial.enabled() || !(order instanceof WorkOrderBuilding)
              || (order.getWorkOrderType() != WorkOrderType.BUILD && order.getWorkOrderType() != WorkOrderType.UPGRADE))
        {
            return false;
        }
        final MinecraftServer server = colony.getWorld() == null ? null : colony.getWorld().getServer();
        if (server == null)
        {
            return false;
        }
        final IBuilding building = colony.getBuildingManager().getBuilding(order.getLocation());
        if (building == null)
        {
            return false;
        }
        final TutorialData.Colony entry = TutorialData.get(server).colonyIfPresent(RegionalTreasury.keyOf(colony));
        if (entry != null && (entry.horsTuto() || entry.fini()))
        {
            return false;
        }
        return Parcours.isAccelerated(reached(colony, entry, building), Huts.id(building), order.getTargetLevel());
    }

    /**
     * The objectives reached: those saved, plus those the colony's other buildings already meet (a colony the tutorial has
     * not read yet must not speed up its second warehouse).
     */
    private static Set<String> reached(final IColony colony, @Nullable final TutorialData.Colony entry, final IBuilding self)
    {
        final Set<String> reached = new HashSet<>();
        if (entry != null)
        {
            reached.addAll(entry.objectifs());
        }
        final Map<String, List<Integer>> levels = new HashMap<>();
        for (final IBuilding other : colony.getBuildingManager().getBuildings().values())
        {
            if (other != self && other.getBuildingLevel() > 0)
            {
                levels.computeIfAbsent(Huts.id(other), k -> new ArrayList<>()).add(other.getBuildingLevel());
            }
        }
        reached.addAll(Parcours.objectivesReachedBy(levels));
        return reached;
    }
}
