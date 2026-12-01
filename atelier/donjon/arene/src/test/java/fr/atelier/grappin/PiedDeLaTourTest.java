// [claude-build] Les regles du pied de la Tour (version 1) : qui le courant du pertuis pousse, et combien de temps tourne une roue a aubes.
package fr.atelier.grappin;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import org.junit.jupiter.api.Test;

class PiedDeLaTourTest {
    /** La Station ne change pas : qui marche au fond ou touche presque le sol n'est pas pousse, qui flotte l'est. */
    @Test
    void leCourantDeLaStationNePousseQueQuiFlotte() {
        assertTrue(CourantEauCalcul.pousse(false, false, true));
        assertFalse(CourantEauCalcul.pousse(false, false, false));
        assertFalse(CourantEauCalcul.pousse(false, true, false));
    }

    /** Le pertuis de la Tour : seul le lest permet de le remonter, meme en rasant le fond sans la cape. */
    @Test
    void lePertuisPousseToutLeMondeSaufQuiEstLeste() {
        assertTrue(CourantEauCalcul.pousse(true, false, true));
        assertTrue(CourantEauCalcul.pousse(true, false, false));
        assertFalse(CourantEauCalcul.pousse(true, true, false));
        assertFalse(CourantEauCalcul.pousse(true, true, true));
    }

    /** Au pertuis, aucune nage ne remonte le courant (pas meme les tourbillons enchaines, plus rapides que lui) : le recul rend ce qui a
     *  ete gagne contre lui, puis ajoute sa vitesse. Au-dela de 3 blocs en un tick ce n'est plus de la nage : on ne le rend pas. */
    @Test
    void auPertuisLeReculAnnuleCeQuOnAGagne() {
        assertEquals(0.8, CourantEauCalcul.recul(0.0, 0.8), 1e-9);
        assertEquals(2.4, CourantEauCalcul.recul(-1.6, 0.8), 1e-9);
        assertEquals(0.8, CourantEauCalcul.recul(0.3, 0.8), 1e-9);
        assertEquals(3.8, CourantEauCalcul.recul(-40.0, 0.8), 1e-9);
    }

    @Test
    void uneRoueTourneVingtCinqSecondesPuisSArrete() {
        int elan = RoueCalcul.DUREE;
        assertEquals(25, elan);
        long temps = 0;
        int secondes = 0;
        while (RoueCalcul.tourne(elan, false)) {
            temps += RoueCalcul.PERIODE;
            int apres = RoueCalcul.apres(elan, false, temps);
            secondes += elan - apres;
            elan = apres;
            assertTrue(temps < 20 * 40, "la roue ne s'arrete pas");
        }
        assertEquals(25, secondes);
        assertTrue(temps >= 20 * 24 && temps <= 20 * 26, "arret au bout de " + temps / 20.0 + " s");
    }

    @Test
    void uneRoueFixeeParLesDeuxSoufflesNeSArretePlus() {
        assertEquals(0, RoueCalcul.apres(0, true, 40));
        assertEquals(12, RoueCalcul.apres(12, true, 40));
        assertTrue(RoueCalcul.tourne(0, true));
        assertFalse(RoueCalcul.tourne(0, false));
    }
}
