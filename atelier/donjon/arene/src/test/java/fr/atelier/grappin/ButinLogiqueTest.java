package fr.atelier.grappin;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.EnumMap;
import java.util.Map;
import java.util.Random;

import org.junit.jupiter.api.Test;

import fr.atelier.grappin.ButinLogique.Rarete;

class ButinLogiqueTest {
    @Test
    void lesChancesFont100() {
        assertEquals(100, ButinLogique.RARETES.stream().mapToInt(r -> r.chances).sum());
        assertEquals(Rarete.COMMUN, ButinLogique.rarete(0));
        assertEquals(Rarete.COMMUN, ButinLogique.rarete(59));
        assertEquals(Rarete.RARE, ButinLogique.rarete(60));
        assertEquals(Rarete.RARE, ButinLogique.rarete(84));
        assertEquals(Rarete.EPIQUE, ButinLogique.rarete(85));
        assertEquals(Rarete.EPIQUE, ButinLogique.rarete(96));
        assertEquals(Rarete.LEGENDAIRE, ButinLogique.rarete(97));
        assertEquals(Rarete.LEGENDAIRE, ButinLogique.rarete(99));
    }

    @Test
    void dixMilleTirages() {
        Random hasard = new Random();
        Map<Rarete, Integer> vus = new EnumMap<>(Rarete.class);
        int n = 10000;
        for (int i = 0; i < n; i++) {
            vus.merge(ButinLogique.rarete(hasard.nextInt(100)), 1, Integer::sum);
        }
        for (Rarete r : ButinLogique.RARETES) {
            double part = vus.getOrDefault(r, 0) * 100.0 / n;
            assertTrue(Math.abs(part - r.chances) < 2.0, r + " sort " + part + " % au lieu de " + r.chances + " %");
        }
    }

    @Test
    void rareteSansObjet() {
        assertEquals(Rarete.RARE, ButinLogique.disponible(Rarete.LEGENDAIRE, i -> i == 1));
        assertEquals(Rarete.EPIQUE, ButinLogique.disponible(Rarete.COMMUN, i -> i == 2));
        assertEquals(Rarete.LEGENDAIRE, ButinLogique.disponible(Rarete.LEGENDAIRE, i -> true));
        assertNull(ButinLogique.disponible(Rarete.RARE, i -> false));
    }

    @Test
    void poidsDansLaRoue() {
        assertEquals(800, ButinLogique.poids(Rarete.COMMUN, 75));
        assertEquals(1, ButinLogique.poids(Rarete.LEGENDAIRE, 69000));
        assertTrue(ButinLogique.poids(Rarete.LEGENDAIRE, 69) < ButinLogique.poids(Rarete.COMMUN, 75));
    }
}
