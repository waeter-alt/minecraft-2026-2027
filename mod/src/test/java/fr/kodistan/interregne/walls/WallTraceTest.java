package fr.kodistan.interregne.walls;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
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

    private static WallTrace carre()
    {
        final WallTrace trace = new WallTrace();
        trace.add(new WallTrace.Point(0, 0));
        trace.add(new WallTrace.Point(40, 0));
        trace.add(new WallTrace.Point(40, 40));
        trace.add(new WallTrace.Point(0, 40));
        return trace;
    }

    @Test
    void uneTourTenueAilleursComptePourUnChangement()
    {
        final WallTrace mur = carre();
        mur.close();
        final int avant = mur.version();
        assertFalse(mur.bougerait(1, null), "souris sur la carte : rien n'est montré");
        assertFalse(mur.bougerait(-1, new WallTrace.Point(9, 9)), "aucune tour en main");
        assertFalse(mur.bougerait(1, new WallTrace.Point(40, 0)), "à sa place : toujours une réparation");
        assertTrue(mur.bougerait(1, new WallTrace.Point(48, 0)), "ailleurs : une modification, avec son prix");
        assertEquals(avant, mur.version(), "la question ne change pas le tracé");
        mur.move(1, new WallTrace.Point(48, 0));
        assertTrue(mur.version() > avant);
        assertFalse(mur.bougerait(1, new WallTrace.Point(48, 0)), "posée : plus rien à bouger");
    }

    @Test
    void retirerUneTourGardeLeTraceFiniTantQuIlTient()
    {
        final WallTrace ferme = carre();
        ferme.close();
        final int avant = ferme.version();
        ferme.remove(1);
        assertTrue(ferme.version() > avant, "la muraille est à recalculer");
        assertTrue(ferme.closed(), "trois tours ferment encore");
        assertEquals(java.util.List.of(new WallTrace.Point(0, 0), new WallTrace.Point(40, 40), new WallTrace.Point(0, 40)), ferme.points());
        ferme.remove(0);
        assertFalse(ferme.done(), "deux tours ne ferment rien : le tracé reprend");
        assertEquals(2, ferme.points().size());

        final WallTrace ouvert = carre();
        ouvert.finish();
        ouvert.remove(3);
        ouvert.remove(0);
        assertTrue(ouvert.done(), "deux tours font encore un mur");
        ouvert.remove(0);
        assertFalse(ouvert.done());
        ouvert.remove(5);
        ouvert.remove(-1);
        assertEquals(1, ouvert.points().size(), "hors du tracé : rien");
        ouvert.remove(0);
        assertTrue(ouvert.isEmpty());
    }

    @Test
    void unEtatRepriseRendLeTraceEntier()
    {
        final WallTrace trace = carre();
        trace.close();
        final WallTrace.Etat etat = trace.etat();
        trace.move(0, new WallTrace.Point(-5, 0));
        trace.undo();
        assertEquals(new WallTrace.Point(0, 0), etat.points().getFirst(), "l'état gardé ne bouge pas avec le tracé");
        final int avant = trace.version();
        trace.reprendre(etat);
        assertTrue(trace.version() > avant);
        assertTrue(trace.closed());
        assertEquals(etat, trace.etat());
        trace.clear();
        assertEquals(4, etat.points().size());
    }
}
