package fr.kodistan.interregne.arena;

import org.junit.jupiter.api.Test;

import java.time.LocalDate;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** The arena opens a new day with a clean score, even when yesterday's arena is still the one open. */
class ArenaRuntimeDayTest
{
    private static final LocalDate MONDAY = LocalDate.of(2026, 12, 7);

    @Test
    void theFirstLookIsANewDay()
    {
        assertTrue(ArenaRuntime.dayChanged(null, MONDAY));
    }

    @Test
    void theSameDayIsNotANewOne()
    {
        assertFalse(ArenaRuntime.dayChanged(MONDAY, MONDAY));
    }

    @Test
    void aNewDayIsANewDayEvenForTheSameArena()
    {
        assertTrue(ArenaRuntime.dayChanged(MONDAY, MONDAY.plusDays(1)));
    }
}
