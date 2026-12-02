package fr.kodistan.interregne.economy.mine;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * The Mine à couronnes' arithmetic: production slowed by the malus and stopped at the cap, collecting only what the
 * treasury takes, heaps that grow one after the other.
 */
class MineStockTest
{
    private static final long HOUR = 20 * 3600;
    private static final long MILLI = MineTuning.MILLI;

    @Test
    void anHourMakesTheHourlyRate()
    {
        for (int level = 1; level <= MineTuning.MAX_LEVEL; level++)
        {
            assertEquals(MineTuning.ratePerHour(level) * MILLI, MineStock.produce(0, level, 1.0, HOUR), "level " + level);
        }
    }

    @Test
    void smallRoundsAddUpLikeOneBigOne()
    {
        // 5 s rounds over an hour: the thousandths keep the fractions, at most one thousandth lost per round
        long stock = 0;
        for (int i = 0; i < HOUR / MineTuning.TICK_INTERVAL; i++)
        {
            stock = MineStock.produce(stock, 1, 1.0, MineTuning.TICK_INTERVAL);
        }
        final long whole = MineStock.produce(0, 1, 1.0, HOUR);
        assertTrue(whole - stock <= HOUR / MineTuning.TICK_INTERVAL, "lost " + (whole - stock) + " thousandths");
        assertTrue(stock >= whole - MILLI, "an hour in small rounds makes the hourly rate, give or take one Couronne");
    }

    @Test
    void aSlowedMinerMakesLess()
    {
        // Malus 3×: a third of the gold
        assertEquals(MineTuning.ratePerHour(2) * MILLI / 3, MineStock.produce(0, 2, 3.0, HOUR), 1);
        // A slowdown under 1 is not a bonus
        assertEquals(MineStock.produce(0, 2, 1.0, HOUR), MineStock.produce(0, 2, 0.5, HOUR));
    }

    @Test
    void theStockStopsAtTheCap()
    {
        final long cap = MineTuning.stockCap(1) * MILLI;
        assertEquals(cap, MineStock.produce(0, 1, 1.0, HOUR * 1000));
        assertEquals(cap, MineStock.produce(cap - 1, 1, 1.0, HOUR));
        // A mine holding more than its cap (it lost a level) keeps it, and adds nothing
        assertEquals(cap * 2, MineStock.produce(cap * 2, 1, 1.0, HOUR));
        assertEquals(0, MineStock.produce(0, 0, 1.0, HOUR), "an unbuilt mine makes nothing");
    }

    @Test
    void collectingTakesWhatTheTreasuryHasRoomFor()
    {
        assertEquals(1234, MineStock.collectable(1234 * MILLI + 999, 10_000), "all the whole Couronnes, the fraction stays");
        assertEquals(300, MineStock.collectable(1234 * MILLI, 300), "the treasury takes only its room");
        assertEquals(0, MineStock.collectable(1234 * MILLI, 0), "a full treasury takes nothing");
        assertEquals(0, MineStock.collectable(999, 10_000), "less than one Couronne: nothing to collect");
    }

    @Test
    void heapsGrowOneAfterTheOther()
    {
        assertArrayEquals(new int[] {0, 0, 0}, MineStock.heaps(0, 100, 3, 6));
        assertArrayEquals(new int[] {0, 0, 0}, MineStock.heaps(999, 100, 3, 6), "less than one Couronne shows nothing");
        assertArrayEquals(new int[] {1, 0, 0}, MineStock.heaps(MILLI, 100, 3, 6), "any gold shows a small heap");
        assertArrayEquals(new int[] {6, 3, 0}, MineStock.heaps(50 * MILLI, 100, 3, 6));
        assertArrayEquals(new int[] {6, 6, 6}, MineStock.heaps(100 * MILLI, 100, 3, 6));
        assertArrayEquals(new int[] {6, 6, 6}, MineStock.heaps(500 * MILLI, 100, 3, 6), "over the cap: full");
    }

    @Test
    void figuresGrowWithTheLevel()
    {
        for (int level = 2; level <= MineTuning.MAX_LEVEL; level++)
        {
            assertTrue(MineTuning.ratePerHour(level) > MineTuning.ratePerHour(level - 1), "rate at level " + level);
            assertTrue(MineTuning.stockCap(level) > MineTuning.stockCap(level - 1), "cap at level " + level);
        }
    }

    @Test
    void anAssaultTakesTheWholeCouronnesLeftInTheMine()
    {
        assertEquals(0, MinePillage.share(0));
        assertEquals(0, MinePillage.share(999), "less than a Couronne: nothing to take");
        assertEquals(1234L * MineTuning.PILLAGE_PERCENT / 100, MinePillage.share(1234 * MILLI + 567));
    }

    @Test
    void theGameOnlyEverAddsGold()
    {
        assertEquals(new MineStock.Collect(840, 0), MineStock.collect(840 * MILLI, 10_000, 0), "no bonus: a plain collect");
        assertEquals(new MineStock.Collect(840, 84), MineStock.collect(840 * MILLI, 10_000, 10), "+10 % on top, the mine gives 840");
        // A tight treasury: base and bonus together fit, the rest of the stock waits in the mine
        final MineStock.Collect tight = MineStock.collect(840 * MILLI, 500, 40);
        assertTrue(tight.total() <= 500, "never past the room: " + tight);
        assertEquals(357, tight.base());
        assertEquals(142, tight.bonus());
        assertEquals(new MineStock.Collect(0, 0), MineStock.collect(840 * MILLI, 0, 40), "a full treasury: nothing leaves the mine");
        for (int pct = 0; pct <= MineTuning.BONUS_MAX; pct++)
        {
            for (final long room : new long[] {0, 1, 7, 99, 100, 101, 1_000, 5_000})
            {
                final MineStock.Collect c = MineStock.collect(840 * MILLI, room, pct);
                assertTrue(c.total() <= room && c.base() <= 840 && c.bonus() >= 0, pct + " % in " + room + ": " + c);
            }
        }
    }

    @Test
    void theBonusIsCapped()
    {
        assertEquals(0, MineTuning.bonusPercent(0));
        assertEquals(MineTuning.BONUS_PER_HIT * 7, MineTuning.bonusPercent(7));
        assertEquals(MineTuning.BONUS_MAX, MineTuning.bonusPercent(10_000));
        assertEquals(0, MineTuning.bonusPercent(-3));
    }

    @Test
    void theServerJudgesTheReportedScore()
    {
        final long played = MineTuning.GAME_SECONDS * 1000L + 2_000;
        assertEquals(24, MineStock.acceptedHits(played, 24, 30));
        assertEquals(-1, MineStock.acceptedHits(3_000, 24, 30), "too soon after the start: no game was played");
        assertEquals(-1, MineStock.acceptedHits(MineTuning.GAME_MAX_MS + 1, 24, 30), "too late: play again");
        assertEquals(-1, MineStock.acceptedHits(played, 31, 30), "more hits than shots");
        assertEquals(-1, MineStock.acceptedHits(played, -1, 30));
        assertEquals(MineTuning.MAX_PLAUSIBLE_HITS, MineStock.acceptedHits(played, 5_000, 5_000), "brought down to what a hand can do");
    }
}
