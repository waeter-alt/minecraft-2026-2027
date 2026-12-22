// [claude-build] Les filets de vent d'un courant d'air : plus le courant est fort, plus ils sont nombreux, rapides et longs ; chacun apparait
// en fondu, ondule a peine, puis s'efface (Luca, 10/12 : « plus visible et realiste » ; 12/12 : « rends l'animation des courants d'air plus
// visible » : plus nombreux, plus longs, plus marques, mais toujours transparents).
package fr.atelier.grappin;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import org.junit.jupiter.api.Test;

class FiletVentCalculTest {
    @Test
    void plusLeCourantEstFortPlusLesFiletsSontNombreuxRapidesEtLongs() {
        assertEquals(0.6, FiletVentCalcul.chance(1), 1e-9);
        assertEquals(0.85, FiletVentCalcul.chance(2), 1e-9);
        assertEquals(1.0, FiletVentCalcul.chance(3), 1e-9);
        assertEquals(0.25, FiletVentCalcul.vitesse(1), 1e-9);
        assertEquals(0.45, FiletVentCalcul.vitesse(3), 1e-9);
        assertEquals(2.0, FiletVentCalcul.longueur(1), 1e-9);
        assertEquals(2.8, FiletVentCalcul.longueur(3), 1e-9);
        for (int f = 1; f < 3; f++) {
            assertTrue(FiletVentCalcul.chance(f + 1) > FiletVentCalcul.chance(f));
            assertTrue(FiletVentCalcul.vitesse(f + 1) > FiletVentCalcul.vitesse(f));
            assertTrue(FiletVentCalcul.longueur(f + 1) > FiletVentCalcul.longueur(f));
        }
    }

    @Test
    void laParticuleRetrouveSaLongueurASaVitesse() {
        // le courant ne lui passe que sa vitesse : sa longueur doit s'en deduire
        for (int f = 1; f <= 3; f++) {
            assertEquals(FiletVentCalcul.longueur(f), FiletVentCalcul.longueurA(FiletVentCalcul.vitesse(f)), 1e-9);
        }
    }

    @Test
    void unFiletApparaitEnFonduEtSEfface() {
        int vie = 25;
        assertEquals(0f, FiletVentCalcul.opacite(0, vie), 1e-6);
        assertEquals(0f, FiletVentCalcul.opacite(vie, vie), 1e-6);
        assertEquals(FiletVentCalcul.OPACITE_MAX, FiletVentCalcul.opacite(vie * 0.4f, vie), 1e-6);
        assertTrue(FiletVentCalcul.OPACITE_MAX >= 0.75f && FiletVentCalcul.OPACITE_MAX <= 0.85f);   // bien marque, jamais opaque
        float avant = -1;
        for (float a = 0; a <= vie * 0.2f; a += 0.5f) {             // monte...
            float o = FiletVentCalcul.opacite(a, vie);
            assertTrue(o >= avant, "age " + a);
            avant = o;
        }
        for (float a = vie * 0.6f; a <= vie; a += 0.5f) {           // ...puis descend
            float o = FiletVentCalcul.opacite(a, vie);
            assertTrue(o <= avant + 1e-6, "age " + a);
            avant = o;
        }
        for (float a = -3; a <= vie + 3; a += 0.25f) {
            float o = FiletVentCalcul.opacite(a, vie);
            assertTrue(o >= 0 && o <= FiletVentCalcul.OPACITE_MAX, "age " + a);
        }
    }

    @Test
    void ilOnduleAPeine() {
        boolean bouge = false;
        for (float a = 0; a < 40; a += 0.5f) {
            for (float phase = 0; phase < 6.3f; phase += 0.7f) {
                float e = FiletVentCalcul.ecart(a, phase);
                assertTrue(Math.abs(e) <= 0.17f, a + " " + phase);
                bouge |= Math.abs(e - FiletVentCalcul.ecart(0, phase)) > 0.1f;
            }
        }
        assertTrue(bouge, "le filet doit onduler");
    }
}
