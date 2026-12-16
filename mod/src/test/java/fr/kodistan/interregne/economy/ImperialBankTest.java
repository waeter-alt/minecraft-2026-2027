package fr.kodistan.interregne.economy;

import fr.kodistan.interregne.Defaults;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

import java.util.UUID;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * Withdrawals at the Imperial Bank: a forged amount must never pass the balance check (ECO-03).
 */
class ImperialBankTest
{
    private static final UUID PLAYER = new UUID(0xEC0L, 3);

    @BeforeAll
    static void settings()
    {
        Defaults.load();
    }

    @Test
    void aHugeWithdrawalOnAnEmptyAccountIsRefused()
    {
        final ImperialBank bank = new ImperialBank();
        assertFalse(bank.withdraw(PLAYER, Long.MAX_VALUE), "amount + fee overflows: the check must still refuse");
        assertEquals(0, bank.balance(PLAYER), "nothing may be credited");
    }

    @Test
    void aWithdrawalOverTheBalanceIsRefusedWhateverItsSize()
    {
        final ImperialBank bank = new ImperialBank();
        bank.credit(PLAYER, 1_000);
        for (final long amount : new long[] {1_001, Long.MAX_VALUE / 2, Long.MAX_VALUE - 1, Long.MAX_VALUE})
        {
            assertFalse(bank.withdraw(PLAYER, amount), "withdrawing " + amount + " from 1000");
            assertEquals(1_000, bank.balance(PLAYER), "balance after refusing " + amount);
        }
    }

    @Test
    void anOrdinaryWithdrawalStillTakesTheAmountAndItsFee()
    {
        final ImperialBank bank = new ImperialBank();
        bank.credit(PLAYER, 1_000);
        final long fee = ImperialBank.feeFor(500);
        assertTrue(bank.withdraw(PLAYER, 500));
        assertEquals(1_000 - 500 - fee, bank.balance(PLAYER));
    }
}
