package fr.kodistan.interregne.client.build;

import org.junit.jupiter.api.Test;

import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;

/**
 * Ctrl+Z et Ctrl+Y sur ce qui n'est pas encore validé.
 */
class HistoriqueTest
{
    private final Historique<List<Integer>> historique = new Historique<>();
    private List<Integer> present = List.of();

    private void geste(final Integer... etat)
    {
        historique.noter(present);
        present = List.of(etat);
    }

    private boolean annuler()
    {
        final List<Integer> etat = historique.annuler(present);
        present = etat != null ? etat : present;
        return etat != null;
    }

    private boolean retablir()
    {
        final List<Integer> etat = historique.retablir(present);
        present = etat != null ? etat : present;
        return etat != null;
    }

    @Test
    void rienAAnnulerNiARetablirAuDepart()
    {
        assertNull(historique.annuler(present));
        assertNull(historique.retablir(present));
    }

    @Test
    void annulerPuisRetablirRepasseParLesMemesEtats()
    {
        geste(1);
        geste(1, 2);
        annuler();
        assertEquals(List.of(1), present);
        annuler();
        assertEquals(List.of(), present);
        assertEquals(false, annuler());
        retablir();
        assertEquals(List.of(1), present);
        retablir();
        assertEquals(List.of(1, 2), present);
        assertEquals(false, retablir());
        annuler();
        assertEquals(List.of(1), present, "un geste rétabli s'annule de nouveau");
    }

    @Test
    void unNouveauGesteVideLeRetablissement()
    {
        geste(1);
        annuler();
        geste(9);
        assertEquals(false, retablir());
        assertEquals(List.of(9), present);
        annuler();
        assertEquals(List.of(), present);
    }

    @Test
    void unGesteSansEffetNeCoutePasUnAppui()
    {
        geste(1);
        geste(1);
        geste(1);
        annuler();
        assertEquals(List.of(), present, "le premier Ctrl+Z défait le dernier vrai changement");
    }

    @Test
    void cinquanteEtatsAuPlus()
    {
        for (int i = 1; i <= Historique.MAX + 10; i++)
        {
            geste(i);
        }
        int retours = 0;
        while (annuler())
        {
            retours++;
        }
        assertEquals(50, retours);
        assertEquals(List.of(10), present, "les plus anciens sont oubliés");
        int avances = 0;
        while (retablir())
        {
            avances++;
        }
        assertEquals(50, avances);
        assertEquals(List.of(60), present);
    }

    @Test
    void videApresLaValidation()
    {
        geste(1);
        geste(2);
        annuler();
        historique.vider();
        assertEquals(false, annuler());
        assertEquals(false, retablir());
        assertEquals(List.of(1), present);
    }

    /** Ce que la carte des raccourcis annonce est ce que les touches feront. */
    @Test
    void annulableDitCeQueFeraitLaTouche()
    {
        org.junit.jupiter.api.Assertions.assertFalse(historique.annulable(present) || historique.retablissable());
        historique.noter(present);
        org.junit.jupiter.api.Assertions.assertFalse(historique.annulable(present), "un geste sans effet ne s'annule pas");
        geste(1);
        org.junit.jupiter.api.Assertions.assertTrue(historique.annulable(present));
        annuler();
        org.junit.jupiter.api.Assertions.assertTrue(!historique.annulable(present) && historique.retablissable());
        geste(2);
        historique.vider();
        org.junit.jupiter.api.Assertions.assertFalse(historique.annulable(present) || historique.retablissable(), "parti au serveur");
    }
}
