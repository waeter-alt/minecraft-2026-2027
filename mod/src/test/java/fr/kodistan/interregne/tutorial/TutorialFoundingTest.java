package fr.kodistan.interregne.tutorial;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * The founding no longer opens the town hall's window during the tutorial (conception tutoriel-1b 2.6): the decision on its
 * inputs.
 */
class TutorialFoundingTest
{
    @Test
    void heldDuringTheTutorial()
    {
        assertTrue(Tutorial.holdsFoundingWindow(true, false, false));
    }

    @Test
    void opensWhenTheTutorialIsOff()
    {
        assertFalse(Tutorial.holdsFoundingWindow(false, false, false));
    }

    @Test
    void opensForAPlayerWhoSkippedIt()
    {
        assertFalse(Tutorial.holdsFoundingWindow(true, true, false));
    }

    @Test
    void opensForAColonyOutOfTheTutorial()
    {
        assertFalse(Tutorial.holdsFoundingWindow(true, false, true));
    }

    @Test
    void everyOtherCombinationOpens()
    {
        for (final boolean enabled : new boolean[] {false, true})
        {
            for (final boolean passe : new boolean[] {false, true})
            {
                for (final boolean horsTuto : new boolean[] {false, true})
                {
                    final boolean held = Tutorial.holdsFoundingWindow(enabled, passe, horsTuto);
                    assertTrue(held == (enabled && !passe && !horsTuto), enabled + "/" + passe + "/" + horsTuto);
                }
            }
        }
    }
}
