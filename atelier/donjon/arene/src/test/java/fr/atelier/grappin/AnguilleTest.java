// [claude-build] Les reglages de l'anguille des conduites (secteur A de la Station) : elle mord, puis se replie deux secondes.
package fr.atelier.grappin;

import static org.junit.jupiter.api.Assertions.assertEquals;

import org.junit.jupiter.api.Test;

class AnguilleTest {
    @Test
    void vieEtDegats() {
        assertEquals(14.0, AnguilleLogique.VIE);
        assertEquals(5.0, AnguilleLogique.DEGATS);
    }

    @Test
    void mordPuisSeReplie() {
        assertEquals(40, AnguilleLogique.REPLI_TICKS);
    }
}
