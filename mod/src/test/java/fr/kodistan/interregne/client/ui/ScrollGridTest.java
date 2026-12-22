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
    void whatHeadsTheListScrollsAwayFirst()
    {
        // 200 high, cards of 60: two rows under a head of 70, three without it
        final ScrollGrid grid = new ScrollGrid(2, 4);
        grid.setHead(70);
        grid.layout(0, 0, 200, 200, 60);
        grid.clamp(10);
        assertEquals(70, grid.y(0));
        assertEquals(4, grid.end(10));
        grid.scroll(-1);
        assertEquals(0, grid.y(0));
        assertEquals(6, grid.end(10));
        for (int i = 0; i < 9; i++)
        {
            grid.scroll(-1);
        }
        grid.clamp(10);
        assertEquals(4, grid.first());
        assertEquals(10, grid.end(10));
        // Everything fits under the head: nothing scrolls
        grid.reset();
        grid.scroll(-1);
        grid.clamp(4);
        assertEquals(70, grid.y(0));
    }

    @Test
    void aCardAboveComesDownToTheFirstRow()
    {
        assertEquals(1, ScrollGrid.scrollToShow(4, 1, 4));
    }
}
