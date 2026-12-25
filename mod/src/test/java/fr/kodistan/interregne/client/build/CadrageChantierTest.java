package fr.kodistan.interregne.client.build;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;

class CadrageChantierTest
{
    @Test
    void unChantierEnVueNeBougePas()
    {
        assertEquals(0, BuildModeScreen.ramener(100, 200, 50, 300));
    }

    @Test
    void unChantierSousLesBoutonsRemonteJusteAssez()
    {
        assertEquals(-60, BuildModeScreen.ramener(260, 360, 50, 300));
        assertEquals(30, BuildModeScreen.ramener(20, 120, 50, 300));
    }

    @Test
    void unChantierTropGrandEstCentre()
    {
        assertEquals(-25, BuildModeScreen.ramener(0, 400, 50, 300));
    }
}
