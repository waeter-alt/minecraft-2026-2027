package fr.kodistan.interregne.client.tutorial;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * The catalogue's first-open guide: « Clique sur une carte » is done by a click on a card, not by the first card the
 * screen selects by itself.
 */
class CardPickTest
{
    @Test
    void categoryClickDoesNotCountAsACard()
    {
        final FirstOpenGuides.CardPick pick = new FirstOpenGuides.CardPick();
        assertFalse(pick.update("FONDAMENTAUX", "townhall"));
        // Category click: the screen selects that category's first card
        assertFalse(pick.update("PRODUCTION", "farmer"));
        assertFalse(pick.update("PRODUCTION", "farmer"));
        assertTrue(pick.update("PRODUCTION", "lumberjack"));
    }

    @Test
    void lateLoadingDoesNotCountAsACard()
    {
        final FirstOpenGuides.CardPick pick = new FirstOpenGuides.CardPick();
        assertFalse(pick.update("PRODUCTION", null));
        // The catalogue finished loading: its first card is selected by the screen
        assertFalse(pick.update("PRODUCTION", "farmer"));
        assertTrue(pick.update("PRODUCTION", "lumberjack"));
    }

    @Test
    void aPickStaysDoneAfterAnotherCategory()
    {
        final FirstOpenGuides.CardPick pick = new FirstOpenGuides.CardPick();
        assertFalse(pick.update("PRODUCTION", "farmer"));
        assertTrue(pick.update("PRODUCTION", "lumberjack"));
        assertTrue(pick.update("DEFENSE", "guardtower"));
    }
}
