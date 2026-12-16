package fr.kodistan.interregne.client.colony;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * Tour 1, E7: our lines on a building order are muted during the tutorial, the others stay.
 */
class BruitDuDebutTest
{
    @Test
    void theOrderLinesAreMuted()
    {
        assertTrue(BruitDuDebut.ligneTue("Payé : 8 couronnes du trésor régional."));
        assertTrue(BruitDuDebut.ligneTue("Chantier lancé : Entrepôt (durée 8 s)"));
        assertTrue(BruitDuDebut.ligneTue("Chantier terminé : Hôtel de Ville"));
        assertTrue(BruitDuDebut.ligneTue("Écarte-toi du chantier !"));
        assertTrue(BruitDuDebut.ligneTue("Fortbloc devient la Région du Blé"));
        assertTrue(BruitDuDebut.ligneTue("Caisses livrées au chantier : 1 caisse de bois, 1 caisse de pierre."));
    }

    @Test
    void refusalsAndOtherLinesStay()
    {
        assertFalse(BruitDuDebut.ligneTue("Impossible de construire ici : l'emprise touche Banque régionale (-48, -39, 48)."));
        assertFalse(BruitDuDebut.ligneTue("3 caisses de blé envoyées à l'entrepôt."));
        assertFalse(BruitDuDebut.ligneTue("Approche-toi de l'entrepôt pour utiliser son registre."));
    }
}
