package fr.kodistan.interregne.walls;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

class WallTraceTest
{
    @Test
    void recliquerAuMemeEndroitFinitMemeQuandLaTourSEstCaleeAilleurs()
    {
        final WallTrace trace = new WallTrace();
        trace.add(new WallTrace.Point(0, 0));
        final WallTrace.Point souris = new WallTrace.Point(27, 8);
        assertFalse(trace.surDerniereTour(souris, null), "une seule tour : rien à finir");
        trace.add(trace.snap(souris, false));
        assertTrue(trace.points().getLast().distanceSq(souris) > 9, "la tour s'est calée loin de la souris");
        assertTrue(trace.surDerniereTour(souris, souris), "même clic : fini");
        assertTrue(trace.surDerniereTour(new WallTrace.Point(trace.points().getLast().x() + 2, 2), souris), "sur la tour : fini");
        assertFalse(trace.surDerniereTour(new WallTrace.Point(50, 0), souris), "plus loin : une nouvelle tour");
    }
}
