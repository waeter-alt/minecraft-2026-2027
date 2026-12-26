package fr.kodistan.interregne.client.catalogue;

import org.junit.jupiter.api.Test;

import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

class StyleChoixTest
{
    private static final List<String> OFFERTS = List.of("Medieval Oak", "Shire", "Colonial");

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
