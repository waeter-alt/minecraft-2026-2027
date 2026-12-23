package fr.kodistan.interregne.client.colony;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

class RefusFondationTest
{
    @Test
    void eachRefusalSaysWhatToDoInOneSentence()
    {
        assertEquals("Trop près du point de départ du monde : va au moins 200 blocs plus loin.", RefusFondation.phrase(RefusFondation.TROP_PRES_SPAWN, 200));
        assertEquals("Trop loin du point de départ du monde : reviens d'au moins 50 blocs.", RefusFondation.phrase(RefusFondation.TROP_LOIN_SPAWN, 50));
        assertEquals("Une autre ville est trop proche : laisse au moins 128 blocs entre vous.", RefusFondation.phrase(RefusFondation.TROP_PRES_VILLE, 8),
          "MineColonies compte en tronçons de 16 blocs");
    }

    @Test
    void ourFoundingLimitsSayTheBlocksStillMissing()
    {
        assertEquals("Trop près de la cité impériale : éloigne-toi encore de 240 blocs.",
          RefusFondation.phrase(fr.kodistan.interregne.colony.FondationLimites.CLE_CITE, 240));
        assertEquals("Trop près d'une autre ville : éloigne-toi encore de 12 blocs.",
          RefusFondation.phrase(fr.kodistan.interregne.colony.FondationLimites.CLE_VILLE, 12), "en blocs, pas en tronçons");
        assertEquals("Trop loin de la cité impériale : rapproche-toi de 5 blocs.",
          RefusFondation.phrase(fr.kodistan.interregne.colony.FondationLimites.CLE_ROYAUME, 5));
    }

    @Test
    void noStoryNoColonyNoMissingFigure()
    {
        for (final String cle : new String[] {RefusFondation.TROP_PRES_SPAWN, RefusFondation.TROP_LOIN_SPAWN, RefusFondation.TROP_PRES_VILLE, "autre.cle",
          fr.kodistan.interregne.colony.FondationLimites.CLE_CITE, fr.kodistan.interregne.colony.FondationLimites.CLE_VILLE,
          fr.kodistan.interregne.colony.FondationLimites.CLE_ROYAUME})
        {
            for (final Object[] args : new Object[][] {{}, {"pas un nombre"}, {12}})
            {
                final String phrase = RefusFondation.phrase(cle, args);
                assertFalse(phrase.toLowerCase().contains("colonie"), phrase);
                assertFalse(phrase.contains("Herobrine") || phrase.contains("%"), phrase);
                assertTrue(phrase.endsWith("."), phrase);
                assertEquals(1, phrase.split("\\. ").length, "une seule phrase : " + phrase);
            }
        }
    }
}
