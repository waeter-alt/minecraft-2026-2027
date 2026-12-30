package fr.kodistan.interregne.tutorial;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;

class PlaceDansLaBarreTest
{
    @Test
    void ceQuiManqueraLeMoins()
    {
        // The starter kit: nothing, stone sword, three tools, bread, meat, torches, wand
        assertEquals(1, PlaceDansLaBarre.pour(new int[] {1, 0, 3, 3, 3, 3, 3, 2, 4}));
        // The stone sword is replaced where it is, even with an empty slot
        assertEquals(1, PlaceDansLaBarre.pour(new int[] {4, 0, 3, 3, 3, 3, 3, 1, 2}));
        assertEquals(0, PlaceDansLaBarre.pour(new int[] {0, 1, 3, 3, 3, 3, 3, 2, 4}));
        assertEquals(8, PlaceDansLaBarre.pour(new int[] {4, 4, 3, 3, 3, 3, 3, 3, 2}));
        assertEquals(-1, PlaceDansLaBarre.pour(new int[] {4, 4, 4, 4, 4, 4, 4, 4, 4}));
    }

    /** The first slot, empty or not, only when nothing else may be moved. */
    @Test
    void laPremiereCaseEnDernier()
    {
        assertEquals(5, PlaceDansLaBarre.pour(new int[] {1, 4, 3, 3, 3, 1, 3, 2, 4}));
        assertEquals(7, PlaceDansLaBarre.pour(new int[] {1, 4, 3, 3, 3, 3, 3, 2, 4}));
        assertEquals(0, PlaceDansLaBarre.pour(new int[] {1, 4, 4, 4, 4, 4, 4, 4, 4}));
        assertEquals(0, PlaceDansLaBarre.pour(new int[] {3, 4, 4, 4, 4, 4, 4, 4, 4}));
    }
}
