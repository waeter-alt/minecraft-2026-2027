// [claude-build] Les regles du Mannequin d'armes (mini-boss du donjon TUTO) : trois fuites (perchoir, fond, perchoir) aux seuils de sa vie,
// chacune ne blesse qu'avec l'objet qui y mene, et le perchoir tire au sort n'est jamais celui d'ou il vient.
package fr.atelier.grappin;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.HashSet;
import java.util.Set;

import org.junit.jupiter.api.Test;

class MannequinLogiqueTest {
    @Test
    void troisFuitesDansLOrdre() {
        assertEquals(MannequinLogique.PERCHE, MannequinLogique.refuge(0));
        assertEquals(MannequinLogique.FOND, MannequinLogique.refuge(1));
        assertEquals(MannequinLogique.PERCHE, MannequinLogique.refuge(2));
    }

    @Test
    void fuitAuSeuilFranchi() {
        double max = MannequinLogique.VIE;
        assertTrue(MannequinLogique.doitFuir(50, 44, max, 0));          // 75 % = 45
        assertFalse(MannequinLogique.doitFuir(50, 46, max, 0));
        assertFalse(MannequinLogique.doitFuir(44, 40, max, 0) && MannequinLogique.doitFuir(44, 40, max, 1));
        assertTrue(MannequinLogique.doitFuir(31, 29, max, 1));          // 50 % = 30
        assertTrue(MannequinLogique.doitFuir(16, 14, max, 2));          // 25 % = 15
        assertFalse(MannequinLogique.doitFuir(10, 5, max, 3));          // plus de fuite
        assertFalse(MannequinLogique.doitFuir(16, 0, max, 2));          // mort : il ne fuit pas
    }

    @Test
    void chaqueRefugeSonObjet() {
        assertTrue(MannequinLogique.blesse(MannequinLogique.SOL, false, false));       // au sol : tout le blesse
        assertTrue(MannequinLogique.blesse(MannequinLogique.PERCHE, false, true));     // perche : il faut monter (grappin) et frapper
        assertFalse(MannequinLogique.blesse(MannequinLogique.PERCHE, false, false));   // une fleche d'en bas ne suffit pas
        assertTrue(MannequinLogique.blesse(MannequinLogique.FOND, true, true));        // au fond : il faut plonger (cape lestee)
        assertFalse(MannequinLogique.blesse(MannequinLogique.FOND, false, true));
    }

    @Test
    void perchoirAuHasardJamaisLeMeme() {
        Set<Integer> vus = new HashSet<>();
        for (int i = 0; i < 100; i++) {
            int p = MannequinLogique.perchoir(4, 2, i / 100.0);
            assertNotEquals(2, p);
            assertTrue(p >= 0 && p < 4);
            vus.add(p);
        }
        assertEquals(3, vus.size());
        assertEquals(0, MannequinLogique.perchoir(1, 0, 0.7));
        assertTrue(MannequinLogique.perchoir(4, -1, 0.99) == 3);
    }
}
