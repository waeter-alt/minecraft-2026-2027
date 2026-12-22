package fr.kodistan.interregne.arena;

import fr.kodistan.interregne.client.arena.parts.ItemBounds;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

class AirdropRevealTest
{
    @Test
    void theWholeRevealIsOneSecondAndAHalfAndLocksAtOneSecond()
    {
        assertEquals(30, AirdropReveal.TOTAL_TICKS);
        assertEquals(20, AirdropReveal.LOCK_TICKS);
        assertFalse(AirdropReveal.over(29.9));
        assertTrue(AirdropReveal.over(30));
    }

    @Test
    void theWheelStartsFastAndSlowsToAStopOnTheReward()
    {
        assertEquals(0, AirdropReveal.offset(0));
        assertTrue(AirdropReveal.START_SPEED >= 20, "roue trop lente : " + AirdropReveal.START_SPEED);
        // Speed at the start in items a second, measured over a small step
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
        assertEquals(AirdropReveal.SPIN_ITEMS, AirdropReveal.offset(25), 1e-9);
        assertEquals(AirdropReveal.SPIN_ITEMS, AirdropReveal.centred(AirdropReveal.LOCK_TICKS));
    }

    @Test
    void theTensionRisesToTheLock()
    {
        assertEquals(0, AirdropReveal.tension(0));
        assertEquals(1, AirdropReveal.tension(AirdropReveal.LOCK_TICKS));
        for (int tick = 1; tick <= AirdropReveal.LOCK_TICKS; tick++)
        {
            assertTrue(AirdropReveal.tension(tick) > AirdropReveal.tension(tick - 1));
        }
        // The last items pass far apart: less than two of them in the last third
        assertTrue(AirdropReveal.SPIN_ITEMS - AirdropReveal.offset(AirdropReveal.LOCK_TICKS * 2 / 3.0) < 2);
    }

    @Test
    void theBurstFollowsTheLockAndTheRewardPops()
    {
        assertFalse(AirdropReveal.locked(19.9));
        assertTrue(AirdropReveal.locked(20));
        assertEquals(0, AirdropReveal.burst(19));
        assertEquals(1, AirdropReveal.burst(30));
        assertEquals(1, AirdropReveal.rewardScale(5));
        assertEquals(1, AirdropReveal.rewardScale(20), 1e-9);
        assertEquals(AirdropReveal.PEAK_SCALE, AirdropReveal.rewardScale(22.5), 1e-9);
        assertEquals(AirdropReveal.REST_SCALE, AirdropReveal.rewardScale(30), 1e-9);
    }

    @Test
    void theBandOnlyShakesJustAfterTheLock()
    {
        assertEquals(0, AirdropReveal.shake(19.9));
        assertTrue(Math.abs(AirdropReveal.shake(20)) >= 2);
        assertEquals(0, AirdropReveal.shake(AirdropReveal.LOCK_TICKS + AirdropReveal.SHAKE_TICKS));
    }

    @Test
    void anItemOffItsSlotIsMeasuredWhereItShows()
    {
        // 64 units over 128 pixels, the slot's middle at pixel 64: a block of 20 by 40 pixels up and to the right
        final ItemBounds.Rect rect = ItemBounds.visible(128, 64, (x, y) -> x >= 70 && x < 90 && y >= 10 && y < 50);
        assertEquals(8, rect.centreX(), 1e-6);
        assertEquals(-17, rect.centreY(), 1e-6);
        assertEquals(10, rect.width(), 1e-6);
        assertEquals(20, rect.height(), 1e-6);
        assertEquals(1.1F, rect.scale(22), 1e-6);
    }

    @Test
    void anInvisibleItemKeepsItsWholeSlot()
    {
        assertEquals(ItemBounds.Rect.SLOT, ItemBounds.visible(32, 64, (x, y) -> false));
    }
}
