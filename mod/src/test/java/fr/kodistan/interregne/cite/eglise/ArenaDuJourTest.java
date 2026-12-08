package fr.kodistan.interregne.cite.eglise;

import com.google.gson.JsonParser;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;

import java.io.IOException;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.time.Clock;
import java.time.Instant;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;

/**
 * Which arena the arena portal leads to: one per day of the week, Paris time, Monday = 1. Midnight, the offset from
 * UTC and both changes of time.
 */
class ArenaDuJourTest
{
    private static final List<String> NAMES = List.of("Le Croissant", "Le Feu", "La Jungle", "Le Piège", "Les Abysses", "Les Ténèbres", "Les Portes");

    private static Instant paris(final int year, final int month, final int day, final int hour, final int minute, final int second)
    {
        return LocalDateTime.of(year, month, day, hour, minute, second).atZone(ArenaDuJour.PARIS).toInstant();
    }

    private static Instant utc(final String text)
    {
        return Instant.parse(text);
    }

    @AfterEach
    void restore()
    {
        ArenaDuJour.clock(null);
        PortalConfig.put(Map.of());
    }

    @Test
    void eachDayOfTheWeekAtNoonHasItsArena()
    {
        // 2026-12-07 is a Monday
        for (int d = 0; d < 7; d++)
        {
            assertEquals(d + 1, ArenaDuJour.jour(paris(2026, 12, 7 + d, 12, 0, 0)), "day " + (7 + d) + " December 2026");
        }
    }

    @Test
    void midnightInParisTurnsTheDay()
    {
        assertEquals(7, ArenaDuJour.jour(paris(2026, 12, 13, 23, 59, 59)), "Sunday 23:59:59");
        assertEquals(1, ArenaDuJour.jour(paris(2026, 12, 14, 0, 0, 0)), "Monday 00:00:00");
        assertEquals(1, ArenaDuJour.jour(paris(2026, 12, 8, 0, 0, 0).minusNanos(1)), "Monday 23:59:59.999");
        assertEquals(2, ArenaDuJour.jour(paris(2026, 12, 8, 0, 0, 0)), "Tuesday 00:00:00");
    }

    @Test
    void theDayIsParisNotUtc()
    {
        // Winter, UTC+1: Sunday 23:30 UTC is already Monday 00:30 in Paris
        assertEquals(1, ArenaDuJour.jour(utc("2026-12-13T23:30:00Z")));
        assertEquals(7, ArenaDuJour.jour(utc("2026-12-13T22:59:59Z")));
        // Summer, UTC+2: the day turns at 22:00 UTC
        assertEquals(1, ArenaDuJour.jour(utc("2026-07-05T22:00:00Z")));
        assertEquals(7, ArenaDuJour.jour(utc("2026-07-05T21:59:59Z")));
    }

    @Test
    void bothChangesOfTimeKeepTheRightDay()
    {
        // Last Sunday of March 2026: 02:00 Paris becomes 03:00, at 01:00 UTC
        assertEquals(7, ArenaDuJour.jour(paris(2026, 3, 29, 1, 59, 0)), "Sunday 01:59 before the change");
        assertEquals(7, ArenaDuJour.jour(paris(2026, 3, 29, 3, 0, 0)), "Sunday 03:00 after the change");
        assertEquals(utc("2026-03-29T01:00:00Z"), paris(2026, 3, 29, 3, 0, 0), "03:00 Paris is 01:00 UTC that night");
        assertEquals(1, ArenaDuJour.jour(utc("2026-03-29T22:00:00Z")), "the next midnight is at 22:00 UTC");
        assertEquals(7, ArenaDuJour.jour(utc("2026-03-29T21:59:59Z")));
        // Last Sunday of October 2026: 03:00 Paris becomes 02:00, at 01:00 UTC
        assertEquals(7, ArenaDuJour.jour(paris(2026, 10, 25, 1, 59, 0)), "Sunday 01:59 before the change");
        assertEquals(7, ArenaDuJour.jour(paris(2026, 10, 25, 3, 0, 0)), "Sunday 03:00 after the change");
        assertEquals(utc("2026-10-25T02:00:00Z"), paris(2026, 10, 25, 3, 0, 0), "03:00 Paris is 02:00 UTC that night");
        assertEquals(1, ArenaDuJour.jour(utc("2026-10-25T23:00:00Z")), "the next midnight is at 23:00 UTC");
        assertEquals(7, ArenaDuJour.jour(utc("2026-10-25T22:59:59Z")));
    }

    @Test
    void theReplaceableClockFreezesTheDay()
    {
        ArenaDuJour.clock(Clock.fixed(paris(2026, 12, 9, 12, 0, 0), ArenaDuJour.PARIS));
        assertEquals(3, ArenaDuJour.jour());
        ArenaDuJour.clock(null);
        assertEquals(ArenaDuJour.jour(Instant.now()), ArenaDuJour.jour());
    }

    @Test
    void theShippedConfigNamesTheSevenArenasOfSemaineMd() throws IOException
    {
        try (InputStream in = ArenaDuJourTest.class.getResourceAsStream("/data/interregne/cite_portails.json"))
        {
            assertNotNull(in);
            final List<String> warnings = new ArrayList<>();
            PortalConfig.put(PortalConfig.parse(JsonParser.parseReader(new InputStreamReader(in, StandardCharsets.UTF_8)), warnings::add));
            assertEquals(List.of(), warnings);
        }
        final PortalDefs.Def arena = PortalDefs.byId(PortalDefs.ARENA);
        for (int d = 0; d < 7; d++)
        {
            final Instant noon = paris(2026, 12, 7 + d, 12, 0, 0);
            assertEquals("Arène du jour : " + NAMES.get(d), PortalConfig.name(arena, noon), "the name on day " + (d + 1));
            assertNull(PortalConfig.destination(arena, noon), "no arena has a destination yet");
        }
        assertEquals("Arène du jour : Les Portes", PortalConfig.name(arena, paris(2026, 12, 13, 23, 59, 59)));
        assertEquals("Arène du jour : Le Croissant", PortalConfig.name(arena, paris(2026, 12, 14, 0, 0, 0)), "the name turns at midnight");
    }

    @Test
    void theDestinationIsTheOneOfTheDay()
    {
        final PortalConfig.Destination feu = new PortalConfig.Destination(net.minecraft.resources.ResourceLocation.parse("minecraft:overworld"), 256.5, 87, -312.5, 0f);
        PortalConfig.put(Map.of(PortalDefs.ARENA, new PortalConfig.Entry(null, null, Map.of(2, new PortalConfig.Entry("Le Feu", feu)))));
        final PortalDefs.Def arena = PortalDefs.byId(PortalDefs.ARENA);
        assertEquals(feu, PortalConfig.destination(arena, paris(2026, 12, 8, 12, 0, 0)), "Tuesday leads to Le Feu");
        assertNull(PortalConfig.destination(arena, paris(2026, 12, 9, 0, 0, 0)), "Wednesday has no destination");
        assertEquals("Arène du jour", PortalConfig.name(arena, paris(2026, 12, 9, 0, 0, 0)), "a day without a name keeps the plain name");
    }
}
