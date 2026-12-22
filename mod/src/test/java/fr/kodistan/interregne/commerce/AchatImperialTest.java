package fr.kodistan.interregne.commerce;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * A purchase from the Empire by the imperial road: dearer than the counter by the markup, an empty caravan on the way out
 * (nothing to drop if pillaged), the crates only on the way back, and its phase and price kept through a save.
 */
class AchatImperialTest
{
    private static Contract achat(final int quantity, final long prix)
    {
        final Contract contract = new Contract(11, Contract.IMPERIAL, 4, "brique", quantity, Math.max(1, Math.round((double) prix / quantity)));
        contract.prix = prix;
        contract.left = quantity;
        contract.state = Contract.TRANSIT;
        return contract;
    }

    @Test
    void thePriceIsTheCounterPriceRaisedByTheMarkup()
    {
        // One brick at the base price of the counter (60) costs 90 by the road at the default markup
        assertEquals(90, Contract.prixAchat(60, 1.5));
        assertEquals(273, Contract.prixAchat(182, 1.5));
        assertEquals(182, Contract.prixAchat(182, 1.0));
        // Never free, even from a nonsense total
        assertEquals(1, Contract.prixAchat(0, 1.5));
    }

    @Test
    void aPurchaseIsNotASaleToTheEmpire()
    {
        final Contract contract = achat(3, 270);
        assertTrue(contract.achatImperial());
        assertFalse(contract.imperial());
        assertFalse(contract.hotelVentes());
        final Contract sale = new Contract(12, 4, Contract.IMPERIAL, "brique", 3, 25);
        assertFalse(sale.achatImperial());
        assertTrue(sale.imperial());
    }

    @Test
    void theCaravanCarriesNothingOnTheWayOut()
    {
        final Contract contract = achat(5, 450);
        assertEquals(Contract.ALLER, contract.phase);
        assertEquals(0, contract.carried());
        assertEquals(0, contract.escrow);
        assertEquals(0, contract.escrowDelivered());
        contract.phase = Contract.RETOUR;
        assertEquals(5, contract.carried());
        contract.state = Contract.WAITING;
        contract.left = 2;
        assertEquals(2, contract.carried());
    }

    @Test
    void onlyTheUndeliveredShareOfThePriceComesBack()
    {
        final Contract contract = achat(4, 400);
        assertEquals(400, contract.prixNonLivre());
        contract.phase = Contract.RETOUR;
        assertEquals(400, contract.prixNonLivre());
        contract.state = Contract.WAITING;
        contract.left = 1;
        assertEquals(100, contract.prixNonLivre());
        contract.left = 0;
        assertEquals(0, contract.prixNonLivre());
    }

    @Test
    void phaseAndPriceSurviveASave()
    {
        final Contract contract = achat(6, 540);
        contract.phase = Contract.RETOUR;
        contract.path = new long[] {1L, 2L, 3L};
        contract.progress = 1.5;
        final Contract back = Contract.load(contract.save());
        assertTrue(back.achatImperial());
        assertEquals(Contract.RETOUR, back.phase);
        assertEquals(540, back.prix);
        assertEquals(6, back.carried());
        assertEquals(1.5, back.progress);
        // A sale saved before purchases existed reads back as a plain sale
        final Contract sale = Contract.load(new Contract(13, 4, Contract.IMPERIAL, "bois", 2, 25).save());
        assertEquals(0, sale.prix);
        assertEquals(2, sale.carried());
    }
}
