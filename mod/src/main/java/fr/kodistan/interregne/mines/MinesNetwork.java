package fr.kodistan.interregne.mines;

import fr.kodistan.interregne.network.Net;
import net.neoforged.neoforge.network.registration.PayloadRegistrar;

public final class MinesNetwork
{
    private MinesNetwork()
    {
    }

    public static void register(final PayloadRegistrar r)
    {
        r.playToServer(MineActionPayload.TYPE, MineActionPayload.STREAM_CODEC, MinesDesk::onAction);
        Net.toClient(r, MineStatePayload.TYPE, MineStatePayload.STREAM_CODEC, p -> fr.kodistan.interregne.client.hut.HutBodies.receive(p));
    }
}
