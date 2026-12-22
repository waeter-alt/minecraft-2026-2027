package fr.kodistan.interregne.client.ecurie;

import fr.kodistan.interregne.InterregneMod;
import fr.kodistan.interregne.ecurie.EcurieExpositionPayload;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.ClientPlayerNetworkEvent;
import org.jetbrains.annotations.Nullable;

/**
 * The last exhibition the server sent (ecurie/EcurieVille): this player's horses in the boxes of their town's Écurie. Only
 * data, for the horses drawn in the boxes, the hut sheet and the world map. Emptied at logout only: the server forgets what it
 * sent then and sends everything again at the next login; a change of dimension keeps it (the server sends again anyway).
 */
@EventBusSubscriber(modid = InterregneMod.MODID, value = Dist.CLIENT)
public final class ExpositionClient
{
    @Nullable
    private static EcurieExpositionPayload exposition;
    /** Goes up with every exhibition received: who draws from it knows when to look again. */
    private static int version;

    private ExpositionClient()
    {
    }

    public static void receive(final EcurieExpositionPayload payload)
    {
        exposition = payload;
        version++;
    }

    /** The last exhibition received, null before the first one. */
    @Nullable
    public static EcurieExpositionPayload exposition()
    {
        return exposition;
    }

    /** The last exhibition if it shows an Écurie, null otherwise. */
    @Nullable
    public static EcurieExpositionPayload ecurie()
    {
        return exposition != null && exposition.ecurie() ? exposition : null;
    }

    /** Every horse the player owns, as last sent; 0 before anything was. */
    public static int total()
    {
        return exposition == null ? 0 : exposition.total();
    }

    public static int version()
    {
        return version;
    }

    public static void vider()
    {
        exposition = null;
        version++;
    }

    @SubscribeEvent
    public static void onLogout(final ClientPlayerNetworkEvent.LoggingOut event)
    {
        vider();
    }
}
