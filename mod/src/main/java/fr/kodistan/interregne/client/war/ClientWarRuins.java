package fr.kodistan.interregne.client.war;

import com.minecolonies.api.colony.IColonyView;
import com.minecolonies.api.colony.buildings.views.IBuildingView;
import fr.kodistan.interregne.economy.RegionalTreasury;
import fr.kodistan.interregne.network.WarRuinsSyncPayload;
import org.jetbrains.annotations.Nullable;

import java.util.HashMap;
import java.util.Map;

/** The colonies' war-ruin counts as the server last told this client. */
@net.neoforged.fml.common.EventBusSubscriber(modid = fr.kodistan.interregne.InterregneMod.MODID, value = net.neoforged.api.distmarker.Dist.CLIENT)
public final class ClientWarRuins
{
    private static final Map<String, WarRuinsSyncPayload> RUINS = new HashMap<>();

    private ClientWarRuins()
    {
    }

    /** Another world numbers its towns from 1 again: kept, its first town showed the previous world's. */
    @net.neoforged.bus.api.SubscribeEvent
    public static void onLogout(final net.neoforged.neoforge.client.event.ClientPlayerNetworkEvent.LoggingOut event)
    {
        RUINS.clear();
    }

    public static void put(final WarRuinsSyncPayload payload)
    {
        if (payload.count() <= 0 && !payload.wallDamaged() && payload.pierced() <= 0)
        {
            RUINS.remove(payload.colony());
            return;
        }
        RUINS.put(payload.colony(), payload);
    }

    @Nullable
    public static WarRuinsSyncPayload of(final IColonyView colony)
    {
        return RUINS.get(RegionalTreasury.keyOf(colony.getDimension(), colony.getID()));
    }

    /** Whether this building fell in a battle and has not been rebuilt since. */
    public static boolean enRuines(final IBuildingView building)
    {
        final WarRuinsSyncPayload ruins = of(building.getColony());
        return ruins != null && ruins.ruines().contains(building.getPosition());
    }
}
