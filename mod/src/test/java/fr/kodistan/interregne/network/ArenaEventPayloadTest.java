package fr.kodistan.interregne.network;

import io.netty.buffer.Unpooled;
import org.junit.jupiter.api.Test;

import java.util.UUID;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** The kill feed line survives the trip to the client, including whether the kill paid. */
class ArenaEventPayloadTest
{
    private static ArenaEventPayload roundTrip(final ArenaEventPayload sent)
    {
        final var buf = Unpooled.buffer();
        ArenaEventPayload.STREAM_CODEC.encode(buf, sent);
        return ArenaEventPayload.STREAM_CODEC.decode(buf);
    }

    @Test
    void anUnpaidKillKeepsTheKillersSeriesAndSaysItPaidNothing()
    {
        final UUID killer = UUID.randomUUID();
        final UUID victim = UUID.randomUUID();
        final ArenaEventPayload sent = new ArenaEventPayload(ArenaEventPayload.Kind.KILL, killer, "a", 2, victim, "b", 3, 4, 0, false, false);
        final ArenaEventPayload got = roundTrip(sent);
        assertEquals(sent, got);
        assertFalse(got.paid());
        assertEquals(4, got.streak());
    }

    @Test
    void aPaidKillSaysSo()
    {
        final ArenaEventPayload sent = new ArenaEventPayload(ArenaEventPayload.Kind.FIRST_BLOOD, UUID.randomUUID(), "a", -1, UUID.randomUUID(),
          "b", -1, 1, 0, false, true);
        assertTrue(roundTrip(sent).paid());
    }
}
