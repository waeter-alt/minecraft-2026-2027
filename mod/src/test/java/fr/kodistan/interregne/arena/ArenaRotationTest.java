package fr.kodistan.interregne.arena;

import org.junit.jupiter.api.Test;

import java.time.Clock;
import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneOffset;
import java.util.List;
import java.util.Optional;
import java.util.Set;
import java.util.function.Predicate;

import static org.junit.jupiter.api.Assertions.assertEquals;

/**
 * One arena a day, Monday first, at Paris time; the admins' forcing; an arena that cannot open leaves its day empty.
 */
class ArenaRotationTest
{
    private static final List<String> ROTATION = ArenaRotation.parse("croissant, feu,jungle,piege,abysses,tenebres,portes");
    private static final Predicate<String> ALL = id -> true;
    private static final LocalDate MONDAY = LocalDate.of(2026, 11, 30);

    @Test
    void eachDayHasItsArena()
    {
        for (int day = 0; day < 7; day++)
        {
            assertEquals(Optional.of(ROTATION.get(day)), ArenaRotation.open(MONDAY.plusDays(day), ArenaRotation.Forcing.AUTO, ROTATION, ALL));
        }
        assertEquals(Optional.of("croissant"), ArenaRotation.open(MONDAY.plusDays(7), ArenaRotation.Forcing.AUTO, ROTATION, ALL), "next Monday");
    }

    @Test
    void theDayChangesAtMidnightInParis()
    {
        // Sunday 23:30 UTC is already Monday 00:30 in Paris
        final Clock clock = Clock.fixed(Instant.parse("2026-11-29T23:30:00Z"), ZoneOffset.UTC);
        assertEquals(MONDAY, ArenaRotation.today(clock));
    }

    @Test
    void forcingOpensTheChosenArenaUntilAuto()
    {
        final LocalDate sunday = MONDAY.plusDays(6);
        assertEquals(Optional.of("feu"), ArenaRotation.open(sunday, ArenaRotation.Forcing.open("feu"), ROTATION, ALL));
        assertEquals(Optional.empty(), ArenaRotation.open(sunday, ArenaRotation.Forcing.CLOSED, ROTATION, ALL));
        assertEquals(Optional.of("portes"), ArenaRotation.open(sunday, ArenaRotation.Forcing.AUTO, ROTATION, ALL), "back to the rotation");
    }

    @Test
    void anArenaThatCannotOpenLeavesItsDayEmpty()
    {
        final Predicate<String> onlyPortes = Set.of("portes")::contains;
        final LocalDate wednesday = MONDAY.plusDays(2);
        assertEquals(Optional.empty(), ArenaRotation.open(wednesday, ArenaRotation.Forcing.AUTO, ROTATION, onlyPortes),
          "the jungle is inactive: no arena that day, not the next one in the list");
        assertEquals(Optional.empty(), ArenaRotation.open(wednesday, ArenaRotation.Forcing.open("jungle"), ROTATION, onlyPortes),
          "even forced, an inactive arena stays closed");
        assertEquals(Optional.of("portes"), ArenaRotation.open(MONDAY.plusDays(6), ArenaRotation.Forcing.AUTO, ROTATION, onlyPortes));
    }

    @Test
    void aShortRotationLeavesTheLastDaysEmpty()
    {
        final List<String> three = ArenaRotation.parse("portes,feu,,jungle");
        assertEquals(List.of("portes", "feu", "jungle"), three);
        assertEquals(Optional.empty(), ArenaRotation.open(MONDAY.plusDays(5), ArenaRotation.Forcing.AUTO, three, ALL));
    }
}
