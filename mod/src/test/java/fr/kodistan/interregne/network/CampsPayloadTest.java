package fr.kodistan.interregne.network;

import fr.kodistan.interregne.war.Camps;
import io.netty.buffer.Unpooled;
import it.unimi.dsi.fastutil.ints.IntOpenHashSet;
import net.minecraft.network.FriendlyByteBuf;
import org.junit.jupiter.api.Test;

import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

class CampsPayloadTest
{
    @Test
    void allerRetour()
    {
        final CampsPayload payload = new CampsPayload(new IntOpenHashSet(new int[] {3, 900, 70000}), new IntOpenHashSet(new int[] {12}),
          Map.of(4, Camps.Etendard.TIEN, 7, Camps.Etendard.ENNEMI));
        assertEquals(payload, retour(payload), "le même contenu doit être égal, sinon il repart à chaque passage");
        assertFalse(payload.vide());
        assertTrue(retour(CampsPayload.VIDE).vide());
        assertEquals(CampsPayload.VIDE, retour(CampsPayload.VIDE));
    }

    private static CampsPayload retour(final CampsPayload payload)
    {
        final FriendlyByteBuf buf = new FriendlyByteBuf(Unpooled.buffer());
        CampsPayload.STREAM_CODEC.encode(buf, payload);
        final CampsPayload lu = CampsPayload.STREAM_CODEC.decode(buf);
        assertEquals(0, buf.readableBytes());
        return lu;
    }
}
