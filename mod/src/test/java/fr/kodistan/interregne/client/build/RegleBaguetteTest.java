package fr.kodistan.interregne.client.build;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;

class RegleBaguetteTest
{
    private static final String TROP_PRES = "Trop près de la cité impériale : éloigne-toi encore de 40 blocs.";

    private static String refus(final boolean admin, final boolean ville, final boolean surSesTerres, final boolean cite, final boolean chezAutrui,
      final String fondation)
    {
        return RegleBaguette.refus(new RegleBaguette.Lieu(admin, ville, surSesTerres, cite, chezAutrui, fondation));
    }

    @Test
    void dansSaVilleElleSOuvre()
    {
        assertNull(refus(false, true, true, false, true, null));
    }

    @Test
    void horsDeSaVilleElleResteFermee()
    {
        final String attendu = "Tu ne peux pas utiliser la baguette de construction en dehors de ta ville";
        assertEquals(attendu, refus(false, true, false, false, false, null));
        assertEquals(attendu, refus(false, true, false, true, true, null));
    }

    @Test
    void sansVilleElleSOuvrePourChercherUnEndroit()
    {
        assertNull(refus(false, false, false, false, false, null));
        // Too close to the city but out of it: the view helps him find the way to an allowed spot
        assertNull(refus(false, false, false, false, false, TROP_PRES));
    }

    @Test
    void sansVilleElleResteFermeeDansLaCiteEtChezLesAutres()
    {
        assertEquals(TROP_PRES, refus(false, false, false, true, false, TROP_PRES));
        assertEquals("Sors de la cité impériale pour fonder ta ville", refus(false, false, false, true, false, null));
        assertEquals("Éloigne-toi de cette ville pour fonder la tienne", refus(false, false, false, false, true, null));
    }

    @Test
    void unAdminLOuvrePartout()
    {
        assertNull(refus(true, true, false, true, true, TROP_PRES));
    }
}
