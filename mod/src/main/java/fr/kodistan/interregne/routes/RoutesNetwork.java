package fr.kodistan.interregne.routes;

import fr.kodistan.interregne.network.*;
import net.neoforged.neoforge.network.registration.PayloadRegistrar;

public final class RoutesNetwork
{
    public static void register(final PayloadRegistrar r)
    {
        r.playToServer(RoadActionPayload.TYPE, RoadActionPayload.STREAM_CODEC, RoadDesk::onAction);
        r.playToServer(HandPathPayload.TYPE, HandPathPayload.STREAM_CODEC, HandPaths::onBuild);
        r.playToServer(fr.kodistan.interregne.terrain.TerraPayload.TYPE, fr.kodistan.interregne.terrain.TerraPayload.STREAM_CODEC, fr.kodistan.interregne.terrain.Terraformation::onGeste);
        r.playToServer(fr.kodistan.interregne.terrain.TerraAnnulerPayload.TYPE, fr.kodistan.interregne.terrain.TerraAnnulerPayload.STREAM_CODEC, fr.kodistan.interregne.terrain.Terraformation::onAnnuler);
        Net.toClient(r, fr.kodistan.interregne.terrain.TerraEtatPayload.TYPE, fr.kodistan.interregne.terrain.TerraEtatPayload.STREAM_CODEC, p -> fr.kodistan.interregne.client.build.ClientTerra.put(p));
        Net.toClient(r, RoadStatePayload.TYPE, RoadStatePayload.STREAM_CODEC, p -> fr.kodistan.interregne.client.routes.RoadScreen.open(p));
        Net.toClient(r, RoadLinesPayload.TYPE, RoadLinesPayload.STREAM_CODEC, p -> fr.kodistan.interregne.client.walls.ClientRoads.put(p));
    }

    private RoutesNetwork()
    {
    }
}
