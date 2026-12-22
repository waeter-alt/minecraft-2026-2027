package fr.kodistan.interregne.music;

import io.netty.buffer.ByteBuf;
import io.netty.buffer.Unpooled;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * What the server tells the client survives the trip, and the fade reaches silence and full volume.
 */
class MusicSyncTest
{
    @Test
    void theCityZoneSurvivesTheTripToTheClient()
    {
        final CityZone zone = CityZone.square("minecraft:overworld", -120, 340, 61);
        final ByteBuf buf = Unpooled.buffer();
        CityZonePayload.STREAM_CODEC.encode(buf, CityZonePayload.of(zone));
        assertEquals(zone, CityZonePayload.STREAM_CODEC.decode(buf).zone());
    }

    @Test
    void noZoneSurvivesTheTripToo()
    {
        final ByteBuf buf = Unpooled.buffer();
        CityZonePayload.STREAM_CODEC.encode(buf, CityZonePayload.of(null));
        assertNull(CityZonePayload.STREAM_CODEC.decode(buf).zone(), "a removed zone must clear the client's copy");
    }

    @Test
    void theColonyPresenceSurvivesTheTrip()
    {
        final ByteBuf buf = Unpooled.buffer();
        ColonyPresencePayload.STREAM_CODEC.encode(buf, new ColonyPresencePayload(true, "Valbonne"));
        final ColonyPresencePayload back = ColonyPresencePayload.STREAM_CODEC.decode(buf);
        assertTrue(back.inColony());
        assertEquals("Valbonne", back.name());
    }

    @Test
    void theFadeGoesFromSilenceToFullAndBack()
    {
        float level = Fade.FLOOR;
        for (int i = 0; i < Fade.IN_TICKS; i++)
        {
            level = Fade.step(level, false);
        }
        assertEquals(1F, level, 0.0001F, "full volume after the fade in");
        for (int i = 0; i < Fade.OUT_TICKS; i++)
        {
            level = Fade.step(level, true);
        }
        assertEquals(0F, level, 0.0001F, "silent after the fade out, so the track can be stopped");
        assertEquals(0F, Fade.step(0F, true), "it never goes below zero");
        assertEquals(1F, Fade.step(1F, false), "nor above one");
    }
}
