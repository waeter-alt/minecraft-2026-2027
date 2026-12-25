package fr.kodistan.interregne.client.build;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;

class CadrageChantierTest
{
    @Test
    void unChantierEnVueNeBougePas()
    {
        assertEquals(0, BuildModeScreen.partSuffisante(part -> true));
    }

    @Test
    void unChantierSousLesBoutonsRemonteJusteAssez()
    {
        assertEquals(0.5, BuildModeScreen.partSuffisante(part -> part >= 0.48));
    }

    @Test
    void unChantierTropGrandLeDit()
    {
        assertEquals(-1, BuildModeScreen.partSuffisante(part -> false));
    }
}
