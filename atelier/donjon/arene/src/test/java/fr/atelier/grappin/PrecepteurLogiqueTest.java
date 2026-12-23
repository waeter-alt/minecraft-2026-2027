// [claude-build] Les regles du Precepteur (boss du donjon TUTO) : trois phases par tiers de vie, jamais sautees d'un coup, et chacune ne
// blesse qu'avec la lecon qui y mene (grappin : de pres ; cape : dans l'eau ; paravoile : en l'air).
package fr.atelier.grappin;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import org.junit.jupiter.api.Test;

class PrecepteurLogiqueTest {
    private static final double MAX = PrecepteurLogique.VIE;

    @Test
    void troisPhases() {
        assertEquals(1, PrecepteurLogique.phase(MAX, MAX));
        assertEquals(2, PrecepteurLogique.phase(MAX * 0.5, MAX));
        assertEquals(3, PrecepteurLogique.phase(MAX * 0.2, MAX));
        assertEquals(2, PrecepteurLogique.phase(MAX * 2 / 3 - 0.001, MAX));
    }

    @Test
    void unCoupNeSauteJamaisUnePhase() {
        assertEquals(10.0, PrecepteurLogique.borner(MAX, 10.0, MAX), 1e-9);
        assertEquals(MAX - MAX * 2 / 3, PrecepteurLogique.borner(MAX, 500.0, MAX), 1e-9);
        assertEquals(MAX * 2 / 3 - MAX / 3, PrecepteurLogique.borner(MAX * 2 / 3, 500.0, MAX), 1e-9);
        assertEquals(500.0, PrecepteurLogique.borner(MAX / 3, 500.0, MAX), 1e-9);        // la derniere phase peut finir d'un coup
    }

    @Test
    void chaquePhaseSaLecon() {
        assertTrue(PrecepteurLogique.blesse(1, false, true, true));
        assertFalse(PrecepteurLogique.blesse(1, false, true, false));      // une fleche ne suffit pas : il faut monter au pilier
        assertTrue(PrecepteurLogique.blesse(2, true, false, true));
        assertFalse(PrecepteurLogique.blesse(2, false, true, true));       // depuis le bord du puits : rien
        assertTrue(PrecepteurLogique.blesse(3, false, false, true));       // en vol, de pres
        assertFalse(PrecepteurLogique.blesse(3, false, true, true));       // depuis le sol : rien
        assertFalse(PrecepteurLogique.blesse(3, false, false, false));
    }
}
