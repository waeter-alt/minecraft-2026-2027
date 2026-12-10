package fr.atelier.grappin;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import org.junit.jupiter.api.Test;

class RocLogiqueTest {
    private static final double[][] MATS = {{-10.5, 113, -10.5}, {11.5, 113, -10.5}, {-10.5, 113, 11.5}, {11.5, 113, 11.5}};

    @Test
    void jamaisDeuxRafalesDeSuite() {
        for (int i = 0; i < 1000; i++) {
            assertNotEquals(RocLogique.Attaque.RAFALE, RocLogique.attaque(i / 1000.0, RocLogique.Attaque.RAFALE), "u = " + i / 1000.0);
        }
    }

    @Test
    void jamaisDeuxTrombesDeSuite() {
        for (int i = 0; i < 1000; i++) {
            assertNotEquals(RocLogique.Attaque.TROMBE, RocLogique.attaque(i / 1000.0, RocLogique.Attaque.TROMBE), "u = " + i / 1000.0);
        }
    }

    /** Piqué 35 %, rafale 25 %, plumes 20 %, trombe 20 % (fiche 4.25.0). */
    @Test
    void lesPoidsDesAttaques() {
        assertEquals(RocLogique.Attaque.PIQUE, RocLogique.attaque(0.34, RocLogique.Attaque.PIQUE));
        assertEquals(RocLogique.Attaque.RAFALE, RocLogique.attaque(0.36, RocLogique.Attaque.PIQUE));
        assertEquals(RocLogique.Attaque.RAFALE, RocLogique.attaque(0.59, RocLogique.Attaque.PIQUE));
        assertEquals(RocLogique.Attaque.PLUMES, RocLogique.attaque(0.61, RocLogique.Attaque.PIQUE));
        assertEquals(RocLogique.Attaque.PLUMES, RocLogique.attaque(0.79, RocLogique.Attaque.PIQUE));
        assertEquals(RocLogique.Attaque.TROMBE, RocLogique.attaque(0.81, RocLogique.Attaque.PIQUE));
        assertEquals(RocLogique.Attaque.TROMBE, RocLogique.attaque(0.999, RocLogique.Attaque.PIQUE));
    }

    /** Apres une rafale, les trois autres gardent leurs proportions : 0,35 / 0,20 / 0,20 sur 0,75. */
    @Test
    void apresUneRafaleLesAutresGardentLeursProportions() {
        assertEquals(RocLogique.Attaque.PIQUE, RocLogique.attaque(0.46, RocLogique.Attaque.RAFALE));
        assertEquals(RocLogique.Attaque.PLUMES, RocLogique.attaque(0.48, RocLogique.Attaque.RAFALE));
        assertEquals(RocLogique.Attaque.PLUMES, RocLogique.attaque(0.73, RocLogique.Attaque.RAFALE));
        assertEquals(RocLogique.Attaque.TROMBE, RocLogique.attaque(0.74, RocLogique.Attaque.RAFALE));
        assertEquals(RocLogique.Attaque.RAFALE, RocLogique.attaque(0.50, RocLogique.Attaque.TROMBE));
    }

    @Test
    void unSouffleToutesLesQuatreOuCinqAttaques() {
        assertFalse(RocLogique.souffle(3, 0));
        assertTrue(RocLogique.souffle(4, 0.2));
        assertFalse(RocLogique.souffle(4, 0.8));
        assertTrue(RocLogique.souffle(5, 0.99));
    }

    @Test
    void leMatLePlusLoinDeLaCible() {
        assertEquals(0, RocLogique.matLePlusLoin(MATS, 8, 9));
        assertEquals(3, RocLogique.matLePlusLoin(MATS, -8, -9));
    }

