package fr.kodistan.interregne.tutorial;

import com.minecolonies.api.colony.IColony;
import com.minecolonies.api.colony.buildings.IBuilding;
import com.minecolonies.api.colony.workorders.IServerWorkOrder;
import com.minecolonies.api.colony.workorders.WorkOrderType;
import com.minecolonies.core.colony.workorders.WorkOrderBuilding;
import com.minecolonies.core.colony.workorders.WorkOrderDecoration;
import fr.kodistan.interregne.economy.RegionalTreasury;
import fr.kodistan.interregne.production.Huts;
import net.minecraft.server.MinecraftServer;

import java.util.Map;
import java.util.Set;

/**
 * The course's first constructions go faster (conception 2.3): divided by {@link #FACTOR}, rounded up, at least
 * {@link #MIN_SECONDS}. At ×4 a level 1 site lasts 8 s instead of 30: long enough to see the show and understand that
 * building takes time, short enough to keep the course near 15 minutes.
 * <p>
 * Only a BUILD or UPGRADE order for a building an objective asks (optional ones included) and the town has not been paid for
 * yet is sped up ({@link Parcours#isAccelerated}): the first warehouse at level 1, not a second one, not a level 2 one, not
 * a repair. Skipping the tutorial does not stop it: it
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
        if (!Tutorial.enabled() || order.getWorkOrderType() != WorkOrderType.BUILD && order.getWorkOrderType() != WorkOrderType.UPGRADE)
        {
            return false;
        }
        if (!(order instanceof WorkOrderBuilding))
        {
            // The first decoration, while « decoration » is not paid (block B)
            return order instanceof WorkOrderDecoration && enCours(colony, Parcours.DECORATION);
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
        if (entry != null && entry.horsTuto())
        {
            return false;
        }
        final Parcours.Etat etat = new Parcours.Etat(Map.of(), Set.of(), Set.of(), entry == null ? Set.of() : entry.payes(), Set.of(), false, false);
        return Parcours.isAccelerated(etat, Huts.id(building), order.getTargetLevel());
    }

    /**
     * Duration of a site the tutorial asks as an ACTION (the first wall: « murailles »), sped up while that objective is not
     * paid for the town.
     */
    public static int seconds(final IColony colony, final String objectifId, final int base)
    {
        return apply(base, enCours(colony, objectifId));
    }

    /**
     * Whether this objective is still to be paid for the town, the tutorial on and the town in it.
     */
    static boolean enCours(final IColony colony, final String objectifId)
    {
        final MinecraftServer server = colony.getWorld() == null ? null : colony.getWorld().getServer();
        if (!Tutorial.enabled() || server == null)
        {
            return false;
        }
        final TutorialData.Colony entry = TutorialData.get(server).colonyIfPresent(RegionalTreasury.keyOf(colony));
        return entry == null || !entry.horsTuto() && !entry.payes().contains(objectifId);
    }
}
