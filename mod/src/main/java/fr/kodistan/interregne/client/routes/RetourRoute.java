package fr.kodistan.interregne.client.routes;

import com.minecolonies.api.colony.buildings.views.IBuildingView;
import fr.kodistan.interregne.InterregneMod;
import fr.kodistan.interregne.client.tutorial.ClientTutorial;
import net.minecraft.core.BlockPos;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.ClientPlayerNetworkEvent;
import org.jetbrains.annotations.Nullable;

/**
 * After the war against the tutorial's rival, where the arrow leads when the followed task points nowhere: home.
 */
@EventBusSubscriber(modid = InterregneMod.MODID, value = Dist.CLIENT)
public final class RetourRoute
{
    private static boolean attendu;

    private RetourRoute()
    {
    }

    public static void put(final boolean value)
    {
        attendu = value;
    }

    /** Whether the war road waits for this player to come home. */
    public static boolean attendu()
    {
        return attendu;
    }

    /** The town hall while the war road waits for this player, else null. */
    @Nullable
    public static BlockPos cible()
    {
        final IBuildingView hotel = attendu ? ClientTutorial.building("townhall") : null;
        return hotel == null ? null : hotel.getPosition();
    }

    @SubscribeEvent
    public static void onLogout(final ClientPlayerNetworkEvent.LoggingOut event)
    {
        attendu = false;
    }
}
