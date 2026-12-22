package fr.kodistan.interregne.client.rpg.niveau;

import fr.kodistan.interregne.InterregneMod;
import fr.kodistan.interregne.network.MonteeNiveauPayload;
import fr.kodistan.interregne.network.Net;
import fr.kodistan.interregne.network.PointsCompetencePayload;
import net.minecraft.resources.ResourceLocation;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.neoforge.client.event.ClientPlayerNetworkEvent;
import net.neoforged.neoforge.client.event.ClientTickEvent;
import net.neoforged.neoforge.client.event.RegisterGuiLayersEvent;
import net.neoforged.neoforge.client.gui.VanillaGuiLayers;
import net.neoforged.neoforge.common.NeoForge;

/**
 * Client side of the level-up screen (docs/rpg-niveau.md): the HUD layer over the hotbar, the two packets, the clock
 * that starts queued announcements, and leaving a world. Only wired when Pufferfish's Skills is loaded.
 */
public final class MonteeNiveauClient
{
    private MonteeNiveauClient()
    {
    }

    public static void register(final IEventBus modBus)
    {
        modBus.addListener(RegisterGuiLayersEvent.class, event -> event.registerAbove(VanillaGuiLayers.HOTBAR,
          ResourceLocation.fromNamespaceAndPath(InterregneMod.MODID, "montee_niveau"), MonteeNiveauHud::render));
        Net.onClient(MonteeNiveauPayload.TYPE, MonteeNiveauHud::recevoir);
        Net.onClient(PointsCompetencePayload.TYPE, payload -> MonteeNiveauHud.points(payload.nonDepenses()));
        NeoForge.EVENT_BUS.addListener(ClientTickEvent.Post.class, event -> MonteeNiveauHud.tick());
        // Never two banners at once: the tutorial's wait for « NIVEAU SUPÉRIEUR », which waits for them in turn
        fr.kodistan.interregne.client.tutorial.Bandeaux.attendre(MonteeNiveauHud::enCours);
        // The queue and the badge's count belong to the server just left
        NeoForge.EVENT_BUS.addListener(ClientPlayerNetworkEvent.LoggingOut.class, event -> MonteeNiveauHud.vider());
    }
}
