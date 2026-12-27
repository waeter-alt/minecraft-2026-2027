package fr.kodistan.interregne.client.hut;

import org.junit.jupiter.api.Test;

import java.util.Set;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

class SuiviCaravaneTest
{
    private static final double VITESSE = 3;

    /** The server answers twice a second, late or early: between two frames the icon never jumps nor goes back. */
    @Test
    void avanceSansACoupEntreDeuxEnvois()
    {
        final SuiviCaravane suivi = new SuiviCaravane();
        double derniere = 0;
        double pasMax = 0;
        for (int ms = 0; ms <= 60_000; ms += 16)
        {
            // The packet of each half second, delayed by 0 to 90 ms
            if (ms % 496 == 0)
            {
                suivi.recu(1, VITESSE * Math.max(0, ms - ms / 496 % 4 * 30) / 1000.0, VITESSE, 400, ms);
            }
            final double montree = suivi.position(1, VITESSE, ms);
            assertTrue(montree >= derniere, "recul à " + ms + " ms");
            pasMax = Math.max(pasMax, montree - derniere);
            derniere = montree;
        }
        assertTrue(pasMax <= VITESSE * 1.5 * 0.016 + 1.0E-9, "à-coup de " + pasMax);
        assertEquals(VITESSE * 60, derniere, 1);
    }

    @Test
    void arreteeQuandLEscorteSeBat()
    {
        final SuiviCaravane suivi = new SuiviCaravane();
        suivi.recu(1, 100, VITESSE, 400, 0);
        suivi.recu(1, 101.5, 0, 400, 500);
        suivi.position(1, VITESSE, 1_500);
        for (int ms = 1_500; ms < 10_000; ms += 100)
        {
            assertEquals(101.5, suivi.position(1, VITESSE, ms), 1.0E-9);
        }
    }

    @Test
    void sansNouvellesElleSArreteEtNeDepassePasLaFin()
    {
        final SuiviCaravane suivi = new SuiviCaravane();
        suivi.recu(1, 100, VITESSE, 400, 0);
        assertEquals(104.5, suivi.position(1, VITESSE, 60_000), 1.0E-9);
        suivi.recu(2, 399, VITESSE, 400, 0);
        assertEquals(400, suivi.position(2, VITESSE, 1_000), 1.0E-9);
    }

    /** The window opened again after a while: straight to where the caravan is. */
    @Test
    void unGrandEcartEstRattrapeDUnCoup()
    {
        final SuiviCaravane suivi = new SuiviCaravane();
        suivi.recu(1, 10, VITESSE, 400, 0);
        suivi.recu(1, 200, VITESSE, 400, 60_000);
        assertEquals(200, suivi.position(1, VITESSE, 60_000), 1.0E-9);
        suivi.garder(Set.of());
        assertEquals(0, suivi.position(1, VITESSE, 60_000));
    }

    @Test
    void minutesArrondiesAuDessus()
    {
        assertEquals(1, SuiviCaravane.minutes(0, VITESSE));
        assertEquals(1, SuiviCaravane.minutes(180, VITESSE));
        assertEquals(2, SuiviCaravane.minutes(181, VITESSE));
        assertEquals(7, SuiviCaravane.minutes(1_260, VITESSE));
    }
}
