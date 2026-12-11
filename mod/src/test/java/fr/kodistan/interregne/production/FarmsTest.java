package fr.kodistan.interregne.production;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;

/**
 * A farm's production depends on its level alone: the decorative field of its plan adds nothing.
 */
class FarmsTest
{
    @Test
    void amountGrowsWithLevel()
    {
        assertEquals(1, Farms.baseAmount(1, 1));
        assertEquals(5, Farms.baseAmount(5, 1));
        assertEquals(15, Farms.baseAmount(5, 3));
    }

    @Test
    void unbuiltFarmYieldsNothing()
    {
        assertEquals(0, Farms.baseAmount(0, 1));
        assertEquals(0, Farms.baseAmount(3, 0));
    }
}
