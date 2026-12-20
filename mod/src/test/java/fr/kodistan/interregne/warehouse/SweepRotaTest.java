package fr.kodistan.interregne.warehouse;

import org.junit.jupiter.api.Test;

import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.stream.IntStream;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

class SweepRotaTest
{
    @Test
    void everyHutKeepsItsPeriodAndTheLoadIsSpread()
    {
        for (final int huts : new int[] {1, 7, 30, 200, 450})
        {
            final int period = 200;
            final List<Integer> stops = IntStream.range(0, huts).boxed().toList();
            final SweepRota<Integer> rota = new SweepRota<>();
            final Map<Integer, Integer> last = new HashMap<>();
            final int[] turns = new int[huts];
            int most = 0;
            for (int tick = 0; tick < period * 5; tick++)
            {
                if (rota.over(period))
                {
                    rota.begin(stops, period);
                }
                int served = 0;
                for (Integer hut = rota.poll(); hut != null; hut = rota.poll())
                {
                    final Integer before = last.put(hut, tick);
                    assertTrue(before == null || tick - before == period, "hut " + hut + " waited " + (before == null ? 0 : tick - before));
                    turns[hut]++;
                    served++;
                }
                rota.step();
                most = Math.max(most, served);
            }
            for (final int count : turns)
            {
                assertEquals(5, count);
            }
            assertTrue(most <= (huts + period - 1) / period + 1, huts + " huts: " + most + " in one tick");
        }
    }

    @Test
    void aChangedPeriodOrAClearStartsOver()
    {
        final SweepRota<String> rota = new SweepRota<>();
        assertTrue(rota.over(200));
        rota.begin(List.of("a"), 200);
        assertEquals("a", rota.poll());
        assertTrue(rota.over(100));
        rota.clear();
        assertTrue(rota.over(200));
    }
}
