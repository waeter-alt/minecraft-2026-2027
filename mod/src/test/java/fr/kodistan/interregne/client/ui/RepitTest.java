package fr.kodistan.interregne.client.ui;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

class RepitTest
{
    @Test
    void leSecondClicDUnDoubleClicEstIgnore()
    {
        assertTrue(Repit.retient(150, 0, 0));
        assertTrue(Repit.retient(500, 1, -2), "la main tremble");
        assertFalse(Repit.retient(150, 30, 0), "il a visé autre chose");
        assertFalse(Repit.retient(1000, 0, 0), "il a eu le temps de lire");
    }
}
