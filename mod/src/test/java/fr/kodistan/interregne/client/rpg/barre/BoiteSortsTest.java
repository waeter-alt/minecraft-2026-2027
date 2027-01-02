package fr.kodistan.interregne.client.rpg.barre;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** The spell bar in an arena: just over the rows of hearts and armour, and never over the icon of the spell being cast. */
class BoiteSortsTest
{
    /** Spell Engine's cast icon: 27 + 25 over the screen's bottom (hud_config.json). */
    private static final int ICONE_INCANTATION = 52;

    @Test
    void theBarStandsOnTheHighestRow()
    {
        // Gui.leftHeight: 39, then 10 more for each row drawn
        for (int rangees = 39; rangees <= 99; rangees += 10)
        {
            final int bas = BoiteSorts.basArene(rangees);
            assertTrue(bas > ICONE_INCANTATION, "over the cast icon with " + rangees);
            assertTrue(bas >= rangees - 10 + 4, "4 over the top row with " + rangees);
        }
        assertEquals(53, BoiteSorts.basArene(39), "creative");
        assertEquals(53, BoiteSorts.basArene(49), "hearts");
        assertEquals(53, BoiteSorts.basArene(59), "hearts and armour: nothing moves as it is put on");
        assertEquals(63, BoiteSorts.basArene(69), "a second row of hearts under the armour");
    }
}
