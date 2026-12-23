package fr.kodistan.interregne.client.tutorial;

import fr.kodistan.interregne.client.tutorial.LimiteEmpire.Etat;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;

class LimiteEmpireTest
{
    private static final double SANS = Double.NEGATIVE_INFINITY;
    private final LimiteEmpire limite = new LimiteEmpire();

    private void attend(final Etat etat, final boolean concerne, final double depassement, final long ms)
    {
        assertEquals(etat, limite.maj(concerne, depassement, ms), depassement + " après " + ms + " ms");
    }

    @Test
    void messageAuFranchissementPuisMarquePuisRien()
    {
        attend(Etat.RIEN, true, -500, 16);
        attend(Etat.RIEN, true, -0.5, 16);
        attend(Etat.RIEN, true, 0, 16);
        attend(Etat.MESSAGE, true, 0.5, 16);
        attend(Etat.MESSAGE, true, 40, LimiteEmpire.MESSAGE_MS - 1);
        attend(Etat.MARQUE, true, 60, 1);
        attend(Etat.MARQUE, true, 900, 100_000);
        attend(Etat.RIEN, true, -LimiteEmpire.RETOUR, 16);
    }

    @Test
    void longerLaLimiteNeClignotePas()
    {
        attend(Etat.MESSAGE, true, 1, 16);
        attend(Etat.MARQUE, true, 1, LimiteEmpire.MESSAGE_MS);
        for (int i = 0; i < 20; i++)
        {
            attend(Etat.MARQUE, true, i % 2 == 0 ? -3 : 3, 50);
        }
        // Back for good, then out again a few steps later: the mark only; after a real return, the message again
        attend(Etat.RIEN, true, -10, 50);
        attend(Etat.MARQUE, true, 2, 50);
        attend(Etat.RIEN, true, -LimiteEmpire.REARME, 50);
        attend(Etat.MESSAGE, true, 2, 50);
    }

    @Test
    void unRetourPendantLeMessageLEfface()
    {
        attend(Etat.MESSAGE, true, 1, 16);
        attend(Etat.RIEN, true, -20, 16);
    }

    @Test
    void unEcranOuvertArreteLHorloge()
    {
        attend(Etat.MESSAGE, true, 1, 0);
        attend(Etat.MESSAGE, true, 1, 0);
        attend(Etat.MESSAGE, true, 1, 100);
    }

    @Test
    void seulementSansVilleEtPendantLeTuto()
    {
        attend(Etat.RIEN, false, 500, 16);
        attend(Etat.MESSAGE, true, 500, 16);
        attend(Etat.RIEN, false, 500, 16);
    }

    @Test
    void sansLimiteIciRien()
    {
        attend(Etat.RIEN, true, SANS, 16);
        attend(Etat.MESSAGE, true, 5, 16);
        attend(Etat.RIEN, true, SANS, 16);
    }
}
