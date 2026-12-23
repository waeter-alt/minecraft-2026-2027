package fr.kodistan.interregne.commerce;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * A caravan of goods to the Hôtel des Ventes is paid its fixed quote, not crates times a unit price, and keeps it through a
 * save; a crate caravan is untouched by it.
 */
class ContractHdvTest
{
    @Test
    void aGoodsCaravanIsPaidItsFixedQuote()
    {
        final Contract contract = new Contract(7, 3, Contract.IMPERIAL, Contract.HOTEL_VENTES, 214, 0);
        contract.fixedTotal = 1_076;
        assertTrue(contract.imperial());
        assertTrue(contract.hotelVentes());
        assertEquals(1_076, contract.total());
    }

    @Test
    void theQuoteSurvivesASave()
    {
        final Contract contract = new Contract(8, 3, Contract.IMPERIAL, Contract.HOTEL_VENTES, 30, 0);
        contract.fixedTotal = 90;
        contract.state = Contract.TRANSIT;
        final Contract back = Contract.load(contract.save());
        assertTrue(back.hotelVentes());
        assertEquals(90, back.total());
        assertEquals(30, back.quantity);
    }

    @Test
    void aCrateCaravanStillPaysCratesTimesItsUnitPrice()
    {
        final Contract contract = new Contract(9, 3, Contract.IMPERIAL, "bois", 20, 25);
        assertFalse(contract.hotelVentes());
        assertEquals(500, contract.total());
        assertEquals(500, Contract.load(contract.save()).total());
    }
}
