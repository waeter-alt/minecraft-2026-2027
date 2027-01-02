package fr.kodistan.interregne.politics;

import fr.kodistan.interregne.network.*;
import net.neoforged.neoforge.network.registration.PayloadRegistrar;

public final class PoliticsNetwork
{
    public static void register(final PayloadRegistrar r)
    {
        r.playToServer(ThroneActionPayload.TYPE, ThroneActionPayload.STREAM_CODEC, ThroneBlock::onAction);
        Net.toClient(r, OpenThronePayload.TYPE, OpenThronePayload.STREAM_CODEC, p -> fr.kodistan.interregne.client.blocks.ThroneScreen.open(p));
        r.playToServer(BoardRefreshPayload.TYPE, BoardRefreshPayload.STREAM_CODEC, IntendantBoardBlock::onRefresh);
        Net.toClient(r, OpenBoardPayload.TYPE, OpenBoardPayload.STREAM_CODEC, p -> fr.kodistan.interregne.client.blocks.BoardScreen.open(p));
        Net.toClient(r, InfluenceSyncPayload.TYPE, InfluenceSyncPayload.STREAM_CODEC,
          p -> fr.kodistan.interregne.client.hud.InterregneHud.setInfluence(p.influence(), p.delta(), p.colony()));
        r.playToServer(DiplomacyActionPayload.TYPE, DiplomacyActionPayload.STREAM_CODEC, Alliances::onAction);
        r.playToServer(AttaquerPayload.TYPE, AttaquerPayload.STREAM_CODEC, Guerres::onAttaquer);
        Net.toClient(r, DiplomacySyncPayload.TYPE, DiplomacySyncPayload.STREAM_CODEC, p -> fr.kodistan.interregne.client.hut.ClientDiplomacy.put(p));
    }

    private PoliticsNetwork()
    {
    }
}
