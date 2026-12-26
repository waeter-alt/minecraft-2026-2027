package fr.kodistan.interregne.client.admin;

import fr.kodistan.interregne.InterregneMod;
import fr.kodistan.interregne.admin.net.AdminArenePayload;
import fr.kodistan.interregne.admin.net.AdminChantiersPayload;
import fr.kodistan.interregne.admin.net.AdminDonjonsPayload;
import fr.kodistan.interregne.admin.net.AdminGuerresPayload;
import fr.kodistan.interregne.admin.net.AdminJoueursPayload;
import fr.kodistan.interregne.admin.net.AdminJournalPayload;
import fr.kodistan.interregne.admin.net.AdminOpenPayload;
import fr.kodistan.interregne.admin.net.AdminResultPayload;
import fr.kodistan.interregne.admin.net.AdminVillesPayload;
import fr.kodistan.interregne.admin.net.PauseSyncPayload;
import fr.kodistan.interregne.network.Net;
import net.minecraft.resources.ResourceLocation;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.fml.event.lifecycle.FMLClientSetupEvent;
import net.neoforged.neoforge.client.event.ClientPlayerNetworkEvent;
import net.neoforged.neoforge.client.event.RegisterGuiLayersEvent;
import net.neoforged.neoforge.client.gui.VanillaGuiLayers;

/**
 * Client half of {@code /admin}: takes over the payloads the server half registered with {@code Net.toClientDelegated},
 * and adds the « Jeu en pause » plate to the HUD. Wired by annotation so no shared setup file changes.
 */
@EventBusSubscriber(modid = InterregneMod.MODID, bus = EventBusSubscriber.Bus.MOD, value = Dist.CLIENT)
public final class AdminClient
{
    private AdminClient()
    {
    }

    @SubscribeEvent
    public static void onSetup(final FMLClientSetupEvent event)
    {
        Net.onClient(AdminOpenPayload.TYPE, ClientAdmin::onOpen);
        Net.onClient(AdminResultPayload.TYPE, ClientAdmin::onResult);
        Net.onClient(AdminVillesPayload.TYPE, ClientAdmin::onVilles);
        Net.onClient(fr.kodistan.interregne.admin.net.AdminEconomiePayload.TYPE, ClientAdmin::onEconomie);
        Net.onClient(AdminJoueursPayload.TYPE, ClientAdmin::onJoueurs);
        Net.onClient(AdminGuerresPayload.TYPE, ClientAdmin::onGuerres);
        Net.onClient(AdminArenePayload.TYPE, ClientAdmin::onArene);
        Net.onClient(AdminDonjonsPayload.TYPE, ClientAdmin::onDonjons);
        Net.onClient(AdminChantiersPayload.TYPE, ClientAdmin::onChantiers);
        Net.onClient(AdminJournalPayload.TYPE, ClientAdmin::onJournal);
        Net.onClient(PauseSyncPayload.TYPE, ClientAdmin::onPause);
    }

    @SubscribeEvent
    public static void onRegisterLayers(final RegisterGuiLayersEvent event)
    {
        event.registerAbove(VanillaGuiLayers.BOSS_OVERLAY, ResourceLocation.fromNamespaceAndPath(InterregneMod.MODID, "admin_pause"), PauseHud::render);
        event.registerAbove(VanillaGuiLayers.HOTBAR, ResourceLocation.fromNamespaceAndPath(InterregneMod.MODID, "admin_invisible"), IncognitoHud::render);
    }

    @EventBusSubscriber(modid = InterregneMod.MODID, value = Dist.CLIENT)
    public static final class Session
    {
        private Session()
        {
        }

        /** What the admin screen knew belongs to the server just left. */
        @SubscribeEvent
        public static void onLogout(final ClientPlayerNetworkEvent.LoggingOut event)
        {
            ClientAdmin.clear();
        }
    }
}
