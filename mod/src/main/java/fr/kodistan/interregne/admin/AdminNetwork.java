package fr.kodistan.interregne.admin;

import fr.kodistan.interregne.InterregneMod;
import fr.kodistan.interregne.admin.net.AdminActionPayload;
import fr.kodistan.interregne.admin.net.AdminArenePayload;
import fr.kodistan.interregne.admin.net.AdminChantiersPayload;
import fr.kodistan.interregne.admin.net.AdminDonjonsPayload;
import fr.kodistan.interregne.admin.net.AdminGuerresPayload;
import fr.kodistan.interregne.admin.net.AdminJoueursPayload;
import fr.kodistan.interregne.admin.net.AdminJournalPayload;
import fr.kodistan.interregne.admin.net.AdminOpenPayload;
import fr.kodistan.interregne.admin.net.AdminRequestPayload;
import fr.kodistan.interregne.admin.net.AdminResultPayload;
import fr.kodistan.interregne.admin.net.AdminVillesPayload;
import fr.kodistan.interregne.admin.net.PauseSyncPayload;
import fr.kodistan.interregne.network.Net;
import net.minecraft.server.level.ServerPlayer;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.network.event.RegisterPayloadHandlersEvent;
import net.neoforged.neoforge.network.registration.PayloadRegistrar;

/**
 * The admin payloads, registered here so InterregneMod stays untouched. The client half hands its handlers over through
 * {@link Net#onClient}: this class never names a client class.
 */
@EventBusSubscriber(modid = InterregneMod.MODID, bus = EventBusSubscriber.Bus.MOD)
public final class AdminNetwork
{
    private AdminNetwork()
    {
    }

    @SubscribeEvent
    public static void onRegister(final RegisterPayloadHandlersEvent event)
    {
        final PayloadRegistrar r = event.registrar("1");
        Net.toClientDelegated(r, AdminOpenPayload.TYPE, AdminOpenPayload.STREAM_CODEC);
        Net.toClientDelegated(r, AdminResultPayload.TYPE, AdminResultPayload.STREAM_CODEC);
        Net.toClientDelegated(r, AdminVillesPayload.TYPE, AdminVillesPayload.STREAM_CODEC);
        Net.toClientDelegated(r, AdminJoueursPayload.TYPE, AdminJoueursPayload.STREAM_CODEC);
        Net.toClientDelegated(r, fr.kodistan.interregne.admin.net.AdminEconomiePayload.TYPE, fr.kodistan.interregne.admin.net.AdminEconomiePayload.STREAM_CODEC);
        Net.toClientDelegated(r, AdminGuerresPayload.TYPE, AdminGuerresPayload.STREAM_CODEC);
        Net.toClientDelegated(r, AdminArenePayload.TYPE, AdminArenePayload.STREAM_CODEC);
        Net.toClientDelegated(r, AdminDonjonsPayload.TYPE, AdminDonjonsPayload.STREAM_CODEC);
        Net.toClientDelegated(r, AdminChantiersPayload.TYPE, AdminChantiersPayload.STREAM_CODEC);
        Net.toClientDelegated(r, AdminJournalPayload.TYPE, AdminJournalPayload.STREAM_CODEC);
        Net.toClientDelegated(r, PauseSyncPayload.TYPE, PauseSyncPayload.STREAM_CODEC);
        r.playToServer(AdminRequestPayload.TYPE, AdminRequestPayload.STREAM_CODEC, (p, context) -> {
            if (context.player() instanceof ServerPlayer player)
            {
                AdminSnapshots.onRequest(player, p);
            }
        });
        r.playToServer(AdminActionPayload.TYPE, AdminActionPayload.STREAM_CODEC, (p, context) -> {
            if (context.player() instanceof ServerPlayer player)
            {
                AdminActions.onPayload(player, p);
            }
        });
    }
}