    @Test
    void depuisLaHuneSonCorpsEstAPortee() {
        for (double[] mat : MATS) {
            for (int k = 0; k < 8; k++) {
                double a = Math.toRadians(45 * k);
                double dx = mat[0] + 20 * Math.cos(a), dz = mat[2] + 20 * Math.sin(a);
                double[] joueur = RocLogique.arrivee(mat, dx, dz);
                double[] corps = RocLogique.perchoir(mat, dx, dz);
                double d = RocLogique.distanceBoite(joueur, corps, 4, 3);
                assertTrue(d <= 3.0, "mat " + mat[0] + "," + mat[2] + " direction " + 45 * k + " : " + d);
            }
        }
    }

    @Test
    void onArriveSurLaHune() {
        for (double[] mat : MATS) {
            for (int k = 0; k < 8; k++) {
                double a = Math.toRadians(45 * k);
                double[] j = RocLogique.arrivee(mat, mat[0] + 15 * Math.cos(a), mat[2] + 15 * Math.sin(a));
                assertTrue(Math.abs(j[0] - mat[0]) <= 2.5 && Math.abs(j[2] - mat[2]) <= 2.5, "hors de la hune : " + j[0] + "," + j[2]);
                assertEquals(mat[1] - 2, j[1], 1e-9);
            }
        }
    }

    @Test
    void lePerchoirEstDeLAutreCoteDuMat() {
        double[] mat = MATS[0];
        double[] corps = RocLogique.perchoir(mat, mat[0] + 10, mat[2]);
        assertEquals(mat[0] - 1.5, corps[0], 1e-9);
        assertEquals(mat[1] - 2, corps[1], 1e-9);
        assertEquals(mat[2], corps[2], 1e-9);
        double[] auPied = RocLogique.perchoir(mat, mat[0], mat[2]);           // tire depuis l'axe : un cote quelconque, pas de NaN
        assertFalse(Double.isNaN(auPied[0]) || Double.isNaN(auPied[2]));
    }

    @Test
    void laLaisseRameneDansLaCouronne() {
        double[] p = SeraphinLogique.dansLArene(30, 140, 0, 0, 0, 22.4, 116);
        assertTrue(Math.hypot(p[0], p[2]) <= 22.4 + 1e-9);
        assertEquals(116, p[1], 1e-9);
    }

    @Test
    void piecesSymetriquesEtTournees() {
        double[][] p = RocLogique.piecesDecalees(0, false);
        assertEquals(6, p.length);
        assertEquals(-p[RocLogique.AILE_D_EXT][0], p[RocLogique.AILE_G_EXT][0], 1e-9);
        assertEquals(7.25, Math.abs(p[RocLogique.AILE_G_EXT][0]), 1e-9);
        assertTrue(p[RocLogique.TETE][2] > 3 && p[RocLogique.QUEUE][2] < -3, "la tete devant, la queue derriere");
        double[][] q = RocLogique.piecesDecalees(90, false);
        assertEquals(p[RocLogique.AILE_G_EXT][0], q[RocLogique.AILE_G_EXT][2], 1e-9);           // un quart de tour : le cote devient l'avant
        assertEquals(-p[RocLogique.AILE_G_EXT][2], q[RocLogique.AILE_G_EXT][0], 1e-9);
        for (double[] piece : RocLogique.piecesDecalees(0, true)) {
            assertTrue(Math.abs(piece[0]) <= 2.2, "aile repliee trop loin : " + piece[0]);
        }
    }

    @Test
    void lOmbreGrandit() {
        assertEquals(1, RocLogique.rayonOmbre(0, 30), 1e-9);
        assertEquals(3, RocLogique.rayonOmbre(30, 30), 1e-9);
        assertEquals(3, RocLogique.rayonOmbre(45, 30), 1e-9);
    }

    @Test
    void distanceAUneBoite() {
        assertEquals(0, RocLogique.distanceBoite(new double[] {0, 1, 0}, new double[] {0, 0, 0}, 4, 3), 1e-9);
        assertEquals(1, RocLogique.distanceBoite(new double[] {3, 1, 0}, new double[] {0, 0, 0}, 4, 3), 1e-9);
        assertEquals(1, RocLogique.distanceBoite(new double[] {0, 4, 0}, new double[] {0, 0, 0}, 4, 3), 1e-9);
    }
}
