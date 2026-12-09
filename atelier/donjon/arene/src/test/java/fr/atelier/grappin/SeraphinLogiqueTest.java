// [claude-build] Tests de la logique de combat du Seraphin (aucune dependance a Minecraft).
package fr.atelier.grappin;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import org.junit.jupiter.api.Test;

class SeraphinLogiqueTest {
    @Test
    void phaseBasculeALaMoitieDeLaVie() {
        assertEquals(1, SeraphinLogique.phase(300f, 300f));
        assertEquals(1, SeraphinLogique.phase(151f, 300f));
        assertEquals(2, SeraphinLogique.phase(150f, 300f));
        assertEquals(2, SeraphinLogique.phase(0f, 300f));
    }

    @Test
    void ailesFermeesReduisentLesDegats() {
        assertEquals(1.0, SeraphinLogique.facteurDegats(true, 0.3, false), 1e-9);
        assertEquals(0.3, SeraphinLogique.facteurDegats(false, 0.3, false), 1e-9);
    }

    /** Luca (8/12) : le mini-boss paraissait plus dur que le Roc. Dans la Tour, tout le touche pleinement, comme le Roc. */
    @Test
    void dansLaTourLesAilesFermeesNeProtegentPlus() {
        assertEquals(1.0, SeraphinLogique.facteurDegats(false, 0.3, true), 1e-9);
        assertEquals(1.0, SeraphinLogique.facteurDegats(true, 0.3, true), 1e-9);
    }

    @Test
    void phaseDeuxDoubleLesRayonsEtAccelere() {
        assertEquals(1, SeraphinLogique.nombreRayons(1, false));
        assertEquals(2, SeraphinLogique.nombreRayons(2, false));
        assertEquals(90, SeraphinLogique.recharge(1, 90));
        assertEquals(60, SeraphinLogique.recharge(2, 90));
    }

    /** « Plongeon d'abord » : dans la Tour, pas de rayon en phase 1, un seul en phase 2. Ailleurs, rien ne change. */
    @Test
    void dansLaTourLeRayonAttendLaPhaseDeuxEtResteSeul() {
        assertFalse(SeraphinLogique.rayonPermis(1, true));
        assertTrue(SeraphinLogique.rayonPermis(2, true));
        assertTrue(SeraphinLogique.rayonPermis(1, false));
        assertEquals(1, SeraphinLogique.nombreRayons(2, true));
    }

    @Test
    void sonAreneRameneToutPointDansLeCylindreSousLePlafond() {
        // centre (-15.5, 44.5), rayon 10, plafond 84
        assertArrayEquals(new double[] {-13.5, 70, 44.5}, SeraphinLogique.dansLArene(-13.5, 70, 44.5, -15.5, 44.5, 10, 84), 1e-9);
        assertArrayEquals(new double[] {-9.5, 70, 52.5}, SeraphinLogique.dansLArene(14.5, 70, 84.5, -15.5, 44.5, 10, 84), 1e-9);   // 30 et 40 : ramene a 10
        assertArrayEquals(new double[] {-15.5, 84, 44.5}, SeraphinLogique.dansLArene(-15.5, 99, 44.5, -15.5, 44.5, 10, 84), 1e-9);  // au centre exact
        assertArrayEquals(new double[] {-15.5, 20, 34.5}, SeraphinLogique.dansLArene(-15.5, 20, -100, -15.5, 44.5, 10, 84), 1e-9);  // pas de plancher
    }

    @Test
    void eventailSymetrique() {
        assertArrayEquals(new double[] {0}, SeraphinLogique.anglesEventail(1, 60), 1e-9);
        assertEquals(0, SeraphinLogique.anglesEventail(0, 60).length);
        assertEquals(0, SeraphinLogique.anglesEventail(-3, 60).length);
        assertArrayEquals(new double[] {-30, -15, 0, 15, 30}, SeraphinLogique.anglesEventail(5, 60), 1e-9);
    }
}
