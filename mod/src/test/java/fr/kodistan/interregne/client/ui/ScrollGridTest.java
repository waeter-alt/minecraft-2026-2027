package fr.kodistan.interregne.client.ui;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;

class ScrollGridTest
{
    @Test
    void aCardAlreadyInViewDoesNotMoveTheList()
    {
        assertEquals(2, ScrollGrid.scrollToShow(2, 3, 4));
        assertEquals(2, ScrollGrid.scrollToShow(2, 5, 4));
    }

    @Test
    void aCardBelowComesUpToTheLastVisibleRow()
    {
        assertEquals(3, ScrollGrid.scrollToShow(0, 6, 4));
    }

    @Test
    void aCardAboveComesDownToTheFirstRow()
    {
        assertEquals(1, ScrollGrid.scrollToShow(4, 1, 4));
    }
}
