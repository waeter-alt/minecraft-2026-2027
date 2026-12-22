package fr.kodistan.interregne.warehouse;

import org.junit.jupiter.api.Test;

import java.util.ArrayList;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

class CircleTurnsTest
{
    @Test
    void aBusyCityShowsEveryHutInTurnAFewAtATime()
    {
        for (final int most : new int[] {1, 2, 3})
        {
            final CircleTurns<Integer, Integer> turns = new CircleTurns<>();
            final int huts = 30;
            final int[] shown = new int[huts];
            // How many turns had been given when each hut got in the line, -1 out of it
            final int[] since = new int[huts];
            java.util.Arrays.fill(since, -1);
            int given = 0;
            final List<Long> open = new ArrayList<>();
            for (long tick = 0; tick < 20_000; tick++)
            {
                // Every hut sends something every ten seconds, some are brought something too
                final int hut = (int) (tick % 200 * huts / 200);
                turns.offer(hut, false, hut);
                since[hut] = since[hut] < 0 ? given : since[hut];
                if (tick % 20 == 0)
                {
                    final int brought = (int) (tick * 7 / 20 % huts);
                    turns.offer(brought, true, brought);
                    since[brought] = since[brought] < 0 ? given : since[brought];
                }
                final CircleTurns.Turn<Integer> turn = turns.poll(tick, most);
                final long now = tick;
                open.removeIf(end -> end <= now);
                if (turn != null)
                {
                    final int served = turn.in() != null ? turn.in() : turn.out();
                    assertTrue(given - since[served] < huts, "hut " + served + " let " + (given - since[served]) + " others go first");
                    since[served] = -1;
                    shown[served]++;
                    given++;
                    open.add(tick + turn.ticks());
                }
                assertTrue(open.size() <= most, open.size() + " circles at tick " + tick);
            }
            for (final int count : shown)
            {
                assertTrue(count > 0);
            }
        }
    }

    @Test
    void aHutAloneIsShownAtOnceWithItsLastGoodsBothWays()
    {
        final CircleTurns<String, String> turns = new CircleTurns<>();
        assertTrue(turns.idle(0));
        turns.offer("mill", true, "wheat");
        turns.offer("mill", false, "old flour");
        turns.offer("mill", false, "flour");
        final CircleTurns.Turn<String> turn = turns.poll(5, 3);
        assertEquals(new CircleTurns.Turn<>("wheat", "flour"), turn);
        assertNull(turns.poll(500, 3));
        assertTrue(turns.idle(500));
    }

    @Test
    void noneAllowedNoneShown()
    {
        final CircleTurns<String, String> turns = new CircleTurns<>();
        turns.offer("mill", true, "wheat");
        assertNull(turns.poll(0, 0));
        assertTrue(turns.idle(0));
    }
}
