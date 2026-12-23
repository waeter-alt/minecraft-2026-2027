package fr.kodistan.interregne.economy;

import fr.kodistan.interregne.Defaults;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** What a city purchase costs, carried gold first then the bank and its 2 %: the same sums for the server and the windows. */
class CitePurseTest
{
    @BeforeAll
    static void settings()
    {
        Defaults.load();
    }

    @Test
    void carriedGoldAloneHasNoFee()
    {
        final CitePurse purse = new CitePurse(1_000, 5_000);
        assertTrue(purse.canPay(1_000));
        assertEquals(0, purse.fromBank(1_000));
        assertEquals(1_000, purse.due(1_000));
    }

    @Test
    void theFeeFallsOnTheBanksPartOnly()
    {
        final CitePurse purse = new CitePurse(600, 5_000);
        assertEquals(400, purse.fromBank(1_000));
        assertEquals(8, purse.fee(1_000));
        assertEquals(4_592, purse.left(1_000));
    }

    @Test
    void theFeeAloneCanBeWhatIsMissing()
    {
        final CitePurse purse = new CitePurse(0, 1_000);
        assertFalse(purse.canPay(1_000));
        assertEquals(1_020, purse.shown(1_000), "the red figure counts the fee, or it would read 1 000 / 1 000");
        assertEquals(20, purse.missing(1_000));
        assertTrue(purse.refusal(1_000).contains("frais de banque compris"));
    }

    /** Carrying exactly what the message says is missing is enough, and one less is not. */
    @Test
    void theMissingAmountIsExact()
    {
        for (final long[] c : new long[][] {{0, 0, 200}, {0, 400, 1_000}, {50, 400, 1_000}, {999, 0, 1_000}, {0, 1_000, 1_000}})
        {
            final CitePurse purse = new CitePurse(c[0], c[1]);
            final long missing = purse.missing(c[2]);
            assertTrue(missing > 0);
            assertTrue(new CitePurse(c[0] + missing, c[1]).canPay(c[2]), purse + " + " + missing);
            assertFalse(new CitePurse(c[0] + missing - 1, c[1]).canPay(c[2]), purse + " + " + (missing - 1));
        }
    }

    @Test
    void theMostUnitsCountsTheFee()
    {
        assertEquals(9, new CitePurse(0, 1_000).affordable(100, 64));
        assertEquals(10, new CitePurse(1_000, 0).affordable(100, 64));
        assertEquals(0, new CitePurse(10, 10).affordable(100, 64));
        assertEquals(64, new CitePurse(0, 0).affordable(0, 64));
    }
}
