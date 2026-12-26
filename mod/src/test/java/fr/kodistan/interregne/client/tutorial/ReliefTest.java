package fr.kodistan.interregne.client.tutorial;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

class ReliefTest
{
    @Test
    void auFondDUnRavin()
    {
        // Open at both ends
        assertTrue(Relief.enfonce(40, 70, new int[] {70, 68, 41, 70, 71, 69, 40, 70}));
        assertTrue(Relief.enfonce(20, 64, new int[] {64, 64, 64, 64, 64, 64, 64, 64}), "dans une grotte");
    }

    @Test
    void niAuPiedDUneCollineNiDansUnCreuxDuMemeNiveau()
    {
        assertFalse(Relief.enfonce(64, 90, new int[] {72, 73, 72, 66, 64, 63, 64, 65}), "une pente devant lui");
        assertFalse(Relief.enfonce(64, 66, new int[] {80, 80, 80, 80, 80, 80, 80, 80}), "le but n'est pas plus haut");
    }
}
