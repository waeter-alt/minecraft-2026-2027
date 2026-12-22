package fr.kodistan.interregne.client.arena.parts;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** The bat's charge gauge: rises with the charge, white, yellow, then red and shaking once full. */
class BatGaugeTest
{
    @Test
    void itRisesWithTheCharge()
    {
        assertEquals(0, BatGauge.filled(0));
        assertEquals(BatGauge.HEIGHT - 2, BatGauge.filled(1));
        assertEquals(BatGauge.HEIGHT - 2, BatGauge.filled(3), "jamais plus haut que le cadre");
        assertEquals(0, BatGauge.filled(-1));
        assertTrue(BatGauge.filled(0.3) < BatGauge.filled(0.7));
    }

    @Test
    void whiteThenYellowThenRed()
    {
        assertEquals(BatGauge.WHITE, BatGauge.color(0));
        assertEquals(BatGauge.WHITE, BatGauge.color(0.49));
        assertEquals(BatGauge.YELLOW, BatGauge.color(0.5));
        assertEquals(BatGauge.YELLOW, BatGauge.color(0.99));
        assertEquals(BatGauge.RED, BatGauge.color(1));
    }

    @Test
    void onlyAFullGaugeShakes()
    {
        assertFalse(BatGauge.shakes(0.99));
        assertTrue(BatGauge.shakes(1));
    }
}
