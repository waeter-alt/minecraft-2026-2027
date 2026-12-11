// [claude-build] Les calculs des courants d'air : ce qu'ils font a la vitesse verticale d'une paravoile et la poussee de travers.
package fr.atelier.grappin;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import org.junit.jupiter.api.Test;

class CourantAirCalculTest {
    private static final double CHUTE = -0.09, MONTEE = 0.35, RABATTANT = 0.45, PAS = 0.3;

    private static CourantAirCalcul vent(int dx, int dy, int dz, int force) {
        CourantAirCalcul v = new CourantAirCalcul();
        v.ajouter(dx, dy, dz, force);
        return v;
    }

    @Test
    void sansCourantRienNeChange() {
        CourantAirCalcul v = new CourantAirCalcul();
        assertFalse(v.vertical());
        assertEquals(CHUTE, v.vitesseVerticale(CHUTE, MONTEE, RABATTANT, PAS), 1e-9);
        assertArrayEquals(new double[] {0, 0}, v.travers(0.25, PAS), 1e-9);
    }

    @Test
    void laForceDeuxDonneLaVitesseReglee() {
        assertEquals(0.35, vent(0, 1, 0, 2).vitesseVerticale(CHUTE, MONTEE, RABATTANT, PAS), 1e-9);
        assertEquals(-0.45, vent(0, -1, 0, 2).vitesseVerticale(CHUTE, MONTEE, RABATTANT, PAS), 1e-9);
        assertArrayEquals(new double[] {0.25, 0}, vent(1, 0, 0, 2).travers(0.25, PAS), 1e-9);
        assertArrayEquals(new double[] {0, -0.25}, vent(0, 0, -1, 2).travers(0.25, PAS), 1e-9);
    }

    @Test
    void laForceAffaiblitOuRenforce() {
        assertEquals(0.35 * 0.7, vent(0, 1, 0, 1).vitesseVerticale(CHUTE, MONTEE, RABATTANT, PAS), 1e-9);
        assertEquals(0.35 * 1.3, vent(0, 1, 0, 3).vitesseVerticale(CHUTE, MONTEE, RABATTANT, PAS), 1e-9);
        assertArrayEquals(new double[] {-0.25 * 1.3, 0}, vent(-1, 0, 0, 3).travers(0.25, PAS), 1e-9);
    }

    /** Plusieurs blocs du meme courant touchent le joueur a la fois : le plus fort compte, ils ne s'ajoutent pas. */
    @Test
    void deuxBlocsDuMemeCourantNeSAjoutentPas() {
        CourantAirCalcul v = vent(1, 0, 0, 1);
        v.ajouter(1, 0, 0, 3);
        v.ajouter(1, 0, 0, 2);
        assertArrayEquals(new double[] {0.25 * 1.3, 0}, v.travers(0.25, PAS), 1e-9);
    }

    @Test
    void deuxCourantsOpposesSAnnulentEtDeuxCroisesSeCombinent() {
        CourantAirCalcul v = vent(1, 0, 0, 2);
        v.ajouter(-1, 0, 0, 2);
        v.ajouter(0, 0, 1, 2);
        assertArrayEquals(new double[] {0, 0.25}, v.travers(0.25, PAS), 1e-9);
    }

    @Test
    void leRabattantLemporteSurLaMontee() {
        CourantAirCalcul v = vent(0, 1, 0, 3);
        v.ajouter(0, -1, 0, 1);
        assertTrue(v.vertical());
        assertEquals(-0.45 * 0.7, v.vitesseVerticale(CHUTE, MONTEE, RABATTANT, PAS), 1e-9);
    }

    /** La retenue : dans un courant qui monte, sans toucher Avancer, la paravoile reste au-dessus de sa place (on monte au lieu de traverser). */
    @Test
    void sansAvancerUnCourantMontantRetientLaPoussee() {
        CourantAirCalcul v = vent(0, 1, 0, 2);
        assertEquals(0.0, v.poussee(0.75, 0, 0.0), 1e-9);          // aucune touche
        assertEquals(0.0, v.poussee(0.35, -1, 0.0), 1e-9);         // Reculer : pareil (en vue de dos il fait demi-tour au lieu de freiner)
        assertEquals(0.75 * 0.4, v.poussee(0.75, 0, 0.4), 1e-9);   // le reglage garde une part de la poussee
    }

    @Test
    void avecAvancerOnSortDuCourant() {
        assertEquals(1.0, vent(0, 1, 0, 2).poussee(1.0, 1, 0.0), 1e-9);
    }

    @Test
    void horsDUnCourantMontantLaPousseeNeChangePas() {
        assertEquals(0.75, new CourantAirCalcul().poussee(0.75, 0, 0.0), 1e-9);
        assertEquals(0.75, vent(0, -1, 0, 2).poussee(0.75, 0, 0.0), 1e-9);
        assertEquals(0.75, vent(1, 0, 0, 2).poussee(0.75, 0, 0.0), 1e-9);
        CourantAirCalcul rabattu = vent(0, 1, 0, 3);               // un rabattant l'emporte sur la montee : plus rien ne retient
        rabattu.ajouter(0, -1, 0, 1);
        assertEquals(0.75, rabattu.poussee(0.75, 0, 0.0), 1e-9);
    }

    /** Un courant de travers ne touche pas a la descente, un courant vertical ne deporte pas. */
    @Test
    void chacunSonAxe() {
        assertFalse(vent(1, 0, 0, 3).vertical());
        assertEquals(CHUTE, vent(1, 0, 0, 3).vitesseVerticale(CHUTE, MONTEE, RABATTANT, PAS), 1e-9);
        assertArrayEquals(new double[] {0, 0}, vent(0, 1, 0, 3).travers(0.25, PAS), 1e-9);
    }
}
