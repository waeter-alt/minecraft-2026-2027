package fr.kodistan.interregne.arena;

import org.junit.jupiter.api.Test;

import java.time.Clock;
import java.time.Instant;
import java.time.ZoneOffset;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** The players inside are told a minute before midnight (Paris time) that the arena changes, once, and only if it does. */
class ArenaMidnightWarningTest
{
    private static Clock at(final String utc)
    {
        return Clock.fixed(Instant.parse(utc), ZoneOffset.UTC);
    }

    @Test
    void midnightIsParisMidnight()
    {
        // Winter: Paris is UTC+1, so 22:59:00 UTC is 23:59:00 in Paris
        assertEquals(60, ArenaRuntime.secondsToMidnight(at("2026-12-16T22:59:00Z")));
        // Summer: UTC+2
        assertEquals(30, ArenaRuntime.secondsToMidnight(at("2026-07-01T21:59:30Z")));
    }

    @Test
    void toldAMinuteBeforeWhenTheArenaChanges()
    {
        assertTrue(ArenaRuntime.warnNow(60, "feu", "jungle", false));
        assertTrue(ArenaRuntime.warnNow(5, "feu", null, false), "no arena tomorrow: they are sent home too");
        assertFalse(ArenaRuntime.warnNow(61, "feu", "jungle", false), "too early");
    }

    @Test
    void notToldTwiceNorWhenNothingChanges()
    {
        assertFalse(ArenaRuntime.warnNow(30, "feu", "jungle", true), "already told today");
        assertFalse(ArenaRuntime.warnNow(30, "feu", "feu", false), "same arena tomorrow (a forcing): nobody leaves");
        assertFalse(ArenaRuntime.warnNow(30, null, "jungle", false), "no arena open");
    }
}
