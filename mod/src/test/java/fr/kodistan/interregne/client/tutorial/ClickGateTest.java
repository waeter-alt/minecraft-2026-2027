package fr.kodistan.interregne.client.tutorial;

import fr.kodistan.interregne.client.tutorial.BubblePlacement.Box;
import fr.kodistan.interregne.client.tutorial.ClickGate.Frame;
import fr.kodistan.interregne.client.tutorial.ClickGate.Verdict;
import org.junit.jupiter.api.Test;

import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * Clicks outside the lit zone are refused, « Suivant » and « Passer » are taken by the bubble, and one click keeps one
 * verdict from its press to its release.
 */
class ClickGateTest
{
    private static final Box SPOT   = new Box(200, 100, 60, 20);
    private static final Box BUBBLE = new Box(20, 150, 150, 60);
    private static final Box NEXT   = new Box(120, 196, 40, 10);
    private static final Box SKIP   = new Box(26, 196, 70, 10);

    private static Frame action()
    {
        return Frame.window(false, SPOT, BUBBLE, null, SKIP);
    }

    private static Frame explain()
    {
        return Frame.window(true, SPOT, BUBBLE, NEXT, SKIP);
    }

    @Test
    void unguidedScreenIsNeverLocked()
    {
        assertEquals(Verdict.PASS, ClickGate.judge(Frame.NONE, 0, 5, 5));
        assertEquals(Verdict.PASS, ClickGate.judge(Frame.NONE, 1, 230, 110));
    }

    @Test
    void actionLetsTheSpotThroughAndRefusesTheRest()
    {
        assertEquals(Verdict.PASS, ClickGate.judge(action(), 0, 230, 110));
        assertEquals(Verdict.PASS, ClickGate.judge(action(), 0, 200, 100));
        assertEquals(Verdict.BLOCK, ClickGate.judge(action(), 0, 199, 100));
        assertEquals(Verdict.BLOCK, ClickGate.judge(action(), 0, 260, 110));
        assertEquals(Verdict.BLOCK, ClickGate.judge(action(), 0, 400, 20));
        // Right click outside too
        assertEquals(Verdict.BLOCK, ClickGate.judge(action(), 1, 400, 20));
    }

    @Test
    void explanationLetsOnlyNextThrough()
    {
        assertEquals(Verdict.NEXT, ClickGate.judge(explain(), 0, 130, 200));
        // The lit zone itself is not clickable while it is being presented
        assertEquals(Verdict.BLOCK, ClickGate.judge(explain(), 0, 230, 110));
        assertEquals(Verdict.BLOCK, ClickGate.judge(explain(), 0, 400, 20));
    }

    @Test
    void bubbleButtonsAreTakenNeverPassed()
    {
        assertEquals(Verdict.SKIP, ClickGate.judge(action(), 0, 30, 200));
        assertEquals(Verdict.SKIP, ClickGate.judge(explain(), 0, 30, 200));
        // Another button on them is taken without action
        assertEquals(Verdict.BLOCK, ClickGate.judge(explain(), 1, 130, 200));
        // The bubble's body, even where it sits over the window's widgets
        assertEquals(Verdict.BLOCK, ClickGate.judge(action(), 0, 60, 160));
        assertTrue(Verdict.NEXT.cancels());
        assertTrue(Verdict.SKIP.cancels());
        assertFalse(Verdict.PASS.cancels());
    }

    @Test
    void absentAnchorLocksNothing()
    {
        final Frame f = Frame.window(false, null, BUBBLE, null, SKIP);
        assertEquals(Verdict.PASS, ClickGate.judge(f, 0, 400, 20));
        assertEquals(Verdict.PASS, ClickGate.judge(f, 0, 230, 110));
        // The bubble still takes its own
        assertEquals(Verdict.SKIP, ClickGate.judge(f, 0, 30, 200));
    }

