// [claude-build] Le moulinet de la chambre des rotors (Luca, 12/12 : « revoie leurs animations, soigne bien l'animation ») : il prend le vent
// en douceur, tourne avec des rafales sans jamais s'arreter ni repartir en arriere, et finit sur sa lancee quand le souffle s'en va.
package fr.atelier.grappin;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import org.junit.jupiter.api.Test;

class MoulinetCalculTest {
    /** Fait tourner le moulinet `ticks` ticks par images de 1/3 de tick (60 images par seconde), a partir du temps t0. */
    private static float tourner(MoulinetCalcul m, float t0, float ticks, boolean vent) {
        float t = t0;
        for (int i = 0; i < Math.round(ticks * 3); i++) {
            t += 1 / 3F;
            m.avancer(t, vent);
        }
        return t;
    }

    @Test
    void unMoulinetQuOnDecouvreDejaAuVentTourneDejaAPleineVitesse() {
        MoulinetCalcul m = new MoulinetCalcul(0);
        m.avancer(100, true);
        assertEquals(MoulinetCalcul.VITESSE, m.vitesse, MoulinetCalcul.VITESSE * 0.3F);
        MoulinetCalcul arrete = new MoulinetCalcul(0);
        arrete.avancer(100, false);
        assertEquals(0F, arrete.vitesse, 1e-6);
    }

    @Test
    void auVentIlDemarreEnDouceurEnUneSecondeEtDemie() {
        MoulinetCalcul m = new MoulinetCalcul(0);
        float t = tourner(m, 0, 2, false);
        t = tourner(m, t, 10, true);                                                         // une demi-seconde
        assertTrue(m.vitesse > 0.15F * MoulinetCalcul.VITESSE && m.vitesse < 0.6F * MoulinetCalcul.VITESSE, "vitesse " + m.vitesse);
        tourner(m, t, 50, true);                                                             // trois secondes en tout
        assertTrue(m.vitesse > 0.8F * MoulinetCalcul.VITESSE, "vitesse " + m.vitesse);
    }

    @Test
    void lesRafalesFontVarierSaVitesseSansJamaisLArreterNiLeFaireReculer() {
        MoulinetCalcul m = new MoulinetCalcul(12345L);
        float t = tourner(m, 0, 100, true);
        float min = Float.MAX_VALUE, max = 0, avant = m.angleTotal;
        for (int i = 0; i < 1200; i++) {                                                     // une minute
            t += 1;
            m.avancer(t, true);
            min = Math.min(min, m.vitesse);
            max = Math.max(max, m.vitesse);
            assertTrue(m.angleTotal > avant);
            avant = m.angleTotal;
        }
        assertTrue(max - min > 0.12F * MoulinetCalcul.VITESSE, "rafales " + min + ".." + max);
        assertTrue(min > 0.65F * MoulinetCalcul.VITESSE && max < 1.35F * MoulinetCalcul.VITESSE, "rafales " + min + ".." + max);
    }

    @Test
    void sansVentIlFinitSurSaLanceeEnTroisSecondes() {
        MoulinetCalcul m = new MoulinetCalcul(0);
        float t = tourner(m, 0, 100, true);
        t = tourner(m, t, 20, false);                                                        // une seconde apres
        assertTrue(m.vitesse > 0.2F * MoulinetCalcul.VITESSE, "vitesse " + m.vitesse);
        tourner(m, t, 60, false);                                                            // quatre secondes apres
        assertTrue(m.vitesse < 0.05F, "vitesse " + m.vitesse);
    }

    @Test
    void deuxMoulinetsVoisinsNeTournentPasAuMemeRythme() {
        MoulinetCalcul a = new MoulinetCalcul(1L), b = new MoulinetCalcul(2L);
        tourner(a, 0, 200, true);
        tourner(b, 0, 200, true);
        assertTrue(Math.abs(a.vitesse - b.vitesse) > 0.01F || Math.abs(a.angle - b.angle) > 5, a.angle + " / " + b.angle);
    }

    @Test
    void uneImageQuiSeFaitAttendreNeLeFaitPasBondir() {
        MoulinetCalcul m = new MoulinetCalcul(0);
        float t = tourner(m, 0, 100, true);
        float avant = m.angleTotal;
        m.avancer(t + 200, true);                                                            // le jeu a gele dix secondes
        assertTrue(m.angleTotal - avant <= 5 * 1.4F * MoulinetCalcul.VITESSE, "bond " + (m.angleTotal - avant));
        assertTrue(m.angle >= 0 && m.angle < 360);
    }
}
