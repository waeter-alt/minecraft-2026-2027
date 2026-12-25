package fr.kodistan.interregne.tutorial;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;

class PlaceDansLaBarreTest
{
    @Test
    void ceQuiManqueraLeMoins()
    {
        // The hotbar of the check: wand, stone sword, three tools, bread, meat, torches, dirt
        assertEquals(1, PlaceDansLaBarre.pour(new int[] {4, 1, 3, 3, 3, 3, 3, 2, 2}));
        assertEquals(7, PlaceDansLaBarre.pour(new int[] {4, 1, 3, 3, 3, 3, 3, 0, 2}));
        assertEquals(8, PlaceDansLaBarre.pour(new int[] {4, 4, 3, 3, 3, 3, 3, 3, 2}));
        assertEquals(-1, PlaceDansLaBarre.pour(new int[] {4, 4, 4, 4, 4, 4, 4, 4, 4}));
    }
}
