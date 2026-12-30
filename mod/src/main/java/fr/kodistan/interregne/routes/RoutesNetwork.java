package fr.kodistan.interregne.routes;

import fr.kodistan.interregne.network.*;
import net.neoforged.neoforge.network.registration.PayloadRegistrar;

public final class RoutesNetwork
{
    public static void register(final PayloadRegistrar r)
    {
        r.playToServer(RoadActionPayload.TYPE, RoadActionPayload.STREAM_CODEC, RoadDesk::onAction);
        r.playToServer(HandPathPayload.TYPE, HandPathPayload.STREAM_CODEC, HandPaths::onBuild);
        r.playToServer(fr.kodistan.interregne.terrain.TerraPassePayload.TYPE, fr.kodistan.interregne.terrain.TerraPassePayload.STREAM_CODEC, fr.kodistan.interregne.terrain.Terraformation::onPasse);
        r.playToServer(fr.kodistan.interregne.terrain.TerraFinPayload.TYPE, fr.kodistan.interregne.terrain.TerraFinPayload.STREAM_CODEC, fr.kodistan.interregne.terrain.Terraformation::onFin);
        r.playToServer(fr.kodistan.interregne.terrain.TerraHistoirePayload.TYPE, fr.kodistan.interregne.terrain.TerraHistoirePayload.STREAM_CODEC, fr.kodistan.interregne.terrain.Terraformation::onHistoire);
        Net.toClient(r, fr.kodistan.interregne.terrain.TerraEtatPayload.TYPE, fr.kodistan.interregne.terrain.TerraEtatPayload.STREAM_CODEC, p -> fr.kodistan.interregne.client.build.ClientTerra.put(p));
        Net.toClient(r, RoadStatePayload.TYPE, RoadStatePayload.STREAM_CODEC, p -> fr.kodistan.interregne.client.routes.RoadScreen.open(p));
        Net.toClient(r, RetourRoutePayload.TYPE, RetourRoutePayload.STREAM_CODEC, p -> fr.kodistan.interregne.client.routes.RetourRoute.put(p.attendu()));
        Net.toClient(r, RoadLinesPayload.TYPE, RoadLinesPayload.STREAM_CODEC, p -> fr.kodistan.interregne.client.walls.ClientRoads.put(p));
    }

    private RoutesNetwork()
    {
    }
}
