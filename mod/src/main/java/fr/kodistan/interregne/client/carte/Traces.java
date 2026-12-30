package fr.kodistan.interregne.client.carte;

import fr.kodistan.interregne.InterregneMod;
import fr.kodistan.interregne.commerce.MapTracesPayload;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.ClientPlayerNetworkEvent;

import java.util.List;

/**
 * The lines of the kingdom map as the server last sent them.
 */
@EventBusSubscriber(modid = InterregneMod.MODID, value = Dist.CLIENT)
public final class Traces
{
    private static final MapTracesPayload AUCUN = new MapTracesPayload(0, List.of());
    private static MapTracesPayload courant = AUCUN;

    private Traces()
    {
    }

    public static void recevoir(final MapTracesPayload payload)
    {
        courant = payload;
    }

    public static MapTracesPayload courant()
    {
        return courant;
    }

    @SubscribeEvent
    public static void onLogout(final ClientPlayerNetworkEvent.LoggingOut event)
    {
        courant = AUCUN;
    }
}