    @Test
    void buildModeAllowsTheWorldTheDockAndCatalogue()
    {
        final Box keys = new Box(0, 60, 90, 120);
        final Box dock = new Box(300, 220, 120, 20);
        final Box hint = new Box(250, 200, 200, 50);
        final Box catalogue = new Box(380, 4, 40, 14);
        final Box panel = new Box(360, 0, 80, 60);
        final Frame f = Frame.build(false, BUBBLE, null, SKIP, List.of(keys, hint, panel), List.of(dock, catalogue));
        // A new click on the ground moves the ghost
        assertEquals(Verdict.PASS, ClickGate.judge(f, 0, 250, 120));
        assertEquals(Verdict.PASS, ClickGate.judge(f, 1, 250, 120));
        // Reprendre / Valider, even where the hint panel lies under the dock
        assertEquals(Verdict.PASS, ClickGate.judge(f, 0, 310, 225));
        // Catalogue, inside an information panel
        assertEquals(Verdict.PASS, ClickGate.judge(f, 0, 390, 10));
        // The key card and the information panels are not clickable
        assertEquals(Verdict.BLOCK, ClickGate.judge(f, 0, 20, 100));
        assertEquals(Verdict.BLOCK, ClickGate.judge(f, 0, 400, 40));
        assertEquals(Verdict.BLOCK, ClickGate.judge(f, 0, 260, 245));
        // An explanation of the build mode lets only « Suivant » through
        final Frame e = Frame.build(true, BUBBLE, NEXT, SKIP, List.of(keys), List.of(dock));
        assertEquals(Verdict.BLOCK, ClickGate.judge(e, 0, 250, 120));
        assertEquals(Verdict.NEXT, ClickGate.judge(e, 0, 130, 200));
    }

    @Test
    void acceptedPressKeepsItsReleaseWhenTheStepChanges()
    {
        final ClickGate gate = new ClickGate();
        assertEquals(Verdict.PASS, gate.press(0, 230, 110, action()));
        // The click on the target moved the sub-step on: the target is now elsewhere, an explanation even
        final Frame after = Frame.window(true, new Box(10, 10, 30, 10), BUBBLE, NEXT, SKIP);
        assertEquals(Verdict.BLOCK, ClickGate.judge(after, 0, 230, 110));
        assertEquals(Verdict.PASS, gate.drag(0));
        assertEquals(Verdict.PASS, gate.release(0));
    }

    @Test
    void refusedPressRefusesItsDragAndRelease()
    {
        final ClickGate gate = new ClickGate();
        assertEquals(Verdict.BLOCK, gate.press(0, 400, 20, action()));
        assertEquals(Verdict.BLOCK, gate.drag(0));
        assertEquals(Verdict.BLOCK, gate.drag(0));
        assertEquals(Verdict.BLOCK, gate.release(0));
        // Forgotten after the release: a stray release later passes
        assertEquals(Verdict.PASS, gate.release(0));
    }

    @Test
    void nextPressAlsoSwallowsItsRelease()
    {
        final ClickGate gate = new ClickGate();
        assertEquals(Verdict.NEXT, gate.press(0, 130, 200, explain()));
        // The walkthrough moved on to an action whose target lies under « Suivant »: the release must not reach it
        assertEquals(Verdict.NEXT, gate.release(0));
        assertTrue(gate.release(0) == Verdict.PASS);
    }

    @Test
    void buttonsAreJudgedApart()
    {
        final ClickGate gate = new ClickGate();
        assertEquals(Verdict.BLOCK, gate.press(1, 400, 20, action()));
        assertEquals(Verdict.PASS, gate.press(0, 230, 110, action()));
        assertEquals(Verdict.PASS, gate.release(0));
        assertEquals(Verdict.BLOCK, gate.release(1));
        gate.press(0, 400, 20, action());
        gate.reset();
        assertEquals(Verdict.PASS, gate.release(0));
    }

    @Test
    void keys()
    {
        assertTrue(ClickGate.allowsKey(true, action(), false));
        assertTrue(ClickGate.allowsKey(true, explain(), false));
        assertFalse(ClickGate.allowsKey(false, action(), false));
        assertFalse(ClickGate.allowsKey(false, explain(), true));
        assertTrue(ClickGate.allowsKey(false, action(), true));
        assertTrue(ClickGate.allowsKey(false, Frame.NONE, false));
        assertTrue(ClickGate.allowsKey(false, Frame.build(false, BUBBLE, null, SKIP, List.of(), List.of()), false));
    }
}
