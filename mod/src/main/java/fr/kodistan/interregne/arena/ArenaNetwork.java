package fr.kodistan.interregne.arena;

import fr.kodistan.interregne.network.ArenaActivityPayload;
import fr.kodistan.interregne.network.ArenaCampsPayload;
import fr.kodistan.interregne.network.ArenaDeathPayload;
import fr.kodistan.interregne.network.ArenaEventPayload;
import fr.kodistan.interregne.network.ArenaSpawnChoicePayload;
import fr.kodistan.interregne.network.Net;
import net.neoforged.neoforge.network.registration.PayloadRegistrar;

public final class ArenaNetwork
{
    public static void register(final PayloadRegistrar r)
    {
        Net.toClient(r, ArenaDeathPayload.TYPE, ArenaDeathPayload.STREAM_CODEC, p -> fr.kodistan.interregne.client.arena.ClientArena.onDeathState(p));
        Net.toClient(r, ArenaCampsPayload.TYPE, ArenaCampsPayload.STREAM_CODEC, p -> fr.kodistan.interregne.client.arena.ClientArena.setCamps(p.camps()));
        Net.toClient(r, ArenaEventPayload.TYPE, ArenaEventPayload.STREAM_CODEC, p -> fr.kodistan.interregne.client.arena.ClientArena.onEvent(p));
        r.playToServer(ArenaSpawnChoicePayload.TYPE, ArenaSpawnChoicePayload.STREAM_CODEC, ArenaDeath::onChoice);
        r.playToServer(ArenaActivityPayload.TYPE, ArenaActivityPayload.STREAM_CODEC, ArenaScoring::onClientActivity);
    }

    private ArenaNetwork()
    {
    }
}
