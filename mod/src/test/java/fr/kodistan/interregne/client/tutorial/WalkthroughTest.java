package fr.kodistan.interregne.client.tutorial;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * « Suivant » advances an explanation and never validates an action.
 */
class WalkthroughTest
{
    @Test
    void nextAcknowledgesAnExplanation()
    {
        final Walkthrough w = new Walkthrough();
        assertFalse(w.isDone("hub", 0, true, false));
        assertTrue(w.next("hub", 0, true));
        assertTrue(w.isDone("hub", 0, true, false));
        // Only that sub-step
        assertFalse(w.isDone("hub", 1, true, false));
        assertFalse(w.isDone("catalogue", 0, true, false));
    }

    @Test
    void nextNeverValidatesAnAction()
    {
        final Walkthrough w = new Walkthrough();
        assertFalse(w.next("catalogue", 2, false));
        assertFalse(w.acknowledged("catalogue", 2));
        assertFalse(w.isDone("catalogue", 2, false, false));
        // Only the real action does
        assertTrue(w.isDone("catalogue", 2, false, true));
    }

    @Test
    void anExplanationIsNotDoneByItsStateAlone()
    {
        // No hover, no timer, no state: only « Suivant »
        final Walkthrough w = new Walkthrough();
        assertFalse(w.isDone("arbre", 0, true, true));
    }

    @Test
    void forgetResetsOneGuideOnly()
    {
        final Walkthrough w = new Walkthrough();
        w.next("hub", 0, true);
        w.next("hub", 1, true);
        w.next("hubx", 0, true);
        w.next("entrepot", 0, true);
        w.forget("hub");
        assertFalse(w.acknowledged("hub", 0));
        assertFalse(w.acknowledged("hub", 1));
        assertTrue(w.acknowledged("hubx", 0));
        assertTrue(w.acknowledged("entrepot", 0));
        w.forgetIf(k -> k.startsWith("entrepot#"));
        assertFalse(w.acknowledged("entrepot", 0));
        w.clear();
        assertFalse(w.acknowledged("hubx", 0));
    }

    @Test
    void keyIsGuideHashIndex()
    {
        assertEquals("parcours:3#2", Walkthrough.key("parcours:3", 2));
    }
}
