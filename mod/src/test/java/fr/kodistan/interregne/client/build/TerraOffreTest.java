package fr.kodistan.interregne.client.build;

import fr.kodistan.interregne.tutorial.Parcours;
import org.junit.jupiter.api.Test;

import java.util.Map;
import java.util.Set;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

class TerraOffreTest
{
    private static Parcours.Etat etat(final Set<String> actions, final Set<String> payes)
    {
        return new Parcours.Etat(Map.of(), actions, Set.of(), payes, Set.of(), false, false);
    }

    /** The path is paid for the town: « terraformation » is open. */
    private static final Parcours.Etat OUVERTE = etat(Set.of(), Set.of(Parcours.CHEMINS));

    @Test
    void offertTantQueLEtapeEstOuverteEtPasFaite()
    {
        assertTrue(TerraOffre.offert(true, true, OUVERTE));
        // Avant le chemin : le geste est payé (et compte quand même, côté serveur)
        assertFalse(TerraOffre.offert(true, true, Parcours.Etat.VIDE));
        // Une fois le geste fait : les suivants se paient
        assertFalse(TerraOffre.offert(true, true, etat(Set.of(Parcours.TERRASSEMENT), Set.of(Parcours.CHEMINS))));
    }

    @Test
    void jamaisOffertHorsTutoNiPourUneAutreVille()
    {
        assertFalse(TerraOffre.offert(false, true, OUVERTE));
        assertFalse(TerraOffre.offert(true, false, OUVERTE));
    }

    @Test
    void leJoueurQuiAPasseLeTutoGardeLOffreDeSaVille()
    {
        final Parcours.Etat passe = new Parcours.Etat(Map.of(), Set.of(), Set.of(), Set.of(Parcours.CHEMINS), Set.of(), true, false);
        assertTrue(TerraOffre.offert(true, true, passe));
    }

    @Test
    void leBoutonEcritOffertMemeSansOr()
    {
        assertEquals("Offert", TerraOffre.figure(false, true, true, 0, 0));
        assertEquals("—", TerraOffre.figure(true, true, true, 0, 0));
        assertEquals("gratuit", TerraOffre.figure(false, false, true, 0, 0));
        assertEquals("40", TerraOffre.figure(false, false, false, 40, 40));
        assertEquals("12 / 40", TerraOffre.figure(false, false, false, 40, 12));
    }
}
