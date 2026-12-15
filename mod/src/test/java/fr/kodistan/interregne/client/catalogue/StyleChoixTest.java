package fr.kodistan.interregne.client.catalogue;

import org.junit.jupiter.api.Test;

import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

class StyleChoixTest
{
    private static final List<String> OFFERTS = List.of("Medieval Oak", "Shire", "Colonial");

    @Test
    void theKeyNamesTheSaveOrTheServer()
    {
        assertEquals("solo:Tuto_premiere_connexion", StyleChoix.cle("Tuto_premiere_connexion", null));
        assertEquals("solo:Monde", StyleChoix.cle("Monde", "play.kodistan.fr"), "en solo, le dossier du monde l'emporte");
        assertEquals("serveur:play.kodistan.fr:25565", StyleChoix.cle(null, "Play.Kodistan.fr:25565 "));
        assertNull(StyleChoix.cle(null, null));
        assertNull(StyleChoix.cle(" ", ""));
    }

    @Test
    void theFileReadsBackWhatWasWritten()
    {
        final Map<String, String> choix = new java.util.LinkedHashMap<>();
        choix.put("solo:Monde A", "Shire");
        choix.put("serveur:kodistan.fr", "Medieval Oak");
        assertEquals(choix, StyleChoix.lire(StyleChoix.ecrire(choix)));
    }

    @Test
    void aBrokenFileIsReadAsNoChoice()
    {
        assertEquals(Map.of("solo:B", "Shire"), StyleChoix.lire("# commentaire\nn'importe quoi\n=Shire\nsolo:A=\nsolo:B=Shire\n"));
        assertTrue(StyleChoix.lire("").isEmpty());
    }

    @Test
    void theGalleryComesFirstOnlyWithoutChoiceAndWithoutTown()
    {
        assertTrue(StyleChoix.doitChoisir(null, false));
        assertFalse(StyleChoix.doitChoisir("Shire", false), "il a déjà choisi");
        assertFalse(StyleChoix.doitChoisir(null, true), "membre d'une ville : le style de la ville");
    }

    @Test
    void hisChoiceWinsOverHisTownAndOverTheDraw()
    {
        assertEquals("Shire", StyleChoix.aAppliquer("Shire", "Colonial", "Medieval Oak", OFFERTS));
        assertNull(StyleChoix.aAppliquer("Shire", "Colonial", "Shire", OFFERTS), "déjà sélectionné : rien à changer");
    }

    @Test
    void withoutChoiceAMemberTakesHisTownsStyle()
    {
        assertEquals("Colonial", StyleChoix.aAppliquer(null, "Colonial", "Medieval Oak", OFFERTS));
    }

    @Test
    void aStyleNoLongerOfferedIsIgnored()
    {
        assertEquals("Colonial", StyleChoix.aAppliquer("Cavern", "Colonial", "Shire", OFFERTS));
        assertNull(StyleChoix.aAppliquer("Cavern", null, "Shire", OFFERTS));
        assertNull(StyleChoix.aAppliquer(null, null, "Shire", OFFERTS), "ni choix ni ville : la sélection reste");
    }
}
