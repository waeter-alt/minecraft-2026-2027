package fr.kodistan.interregne.arena;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

class AirdropRevealTest
{
    @Test
    void theWholeRevealIsOneSecondAndTheWheelStopsInsideIt()
    {
        assertEquals(20, AirdropReveal.TOTAL_TICKS);
        assertTrue(AirdropReveal.LOCK_TICKS < AirdropReveal.TOTAL_TICKS);
        assertFalse(AirdropReveal.over(19.9));
        assertTrue(AirdropReveal.over(20));
    }

    @Test
    void theWheelStartsFastAndSlowsToAStopOnTheReward()
    {
        assertEquals(0, AirdropReveal.offset(0));
        assertTrue(AirdropReveal.START_SPEED >= 25, "roue trop lente : " + AirdropReveal.START_SPEED);
        // Speed at the start in items a tick, measured over a small step
        final double early = (AirdropReveal.offset(0.1) - AirdropReveal.offset(0)) / 0.1 * 20;
        assertEquals(AirdropReveal.START_SPEED, early, 0.5);
        double last = 0;
        double lastStep = Double.MAX_VALUE;
        for (int tick = 1; tick <= AirdropReveal.LOCK_TICKS; tick++)
        {
            final double now = AirdropReveal.offset(tick);
            final double step = now - last;
            assertTrue(step > 0 && step < lastStep, "la roue ne ralentit pas au tick " + tick);
            last = now;
            lastStep = step;
        }
        assertEquals(AirdropReveal.SPIN_ITEMS, AirdropReveal.offset(AirdropReveal.LOCK_TICKS), 1e-9);
        assertEquals(AirdropReveal.SPIN_ITEMS, AirdropReveal.offset(18), 1e-9);
    }

    @Test
    void theBurstFollowsTheLockAndTheRewardPops()
    {
        assertFalse(AirdropReveal.locked(11.9));
        assertTrue(AirdropReveal.locked(12));
        assertEquals(0, AirdropReveal.burst(11));
        assertEquals(1, AirdropReveal.burst(20));
        assertEquals(1, AirdropReveal.rewardScale(5));
        assertEquals(1.8, AirdropReveal.rewardScale(14), 1e-9);
        assertEquals(1.4, AirdropReveal.rewardScale(20), 1e-9);
    }
}
