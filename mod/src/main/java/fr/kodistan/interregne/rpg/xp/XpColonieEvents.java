package fr.kodistan.interregne.rpg.xp;

import com.minecolonies.api.IMinecoloniesAPI;
import com.minecolonies.api.colony.IColony;
import com.minecolonies.api.colony.buildings.IBuilding;
import com.minecolonies.api.colony.buildings.workerbuildings.ITownHall;
import com.minecolonies.api.colony.workorders.WorkOrderType;
import com.minecolonies.api.eventbus.events.colony.buildings.BuildingConstructionModEvent;
import com.minecolonies.core.colony.workorders.WorkOrderBuilding;
import fr.kodistan.interregne.InterregneMod;
import fr.kodistan.interregne.commerce.BuildingRelaisCommercial;
import net.minecraft.server.MinecraftServer;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.fml.event.lifecycle.FMLCommonSetupEvent;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.event.server.ServerStoppedEvent;

/**
 * Skill tree (K) XP earned through the colony: town hall, buildings, roads, relais, sieges (docs/rpg-xp.md). Only wired when Pufferfish's Skills is loaded (RpgCompat).
 * <p>
 * Buildings: InstantBuilder posts MineColonies' construction event for every job it finishes, so one subscription covers
 * all of them. Roads and sieges are hooked where they are won, not here.
 */
public final class XpColonieEvents
{
    private static boolean subscribed;

    private XpColonieEvents()
    {
    }

    public static void register(final IEventBus modBus)
    {
        // MineColonies' bus is its own, and its API may not be set yet while mods are being constructed
        modBus.addListener(FMLCommonSetupEvent.class, event -> event.enqueueWork(XpColonieEvents::subscribe));
        NeoForge.EVENT_BUS.addListener(ServerStoppedEvent.class, event -> ChantiersGratuits.vider());
    }

    private static void subscribe()
    {
        if (subscribed)
        {
            return;
        }
        subscribed = true;
        IMinecoloniesAPI.getInstance().getEventBus().subscribe(BuildingConstructionModEvent.class, XpColonieEvents::onConstruction);
    }

    private static void onConstruction(final BuildingConstructionModEvent event)
    {
        final WorkOrderBuilding order = event.getWorkOrder();
        final IBuilding building = event.getBuilding();
        if (order == null || building == null)
        {
            return;
        }
        final WorkOrderType type = order.getWorkOrderType();
        if (type != WorkOrderType.BUILD && type != WorkOrderType.UPGRADE)
        {
            return;
        }
        final IColony colony = building.getColony();
        if (colony == null || ChantiersGratuits.consommer(colony, order.getLocation()))
        {
            return;
        }
        final MinecraftServer server = colony.getWorld() == null ? null : colony.getWorld().getServer();
        try
        {
            final XpColonie.Source source = XpColonie.sourceChantier(building instanceof ITownHall, building instanceof BuildingRelaisCommercial);
            XpColonie.gagner(server, source, order.getTargetLevel(), colony);
        }
        catch (final RuntimeException e)
        {
            // Never let an XP hiccup break the end of a construction job
            InterregneMod.LOGGER.error("XP de colonie : chantier {} de la colonie {}", order.getLocation(), colony.getID(), e);
        }
    }
}
