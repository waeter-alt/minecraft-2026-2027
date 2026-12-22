package fr.kodistan.interregne.commerce;

import fr.kodistan.interregne.Defaults;
import fr.kodistan.interregne.region.Crate;
import fr.kodistan.interregne.region.ImperialMarket;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * The price in the Relais' « Acheter et faire venir » button is the one the server charges: the client prices the
 * purchase from the curve the server sent ({@code RelaisDesk.buyCurve}), and it must equal the Entrepôts' {@code buyTotal}
 * raised by the server's markup, at every stock (scarce, base, plentiful, empty) and quantity.
 */
class AchatPrixClientTest
{
    @BeforeAll
    static void settings()
    {
        Defaults.load();
    }

    private static RelaisStatePayload.Imperial imperial(final int[] stock)
    {
        return new RelaisStatePayload.Imperial(400, 0, Contracts.maxImperial(), stock, ImperialMarket.sellCurve(), RelaisDesk.buyCurve(), 0, List.of(), List.of());
    }

    @Test
    void theClientPriceIsTheServerPrice()
    {
        final ImperialMarket market = new ImperialMarket();
        for (final int level : new int[] {0, 1, 7, 40, 100, 160, 400})
        {
            final int[] stock = new int[Crate.values().length];
            for (final Crate crate : Crate.values())
            {
                market.setStock(crate, level + crate.ordinal());
                stock[crate.ordinal()] = market.stock(crate);
            }
            final RelaisStatePayload.Imperial imperial = imperial(stock);
            for (final Crate crate : Crate.values())
            {
                for (final int quantity : new int[] {1, 2, 5, 13, Contracts.maxImperial()})
                {
                    final long counter = market.buyTotal(crate, quantity);
                    final long server = Contract.prixAchat(counter, Contracts.imperialBuyMarkup());
                    assertEquals(counter, imperial.prixComptoir(crate.ordinal(), quantity), "counter, " + crate + " x" + quantity + " at stock " + stock[crate.ordinal()]);
                    assertEquals(server, imperial.prixAchat(crate.ordinal(), quantity), "road, " + crate + " x" + quantity + " at stock " + stock[crate.ordinal()]);
                }
            }
        }
    }

    @Test
    void theRoadIsDearerThanTheCounter()
    {
        final int[] stock = new int[Crate.values().length];
        java.util.Arrays.fill(stock, 100);
        final RelaisStatePayload.Imperial imperial = imperial(stock);
        assertTrue(Contracts.imperialBuyMarkup() >= 1.0);
        for (final Crate crate : Crate.values())
        {
            assertTrue(imperial.prixAchat(crate.ordinal(), 3) >= imperial.prixComptoir(crate.ordinal(), 3), crate.toString());
        }
    }

    @Test
    void noCurveNoPrice()
    {
        // The window drawn before the server answered (or an old server): no figure rather than a wrong one
        assertEquals(0, RelaisStatePayload.Imperial.NONE.prixAchat(1, 3));
        assertEquals(0, RelaisStatePayload.Imperial.NONE.prixComptoir(1, 3));
    }
}
