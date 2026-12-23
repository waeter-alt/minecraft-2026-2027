package fr.kodistan.interregne.cite.jeux;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;

/** The kept values of the range (fee, prime, targets). */
class ArcheryValeursTest
{
    @Test
    void keptValuesStayAsDecided()
    {
        assertEquals(25, ArcheryGame.FEE);
        assertEquals(20, ArcheryScores.PRIME_PER_POINT);
        assertEquals(100, ArcheryScores.PRIME_MAX);
        assertEquals(5, ArcheryRange.TargetKind.BASCULE.value());
        assertEquals(7, ArcheryRange.TargetKind.GLISSE.value());
        assertEquals(10, ArcheryRange.TargetKind.GLISSE_BASCULE.value());
    }

}
