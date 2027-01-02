package fr.kodistan.interregne.arena;

import fr.kodistan.interregne.arena.gimmick.ArenaEventClock;
import fr.kodistan.interregne.arena.gimmick.ArenaEventClock.Phase;
import fr.kodistan.interregne.arena.gimmick.ArenaEventClock.Spec;
import fr.kodistan.interregne.arena.gimmick.ArenaEventClock.Transition;
import org.junit.jupiter.api.Test;

import java.util.List;
import java.util.Random;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * The calendar of the arena events: rest, warning, active, end, again; never two at once; the dev forcing.
 */
class ArenaEventClockTest
{
    private static final Spec BLIZZARD = new Spec("blizzard", 100, 100, 20, 40);
    private static final Spec FRENZY = new Spec("frenesie", 110, 110, 0, 30);

    @Test
    void anEventRestsWarnsRunsAndRestsAgain()
    {
        final ArenaEventClock clock = new ArenaEventClock(List.of(BLIZZARD), new Random(1));
        assertEquals(List.of(), clock.tick(99));
        assertEquals(1, clock.dueIn("blizzard"));
        assertEquals(List.of(new Transition("blizzard", Phase.WARNING)), clock.tick(1));
        assertEquals(new ArenaEventClock.Status("blizzard", Phase.WARNING, 20, 20), clock.status());
        clock.tick(5);
        assertEquals(15, clock.status().ticksLeft());
        assertEquals(List.of(new Transition("blizzard", Phase.ACTIVE)), clock.tick(15));
        assertEquals(new ArenaEventClock.Status("blizzard", Phase.ACTIVE, 40, 40), clock.status());
        assertEquals(List.of(new Transition("blizzard", Phase.END)), clock.tick(40));
        assertFalse(clock.status().running());
        // Its own rest again, not stretched by the gap kept between two different events
        assertEquals(100, clock.dueIn("blizzard"));
        assertEquals(List.of(new Transition("blizzard", Phase.WARNING)), clock.tick(100));
    }

    @Test
    void anEventWithoutWarningStartsActive()
    {
        final ArenaEventClock clock = new ArenaEventClock(List.of(FRENZY), new Random(1));
        assertEquals(List.of(new Transition("frenesie", Phase.ACTIVE)), clock.tick(110));
        assertEquals(30, clock.status().phaseTicks());
    }

    @Test
    void twoEventsNeverOverlap()
    {
        // Rests longer than the gap, as in play (the shortest real rest is 80 s)
        final Spec blizzard = new Spec("blizzard", 300, 300, 20, 40);
        final Spec frenzy = new Spec("frenesie", 310, 310, 0, 30);
        final ArenaEventClock clock = new ArenaEventClock(List.of(blizzard, frenzy), new Random(1));
        final List<Transition> first = clock.tick(300 + 20 + 40);
        assertEquals(List.of(new Transition("blizzard", Phase.WARNING), new Transition("blizzard", Phase.ACTIVE),
          new Transition("blizzard", Phase.END)), first);
        // The Frenzy fell due at 310, during the Blizzard: it waits for its end, then for the gap
        assertEquals(ArenaEventClock.GAP_TICKS, clock.dueIn("frenesie"));
        assertEquals(List.of(), clock.tick(ArenaEventClock.GAP_TICKS - 1));
        assertEquals(List.of(new Transition("frenesie", Phase.ACTIVE)), clock.tick(1));
        // And nothing else starts while it runs
        for (int t = 0; t < 29; t++)
        {
            for (final Transition transition : clock.tick(1))
            {
                assertEquals("frenesie", transition.event());
            }
        }
        assertEquals(List.of(new Transition("frenesie", Phase.END)), clock.tick(1));
    }

    @Test
    void aForcedEventEndsTheOneRunningFirst()
    {
        final ArenaEventClock clock = new ArenaEventClock(List.of(BLIZZARD, FRENZY), new Random(1));
        clock.tick(100);
        assertEquals("blizzard", clock.status().event());
        assertEquals(List.of(new Transition("blizzard", Phase.END), new Transition("frenesie", Phase.ACTIVE)),
          clock.force("frenesie", Phase.ACTIVE));
        assertEquals(List.of(new Transition("frenesie", Phase.END)), clock.force("frenesie", Phase.END));
        assertEquals(List.of(), clock.force("frenesie", Phase.END), "ending an event at rest changes nothing");
    }

    @Test
    void aForcedWarningGoesStraightToActive()
    {
        final ArenaEventClock clock = new ArenaEventClock(List.of(BLIZZARD), new Random(1));
        assertEquals(List.of(new Transition("blizzard", Phase.WARNING)), clock.force("blizzard", Phase.WARNING));
        assertEquals(List.of(new Transition("blizzard", Phase.ACTIVE)), clock.force("blizzard", Phase.ACTIVE));
        assertEquals(Phase.ACTIVE, clock.status().phase());
        assertThrows(IllegalArgumentException.class, () -> clock.force("eruption", Phase.ACTIVE));
    }

    @Test
    void stoppingEndsWhatRuns()
    {
        final ArenaEventClock clock = new ArenaEventClock(List.of(BLIZZARD), new Random(1));
        assertEquals(List.of(), clock.stop());
        clock.tick(130);
        assertEquals(List.of(new Transition("blizzard", Phase.END)), clock.stop());
        assertFalse(clock.status().running());
    }

    @Test
    void restsStayWithinTheirBounds()
    {
        final Spec spec = Spec.around("orage", 120, 0.2, 5, 20);
        assertEquals(96 * 20, spec.minRestTicks());
        assertEquals(144 * 20, spec.maxRestTicks());
        assertEquals(100, spec.warningTicks());
        assertEquals(400, spec.durationTicks());
        final Spec between = Spec.between("panne", 160, 100, 3, 15);
        assertEquals(100 * 20, between.minRestTicks());
        assertEquals(160 * 20, between.maxRestTicks());
        for (int seed = 0; seed < 50; seed++)
        {
            final ArenaEventClock clock = new ArenaEventClock(List.of(spec), new Random(seed));
            final int due = clock.dueIn("orage");
            assertTrue(due >= spec.minRestTicks() && due <= spec.maxRestTicks(), "rest " + due);
        }
        assertThrows(IllegalArgumentException.class, () -> new Spec("x", 10, 5, 0, 1));
    }

    @Test
    void noEventIsAQuietClock()
    {
        final ArenaEventClock clock = new ArenaEventClock(List.of(), new Random(1));
        assertEquals(List.of(), clock.tick(10_000));
        assertEquals(ArenaEventClock.Status.REST, clock.status());
    }

    @Test
    void theNextEventMovesWithTheClock()
    {
        final ArenaEventClock clock = new ArenaEventClock(List.of(BLIZZARD, FRENZY), new Random(1));
        assertEquals(new ArenaEventClock.Next("blizzard", 120, 20), clock.next());
        clock.tick(105);
        assertEquals(new ArenaEventClock.Next("blizzard", 15, 20), clock.next(), "during its warning");
        clock.force("blizzard", Phase.ACTIVE);
        assertNull(clock.next(), "while one is active, its end moves the others");
        clock.stop();
        // The Blizzard rests again (100 + 20); the Frenzy, due 5 ticks later, is held back by the gap
        assertEquals(new ArenaEventClock.Next("blizzard", 120, 20), clock.next());
        assertEquals(ArenaEventClock.GAP_TICKS, clock.dueIn("frenesie"));
        assertNull(new ArenaEventClock(List.of(), new Random(1)).next());
    }
}
