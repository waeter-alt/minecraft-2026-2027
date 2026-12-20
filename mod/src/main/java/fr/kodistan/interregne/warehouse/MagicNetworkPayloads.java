package fr.kodistan.interregne.warehouse;

import fr.kodistan.interregne.InterregneMod;
import fr.kodistan.interregne.network.MagicTransferPayload;
import fr.kodistan.interregne.network.Net;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.network.event.RegisterPayloadHandlersEvent;

@EventBusSubscriber(modid = InterregneMod.MODID, bus = EventBusSubscriber.Bus.MOD)
public final class MagicNetworkPayloads
{
    private MagicNetworkPayloads()
    {
    }

    @SubscribeEvent
    public static void onRegister(final RegisterPayloadHandlersEvent event)
    {
        Net.toClient(event.registrar("1"), MagicTransferPayload.TYPE, MagicTransferPayload.STREAM_CODEC,
          p -> fr.kodistan.interregne.client.warehouse.MagicCircles.receive(p));
    }
}
