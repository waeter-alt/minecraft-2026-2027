package fr.kodistan.interregne.client.ui;

import fr.kodistan.interregne.client.tutorial.BubblePlacement.Box;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * Tour 1, E4: no tooltip on what the tutorial lights, nor on its bubble (naif-1, 076).
 */
class InfobullesSousLeTutoTest
{
    private static final Box RAMASSER = new Box(120, 110, 160, 20);
    private static final Box BULLE = new Box(250, 200, 150, 30);

    @Test
    void onTheLitButtonOrTheBubbleThereIsNone()
    {
        assertTrue(InfobullesSousLeTuto.masquee(RAMASSER, BULLE, 130, 115));
        assertTrue(InfobullesSousLeTuto.masquee(RAMASSER, BULLE, 300, 210));
    }

    @Test
    void elsewhereTooltipsShow()
    {
        assertFalse(InfobullesSousLeTuto.masquee(RAMASSER, BULLE, 100, 60));
        assertFalse(InfobullesSousLeTuto.masquee(null, null, 130, 115));
    }
}
