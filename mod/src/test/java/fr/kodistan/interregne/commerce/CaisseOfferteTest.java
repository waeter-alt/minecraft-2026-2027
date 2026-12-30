package fr.kodistan.interregne.commerce;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** The crate the Empire offers is worth nothing in Couronnes, wherever its caravan is, and stays so through a save. */
class CaisseOfferteTest
{
    @Test
    void itCostsAndGivesBackNothing()
    {
        final Contract contract = new Contract(21, Contract.IMPERIAL, 4, "bois", 1, 0);
        contract.offerte = true;
        contract.left = 1;
        contract.state = Contract.TRANSIT;
        assertEquals(0, contract.total());
        assertEquals(0, contract.prixNonLivre());
        contract.phase = Contract.RETOUR;
        assertEquals(1, contract.carried());
        final Contract back = Contract.load(contract.save());
        assertTrue(back.offerte);
        assertEquals(0, back.total());
        assertFalse(Contract.load(new Contract(22, Contract.IMPERIAL, 4, "bois", 1, 90).save()).offerte);
    }
}
