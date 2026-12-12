package fr.kodistan.interregne.arena;

import org.junit.jupiter.api.Test;

import java.time.LocalDate;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * A failed automatic placing only skips the arena for the opening it broke: not the next week, and not after an
 * /arene importer that succeeds.
 */
class ArenaRuntimeTest
{
    private static final List<String> ROTATION = ArenaRotation.parse("croissant,feu,jungle,piege,abysses,tenebres,portes");
    private static final LocalDate MONDAY = LocalDate.of(2026, 11, 30);

    @Test
    void aFailureOnMondayDoesNotCloseTheNextMonday()
    {
        String failed = "croissant";
        for (int day = 0; day <= 7; day++)
        {
            final String target = ArenaRotation.open(MONDAY.plusDays(day), ArenaRotation.Forcing.AUTO, ROTATION, id -> true).orElse(null);
            failed = ArenaRuntime.failedFor(failed, target);
            if (day == 0)
            {
                assertEquals("croissant", failed, "the same Monday, the failure holds (no retry every second)");
            }
        }
        assertNull(failed, "next Monday, the Croissant must be placed again");
    }

    @Test
    void aClosedDayClearsTheFailure()
    {
        assertNull(ArenaRuntime.failedFor("croissant", null));
        assertNull(ArenaRuntime.failedFor(null, "croissant"));
    }

    @Test
    void aSuccessfulImportOpensTheArenaWhoseOpeningFailed()
    {
        assertTrue(ArenaRuntime.reopens("croissant", false, "croissant"), "/arene importer croissant after a failed opening");
        assertTrue(ArenaRuntime.reopens("croissant", true, null), "re-placing the open arena");
        assertFalse(ArenaRuntime.reopens("feu", false, "croissant"), "importing another arena opens nothing");
        assertFalse(ArenaRuntime.reopens("feu", false, null), "importing a closed arena opens nothing");
    }
}
