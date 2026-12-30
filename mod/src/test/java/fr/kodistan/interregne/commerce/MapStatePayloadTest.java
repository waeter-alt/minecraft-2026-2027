package fr.kodistan.interregne.commerce;

import io.netty.buffer.Unpooled;
import net.minecraft.core.RegistryAccess;
import net.minecraft.network.RegistryFriendlyByteBuf;
import org.junit.jupiter.api.Test;

import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;

/** The kingdom map's state survives the trip to the client, the imperial city and its Entrepôts included. */
class MapStatePayloadTest
{
    @Test
    void townsPlacesAndCaravansComeBackAsSent()
    {
        final MapStatePayload sent = new MapStatePayload(
          List.of(new MapStatePayload.Colony(3, "Ville de con", 640, 71, -410, 12)),
          List.of(new MapStatePayload.Place(MapStatePayload.CITE, "Cité impériale", 64, -70, -80, 70, 60),
            new MapStatePayload.Place(MapStatePayload.DOCK, "Entrepôts de la Couronne", 65, 0, 80, 0, 80)),
          List.of(new MapStatePayload.Caravan(9, 3, -1, "Ville de con → l'Hôtel des Ventes : 12 objets", 300, 68, -200, -90, 40, 2, false)));
        final RegistryFriendlyByteBuf buf = new RegistryFriendlyByteBuf(Unpooled.buffer(), RegistryAccess.EMPTY);
        MapStatePayload.STREAM_CODEC.encode(buf, sent);
        final MapStatePayload got = MapStatePayload.STREAM_CODEC.decode(buf);
        assertEquals(sent, got);
        assertEquals(0, got.places().getFirst().x());
        assertEquals(-10, got.places().getFirst().z());
    }
}
