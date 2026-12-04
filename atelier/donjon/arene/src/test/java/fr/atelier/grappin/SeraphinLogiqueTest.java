// [claude-build] Tests de la logique de combat du Seraphin (aucune dependance a Minecraft).
package fr.atelier.grappin;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;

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
        assertEquals(1.0, SeraphinLogique.facteurDegats(true, 0.3), 1e-9);
        assertEquals(0.3, SeraphinLogique.facteurDegats(false, 0.3), 1e-9);
    }

    @Test
    void phaseDeuxDoubleLesRayonsEtAccelere() {
        assertEquals(1, SeraphinLogique.nombreRayons(1));
        assertEquals(2, SeraphinLogique.nombreRayons(2));
        assertEquals(90, SeraphinLogique.recharge(1, 90));
        assertEquals(60, SeraphinLogique.recharge(2, 90));
    }

    @Test
    void auSiegeSeulUnPlongeonSurLOeilOuvertLeBlesse() {
        assertEquals(30f, SeraphinLogique.degatsSiege(true, true, true, 300f, 5), 0.01f);
        assertEquals(0f, SeraphinLogique.degatsSiege(false, true, true, 300f, 5));     // une fleche, une explosion
        assertEquals(0f, SeraphinLogique.degatsSiege(true, false, true, 300f, 5));     // un coup porte depuis le sol
        assertEquals(0f, SeraphinLogique.degatsSiege(true, true, false, 300f, 5));     // oeil ferme
    }

    @Test
    void autantDePlongeonsQueRegleOuvrentLaPhaseDeuxPuisLeTuent() {
        for (int parPhase = 1; parPhase <= 20; parPhase++) {
            float vie = 300f;
            int coups = 0, phaseDeux = 0;
            while (vie > 0 && coups < 100) {
                vie -= SeraphinLogique.degatsSiege(true, true, true, 300f, parPhase);
                coups++;
                if (phaseDeux == 0 && SeraphinLogique.phase(vie, 300f) == 2) {
                    phaseDeux = coups;
                }
            }
            assertEquals(parPhase, phaseDeux, "phase 2 avec " + parPhase + " par phase");
            assertEquals(2 * parPhase, coups, "mort avec " + parPhase + " par phase");
        }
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
