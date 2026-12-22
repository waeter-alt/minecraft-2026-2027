package fr.kodistan.interregne.client.ui;

import fr.kodistan.interregne.client.ui.FermetureEtape.Regle;
import org.junit.jupiter.api.Test;

import java.util.Set;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * Tuto-interface, lot B: « une fenêtre se ferme seule quand le joueur n'a plus rien à y faire pour l'étape, sinon elle
 * reste » (critique B5: armed by the local click only).
 */
class FermetureEtapeTest
{
    private static final String ACTION = "recrutement";
    private static final Set<String> RIEN = Set.of();

    @Test
    void closesSixHundredMsAfterTheActionIsDone()
    {
        final Regle regle = new Regle();
        regle.clic(1000, false, RIEN);
        regle.armer(ACTION, 1000, true, false);
        assertFalse(regle.tick(1050, true, false));
        // The server's word
        assertFalse(regle.tick(1200, true, true));
        assertFalse(regle.tick(1200 + FermetureEtape.DELAI_MS - 1, true, true));
        assertTrue(regle.tick(1200 + FermetureEtape.DELAI_MS, true, true));
        // Once
        assertFalse(regle.tick(1200 + FermetureEtape.DELAI_MS + 50, true, true));
    }

    @Test
    void neverOutsideTheTutorial()
    {
        final Regle regle = new Regle();
        regle.armer(ACTION, 1000, false, false);
        assertNull(regle.action());
        assertFalse(regle.tick(1200, false, true));
        assertFalse(regle.tick(5000, false, true));
        // Skipped between the click and the answer
        regle.armer(ACTION, 6000, true, false);
        assertFalse(regle.tick(6100, false, true));
        assertFalse(regle.tick(6100 + FermetureEtape.DELAI_MS, true, true));
    }

    @Test
    void anActionAlreadyDoneAtTheClickNeverCloses()
    {
        // The second légionnaire, a later collect: bought in a row, the window stays
        final Regle regle = new Regle();
        regle.armer(ACTION, 1000, true, true);
        assertNull(regle.action());
        assertFalse(regle.tick(1000 + FermetureEtape.DELAI_MS, true, true));
    }

    @Test
    void anotherMembersActionNeverCloses()
    {
        // The actions are the town's: the partner recruits while this player only looks at the académie
        final Regle regle = new Regle();
        regle.clic(500, false, RIEN);
        assertFalse(regle.tick(1000, true, true));
        assertFalse(regle.tick(1000 + FermetureEtape.DELAI_MS, true, true));
        // Nor a click of this player too old to be the cause
        regle.armer(ACTION, 2000, true, false);
        assertFalse(regle.tick(2000 + FermetureEtape.ARME_MS + 1, true, false));
        assertNull(regle.action());
        assertFalse(regle.tick(9000, true, true));
        assertFalse(regle.tick(9000 + FermetureEtape.DELAI_MS, true, true));
    }

    @Test
    void aClickDuringTheDelayDropsTheClosing()
    {
        final Regle regle = new Regle();
        regle.armer(ACTION, 1000, true, false);
        assertFalse(regle.tick(1100, true, true));
        // He clicks again in the screen: he is still busy there
        regle.clic(1300, false, Set.of(ACTION));
        // The same click's handler arms again: the action is done by now
        regle.armer(ACTION, 1300, true, true);
        assertFalse(regle.tick(1100 + FermetureEtape.DELAI_MS, true, true));
        assertFalse(regle.tick(5000, true, true));
    }

    @Test
    void aClickBeforeTheAnswerKeepsItArmed()
    {
        final Regle regle = new Regle();
        regle.armer(ACTION, 1000, true, false);
        regle.clic(1050, false, RIEN);
        assertFalse(regle.tick(1100, true, true));
        assertTrue(regle.tick(1100 + FermetureEtape.DELAI_MS, true, true));
    }

    @Test
    void aRefusalDisarms()
    {
        final Regle regle = new Regle();
        regle.armer(ACTION, 1000, true, false);
        regle.desarmer();
        assertFalse(regle.tick(1100, true, true));
        assertFalse(regle.tick(1100 + FermetureEtape.DELAI_MS, true, true));
    }

    @Test
    void aClickTakenByTheBubbleArmsAsItWasWhenClicked()
    {
        // « Je joue seul »: the page learns of the click at its next tick, the server may have answered already
        final Regle regle = new Regle();
        regle.clic(1000, true, RIEN);
        assertTrue(regle.armerDuClicAvale("binome", 1040, true));
        assertFalse(regle.tick(1050, true, true));
        assertTrue(regle.tick(1050 + FermetureEtape.DELAI_MS, true, true));
        // The click served once
        assertFalse(regle.armerDuClicAvale("binome", 1060 + FermetureEtape.DELAI_MS, true));
    }

    @Test
    void onlyAFreshClickOfTheBubbleArmsThatWay()
    {
        final Regle regle = new Regle();
        // No click at all
        assertFalse(regle.armerDuClicAvale("binome", 1000, true));
        // A click the page handled itself (« Inviter un joueur »)
        regle.clic(1000, false, RIEN);
        assertFalse(regle.armerDuClicAvale("binome", 1040, true));
        // Too old
        regle.clic(2000, true, RIEN);
        assertFalse(regle.armerDuClicAvale("binome", 2000 + FermetureEtape.ARME_MS + 1, true));
        // The binôme was done before the click, or the tutorial is off
        regle.clic(9000, true, Set.of("binome"));
        assertFalse(regle.armerDuClicAvale("binome", 9040, true));
        regle.clic(9500, true, RIEN);
        assertFalse(regle.armerDuClicAvale("binome", 9540, false));
        assertNull(regle.action());
    }
}
