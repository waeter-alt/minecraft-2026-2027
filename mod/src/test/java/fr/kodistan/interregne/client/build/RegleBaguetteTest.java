package fr.kodistan.interregne.client.build;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;

class RegleBaguetteTest
{
    private static final String TROP_PRES = "Trop près de la cité impériale : éloigne-toi encore de 40 blocs.";

    private static String refus(final boolean admin, final String ville, final boolean surSesTerres, final Integer distance, final boolean cite,
      final boolean chezAutrui, final String fondation)
    {
        return RegleBaguette.refus(new RegleBaguette.Lieu(admin, ville, surSesTerres, distance, cite, chezAutrui, fondation));
    }

    @Test
    void dansSaVilleElleSOuvre()
    {
        assertNull(refus(false, "Brumeval", true, 30, false, true, null));
    }

    @Test
    void horsDeSaVilleElleDitOuRentrer()
    {
        assertEquals("Rentre à Brumeval pour construire (240 blocs)", refus(false, "Brumeval", false, 240, false, false, null));
        assertEquals("Rentre à Brumeval pour construire", refus(false, "Brumeval", false, null, false, false, null));
        assertEquals("Rentre dans ta ville pour construire", refus(false, "", false, null, true, true, null));
    }

    @Test
    void sansVilleElleSOuvrePourChercherUnEndroit()
    {
        assertNull(refus(false, null, false, null, false, false, null));
        // Too close to the city but out of it: the view helps him find the way to an allowed spot
        assertNull(refus(false, null, false, null, false, false, TROP_PRES));
    }

    @Test
    void sansVilleElleResteFermeeDansLaCiteEtChezLesAutres()
    {
        assertEquals(TROP_PRES, refus(false, null, false, null, true, false, TROP_PRES));
        assertEquals("Sors de la cité impériale pour fonder ta ville", refus(false, null, false, null, true, false, null));
        assertEquals("Éloigne-toi de cette ville pour fonder la tienne", refus(false, null, false, null, false, true, null));
    }

    @Test
    void unAdminLOuvrePartout()
    {
        assertNull(refus(true, "Brumeval", false, 900, true, true, TROP_PRES));
    }
}
