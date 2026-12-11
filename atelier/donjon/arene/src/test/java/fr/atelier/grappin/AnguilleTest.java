// [claude-build] Les reglages de l'anguille des conduites (secteur A de la Station) : elle mord, puis se replie deux secondes.
package fr.atelier.grappin;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import org.junit.jupiter.api.Test;

class AnguilleTest {
    @Test
    void vieEtDegats() {
        assertEquals(14.0, AnguilleLogique.VIE);
        assertEquals(5.0, AnguilleLogique.DEGATS);
    }

    @Test
    void nageCommeUnGardienPasPlusVite() {
        // Nage pousse de 0.1 x la vitesse par tick, freinee a 0.9 : a 1.1 elle depassait 18 blocs/s (relecture du 11/12)
        assertTrue(AnguilleLogique.VITESSE <= 0.6, "vitesse " + AnguilleLogique.VITESSE);
    }

    @Test
    void mordPuisSeReplie() {
        assertEquals(40, AnguilleLogique.REPLI_TICKS);
    }
}
