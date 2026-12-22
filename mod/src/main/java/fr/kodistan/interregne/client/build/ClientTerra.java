package fr.kodistan.interregne.client.build;

import fr.kodistan.interregne.InterregneMod;
import fr.kodistan.interregne.terrain.TerraEtatPayload;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.ClientPlayerNetworkEvent;

import java.util.HashSet;
import java.util.Set;

/** Ce que le serveur dit de l'outil de terraformation : les villes dont le dernier geste peut être annulé. */
@EventBusSubscriber(modid = InterregneMod.MODID, value = Dist.CLIENT)
public final class ClientTerra
{
    private static final Set<Integer> ANNULABLES = new HashSet<>();

    private ClientTerra()
    {
    }

    public static boolean annulable(final int ville)
    {
        return ANNULABLES.contains(ville);
    }

    public static void put(final TerraEtatPayload etat)
    {
        if (etat.annulable())
        {
            ANNULABLES.add(etat.ville());
        }
        else
        {
            ANNULABLES.remove(etat.ville());
        }
    }

    @SubscribeEvent
    public static void onLogout(final ClientPlayerNetworkEvent.LoggingOut event)
    {
        ANNULABLES.clear();
    }
}
