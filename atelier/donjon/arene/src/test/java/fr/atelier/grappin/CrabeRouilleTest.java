// [claude-build] Les reglages du crabe de rouille (halle haute de la Station) : dur de face, fragile de dos, une pince qui repousse sans ejecter.
package fr.atelier.grappin;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import org.junit.jupiter.api.Test;

class CrabeRouilleTest {
    @Test
    void vieEtDegats() {
        assertEquals(30.0, CrabeRouilleLogique.VIE);
        assertEquals(6.0, CrabeRouilleLogique.DEGATS);
    }

    @Test
    void reculBorne() {
        assertTrue(CrabeRouilleLogique.RECUL > 0.0 && CrabeRouilleLogique.RECUL <= 1.2);
    }

    @Test
    void durDeFaceFragileDeDos() {
        assertEquals(0.5, CrabeRouilleLogique.facteur(1.0));                 // l'attaquant droit devant
        assertEquals(1.5, CrabeRouilleLogique.facteur(-1.0));                // dans son dos
        assertEquals(1.0, CrabeRouilleLogique.facteur(0.0));                 // de cote
    }
}
