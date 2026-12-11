// [claude-build] Les reglages du baigneur noye (Hall de la Station) : plus solide qu'un zombie, il frappe pareil et ralentit un instant.
package fr.atelier.grappin;

import static org.junit.jupiter.api.Assertions.assertEquals;

import org.junit.jupiter.api.Test;

class BaigneurNoyeTest {
    @Test
    void vieEtDegats() {
        assertEquals(24.0, BaigneurNoyeLogique.VIE);
        assertEquals(4.0, BaigneurNoyeLogique.DEGATS);
    }

    @Test
    void agrippeRalentit() {
        assertEquals(20, BaigneurNoyeLogique.RALENTI_TICKS);
        assertEquals(0, BaigneurNoyeLogique.RALENTI_AMPLIFICATEUR);         // lenteur I
    }
}
