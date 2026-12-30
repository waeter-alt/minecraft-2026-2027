package fr.kodistan.interregne.colony;

import fr.kodistan.interregne.colony.Rangement.Ordre;
import org.junit.jupiter.api.Test;

import java.util.Set;

import static org.junit.jupiter.api.Assertions.assertEquals;

class RangementTest
{
    private static int place(final Ordre ordre, final Integer... vides)
    {
        final Set<Integer> libres = Set.of(vides);
        return Rangement.place((final int i) -> libres.contains(i), ordre);
    }

    @Test
    void ramasseVaAuSacPuisALaBarre()
    {
        assertEquals(12, place(Ordre.RAMASSE, 0, 3, 12, 20));
        assertEquals(3, place(Ordre.RAMASSE, 0, 3));
        assertEquals(0, place(Ordre.RAMASSE, 0));
        assertEquals(-1, place(Ordre.RAMASSE));
    }

    @Test
    void donneResteSousLesYeux()
    {
        assertEquals(3, place(Ordre.DONNE, 0, 3, 12));
        assertEquals(12, place(Ordre.DONNE, 0, 12));
        assertEquals(0, place(Ordre.DONNE, 0));
    }

    @Test
    void rangeJamaisEnCaseUn()
    {
        assertEquals(12, place(Ordre.RANGE, 0, 3, 12));
        assertEquals(3, place(Ordre.RANGE, 0, 3));
        assertEquals(-1, place(Ordre.RANGE, 0));
    }
}
