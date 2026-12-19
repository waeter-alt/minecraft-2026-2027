package fr.kodistan.interregne.politics.membres;

import fr.kodistan.interregne.network.MembresActionPayload;
import fr.kodistan.interregne.network.MembresAvisPayload;
import fr.kodistan.interregne.network.MembresEtatPayload;
import fr.kodistan.interregne.network.MembresInvitationsPayload;
import fr.kodistan.interregne.network.MembresJoueursPayload;
import fr.kodistan.interregne.network.MembresListePayload;
import fr.kodistan.interregne.network.MembresReponsePayload;
import fr.kodistan.interregne.network.Net;
import net.neoforged.neoforge.network.registration.PayloadRegistrar;

public final class MembresNetwork
{
    public static void register(final PayloadRegistrar r)
    {
        r.playToServer(MembresActionPayload.TYPE, MembresActionPayload.STREAM_CODEC, Membres::onAction);
        r.playToServer(MembresListePayload.TYPE, MembresListePayload.STREAM_CODEC, Membres::onListe);
        Net.toClient(r, MembresEtatPayload.TYPE, MembresEtatPayload.STREAM_CODEC, p -> fr.kodistan.interregne.client.hut.membres.ClientMembres.recevoir(p));
        Net.toClient(r, MembresJoueursPayload.TYPE, MembresJoueursPayload.STREAM_CODEC, p -> fr.kodistan.interregne.client.hut.membres.ClientMembres.recevoir(p));
        Net.toClient(r, MembresInvitationsPayload.TYPE, MembresInvitationsPayload.STREAM_CODEC,
          p -> fr.kodistan.interregne.client.hut.membres.ClientMembres.recevoir(p));
        Net.toClient(r, MembresAvisPayload.TYPE, MembresAvisPayload.STREAM_CODEC, p -> fr.kodistan.interregne.client.hut.membres.ClientMembres.recevoir(p));
        Net.toClient(r, MembresReponsePayload.TYPE, MembresReponsePayload.STREAM_CODEC, p -> fr.kodistan.interregne.client.hut.membres.ClientMembres.recevoir(p));
    }

    private MembresNetwork()
    {
    }
}
