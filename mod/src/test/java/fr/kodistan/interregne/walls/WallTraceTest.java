package fr.kodistan.interregne.walls;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

class WallTraceTest
{
    @Test
    void unBatimentNeSePosePasSurLaMuraille()
    {
        final java.util.List<WallTrace.Point> carre = java.util.List.of(new WallTrace.Point(0, 0), new WallTrace.Point(40, 0), new WallTrace.Point(40, 40),
          new WallTrace.Point(0, 40));
        final int demi = WallLevels.WIDTH / 2;
        assertTrue(WallTrace.touche(carre, true, 35, 10, 50, 25), "à cheval sur le mur");
        assertFalse(WallTrace.touche(carre, true, 10, 10, 25, 25), "au milieu de la ville");
        assertTrue(WallTrace.touche(carre, true, 10, 10, 40 - demi, 25), "contre l'épaisseur du mur");
        assertFalse(WallTrace.touche(carre, true, 10, 10, 39 - demi, 25), "juste à côté");
        assertTrue(WallTrace.touche(carre, true, 0, 10, 5, 12), "le côté qui ferme le tour");
        assertFalse(WallTrace.touche(carre, false, 0, 10, 5, 12), "un tour resté ouvert");
    }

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
