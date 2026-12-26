package fr.kodistan.interregne.network;

import org.junit.jupiter.api.Test;

import java.util.List;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** R41: the red dot shows exactly when one of the page's « Tout régler » has a price. */
class IntendanceQuotePayloadTest
{
    private static boolean aRegler(final long careGold, final long supplyGold)
    {
        return new IntendanceQuotePayload(1, List.of(), careGold, 0, List.of(), supplyGold, 0, 0).aRegler();
    }

    @Test
    void oneOfTheTwoIsEnough()
    {
        assertTrue(aRegler(120, 0));
        assertTrue(aRegler(0, 96));
        assertTrue(aRegler(120, 96));
    }

    @Test
    void nothingPricedMeansNoDot()
    {
        assertFalse(aRegler(0, 0));
    }
}
