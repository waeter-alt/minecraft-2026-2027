package fr.kodistan.interregne.music;

import fr.kodistan.interregne.network.Net;
import net.neoforged.neoforge.network.registration.PayloadRegistrar;

public final class MusicNetwork
{
    public static void register(final PayloadRegistrar r)
    {
        Net.toClient(r, CityZonePayload.TYPE, CityZonePayload.STREAM_CODEC,
          p -> fr.kodistan.interregne.client.music.ClientMusic.setCityZone(p.zone()));
        Net.toClient(r, ColonyPresencePayload.TYPE, ColonyPresencePayload.STREAM_CODEC,
          p -> fr.kodistan.interregne.client.music.ClientMusic.setColony(p.inColony(), p.name()));
        Net.toClient(r, DonjonPresencePayload.TYPE, DonjonPresencePayload.STREAM_CODEC,
          p -> fr.kodistan.interregne.client.music.ClientMusic.setDungeon(p.number()));
        Net.toClient(r, MiniJeuMusicPayload.TYPE, MiniJeuMusicPayload.STREAM_CODEC,
          p -> fr.kodistan.interregne.client.music.ClientMusic.setMiniGame(p.on(), p.track()));
        // Beside the city's zone it is measured from: the founding rules (colony/Fondation)
        Net.toClient(r, fr.kodistan.interregne.colony.FondationPayload.TYPE, fr.kodistan.interregne.colony.FondationPayload.STREAM_CODEC,
          p -> fr.kodistan.interregne.client.colony.ClientFondation.set(p));
        Net.toClient(r, fr.kodistan.interregne.colony.StructuresPayload.TYPE, fr.kodistan.interregne.colony.StructuresPayload.STREAM_CODEC,
          p -> fr.kodistan.interregne.client.colony.ClientFondation.structures(p));
    }

    private MusicNetwork()
    {
    }
}
