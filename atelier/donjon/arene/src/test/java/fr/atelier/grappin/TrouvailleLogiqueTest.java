package fr.atelier.grappin;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import org.junit.jupiter.api.Test;

class TrouvailleLogiqueTest {
    @Test
    void lesEtapesSeSuivent() {
        assertEquals(TrouvailleLogique.Etape.APPROCHE, TrouvailleLogique.etape(0));
        assertEquals(TrouvailleLogique.Etape.OUVERTURE, TrouvailleLogique.etape(TrouvailleLogique.OUVERTURE));
        assertEquals(TrouvailleLogique.Etape.LEVER, TrouvailleLogique.etape(TrouvailleLogique.LEVER));
        assertEquals(TrouvailleLogique.Etape.FIN, TrouvailleLogique.etape(TrouvailleLogique.FIN));
        assertTrue(TrouvailleLogique.OUVERTURE < TrouvailleLogique.LEVER && TrouvailleLogique.LEVER < TrouvailleLogique.FIN);
        assertTrue(TrouvailleLogique.FIN <= 100, "la trouvaille ne doit pas durer plus de 5 s");
    }

    @Test
    void laLumiereMonteDuCoffre() {
        assertEquals(0.0, TrouvailleLogique.hauteurLumiere(0));
        assertTrue(TrouvailleLogique.hauteurLumiere(TrouvailleLogique.OUVERTURE + 10) > 0);
        assertEquals(2.5, TrouvailleLogique.hauteurLumiere(TrouvailleLogique.LEVER), 1e-9);
        assertEquals(2.5, TrouvailleLogique.hauteurLumiere(TrouvailleLogique.FIN - 1), 1e-9);
    }

    @Test
    void leJoueurSeRetourne() {
        assertEquals(-180.0F, TrouvailleLogique.dosAuCoffre(0.0F));
        assertEquals(0.0F, TrouvailleLogique.dosAuCoffre(-180.0F));
        assertEquals(-90.0F, TrouvailleLogique.dosAuCoffre(90.0F));
        assertEquals(90.0F, TrouvailleLogique.dosAuCoffre(-90.0F));
    }
}
