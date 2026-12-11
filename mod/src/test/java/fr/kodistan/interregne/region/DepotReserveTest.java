package fr.kodistan.interregne.region;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;

/**
 * The Dépôt régional's reserve: caps per level, production that stops when full, cashing with a bonus and carried
 * thousandths, and the server's judgement of a game of La récolte.
 */
class DepotReserveTest
{
    private static final int[] CAPS = {48, 60, 80, 120, 240};
    private static final int INTERVAL = 600;

    // --- Caps ---

    @Test
    void capsFollowTheLevel()
    {
        for (int level = 1; level <= 5; level++)
        {
            assertEquals(CAPS[level - 1], DepotReserve.cap(CAPS, level), "level " + level);
        }
    }

    @Test
    void levelsOutOfBoundsAreBroughtBack()
    {
        assertEquals(48, DepotReserve.cap(CAPS, 0));
        assertEquals(48, DepotReserve.cap(CAPS, -3));
        assertEquals(240, DepotReserve.cap(CAPS, 6));
        assertEquals(240, DepotReserve.cap(CAPS, 99));
    }

    // --- Production ---

    @Test
    void producesOneCratePerInterval()
    {
        final DepotReserve.Produced p = DepotReserve.produce(10, 48, 100, 3 * INTERVAL, INTERVAL);
        assertEquals(new DepotReserve.Produced(13, 100, 3), p);
    }

    @Test
    void stopsExactlyAtTheCapThenWaits()
    {
        final DepotReserve.Produced full = DepotReserve.produce(46, 48, 0, 2 * INTERVAL, INTERVAL);
        assertEquals(48, full.stock());
        assertEquals(2, full.made());
        assertEquals(0, full.progress());

        final DepotReserve.Produced waiting = DepotReserve.produce(48, 48, full.progress(), 5 * INTERVAL, INTERVAL);
        assertEquals(new DepotReserve.Produced(48, INTERVAL, 0), waiting, "full: nothing made, progress held at one interval");
    }

    @Test
    void longCatchUpIsCapped()
    {
        final DepotReserve.Produced p = DepotReserve.produce(0, 60, 0, 1_000L * INTERVAL, INTERVAL);
        assertEquals(new DepotReserve.Produced(60, INTERVAL, 60), p);
    }

    @Test
    void stockAboveTheCapIsKept()
    {
        final DepotReserve.Produced p = DepotReserve.produce(100, 48, 50, 10L * INTERVAL, INTERVAL);
        assertEquals(new DepotReserve.Produced(100, INTERVAL, 0), p);
    }

    // --- Cashing ---

    @Test
    void cashWithoutBonusSendsTheReserve()
    {
        assertEquals(new DepotReserve.Cash(17, 17, 0, 0), DepotReserve.cash(17, 0, 0, 100));
    }

    @Test
    void cashWithBonusCarriesTheFraction()
    {
        // the mock-up's showCalc: 17 × 1.23 = 20.91 → 20 sent (3 of bonus), 910 carried
        assertEquals(new DepotReserve.Cash(17, 20, 3, 910), DepotReserve.cash(17, 0, 23, 100));
    }

    @Test
    void carryAddsUpToAWholeCrate()
    {
        final DepotReserve.Cash first = DepotReserve.cash(17, 0, 23, 100);
        final DepotReserve.Cash second = DepotReserve.cash(17, first.carry(), 23, 100);
        // 20 910 + 910 = 21 820
        assertEquals(new DepotReserve.Cash(17, 21, 4, 820), second);
    }

    @Test
    void partialRoomKeepsTheRestInTheReserve()
    {
        final DepotReserve.Cash c = DepotReserve.cash(17, 0, 23, 10);
        assertEquals(new DepotReserve.Cash(8, 9, 1, 840), c);
    }

    @Test
    void noRoomSendsNothing()
    {
        assertEquals(new DepotReserve.Cash(0, 0, 0, 500), DepotReserve.cash(17, 500, 23, 0));
    }

    @Test
    void emptyReserveSendsNothing()
    {
        assertEquals(new DepotReserve.Cash(0, 0, 0, 300), DepotReserve.cash(0, 300, 40, 100));
    }

    @Test
    void maxBonus()
    {
        assertEquals(new DepotReserve.Cash(10, 14, 4, 0), DepotReserve.cash(10, 0, 40, 100));
    }

    @Test
    void cashNeverSendsMoreThanTheRoom()
    {
        for (int stock = 0; stock <= 60; stock++)
        {
            for (int room = 0; room <= 80; room += 7)
            {
                for (int carry = 0; carry < 1000; carry += 333)
                {
                    final DepotReserve.Cash c = DepotReserve.cash(stock, carry, 37, room);
                    assertEquals(true, c.sent() <= room && c.base() <= stock && c.base() >= 0, stock + "/" + room + "/" + carry);
                    assertEquals((c.base() * 1370L + carry) / 1000, c.sent());
                }
            }
        }
    }

    @Test
    void settleFewerThanPlannedFitsWhatWasStored()
    {
        // planned 20, the warehouse took 9: same as cashing into a room of 9
        assertEquals(DepotReserve.cash(17, 0, 23, 9), DepotReserve.settle(17, 0, 23, 9));
    }

    @Test
    void settleCountsOneExtraCrateAsBonus()
    {
        // room 5 fits base 4 (4 920 → 4 sent); the warehouse took 5: the extra crate is bonus, carry reset
        assertEquals(new DepotReserve.Cash(4, 4, 0, 920), DepotReserve.cash(17, 0, 23, 5));
        assertEquals(new DepotReserve.Cash(4, 5, 1, 0), DepotReserve.settle(17, 0, 23, 5));
    }

    // --- Judging a game ---

    @Test
    void maxPlausibleCatchesIsTheFallingIntegral()
    {
        assertEquals(61, DepotTuning.MAX_PLAUSIBLE_CATCHES);
    }

    @Test
    void acceptedCatches()
    {
        assertEquals(-1, DepotReserve.acceptedCatches(DepotTuning.GAME_MIN_MS - 1, 20, 5), "too short");
        assertEquals(-1, DepotReserve.acceptedCatches(DepotTuning.GAME_MAX_MS + 1, 20, 5), "too old");
        assertEquals(-1, DepotReserve.acceptedCatches(11_000, -1, 5), "negative catches");
        assertEquals(-1, DepotReserve.acceptedCatches(11_000, 20, -1), "negative misses");
        assertEquals(61, DepotReserve.acceptedCatches(11_000, 500, 0), "cheated, brought down");
        assertEquals(23, DepotReserve.acceptedCatches(11_000, 23, 30), "normal");
        assertEquals(23, DepotReserve.acceptedCatches(DepotTuning.GAME_MIN_MS, 23, 0), "at the minimum");
        assertEquals(23, DepotReserve.acceptedCatches(DepotTuning.GAME_MAX_MS, 23, 0), "at the maximum");
    }

    @Test
    void bonusPercent()
    {
        assertEquals(0, DepotTuning.bonusPercent(0));
        assertEquals(0, DepotTuning.bonusPercent(-5));
        assertEquals(23, DepotTuning.bonusPercent(23));
        assertEquals(40, DepotTuning.bonusPercent(40));
        assertEquals(40, DepotTuning.bonusPercent(61));
        assertEquals(40, DepotTuning.bonusPercent(DepotReserve.acceptedCatches(11_000, 500, 0)), "cheated score: max bonus");
    }
}
