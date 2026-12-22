package fr.kodistan.interregne.client.ui;

import net.minecraft.client.gui.GuiGraphics;

/**
 * A grid of cards that scrolls a row at a time with the mouse wheel. Lay it out each frame, then draw and hit-test
 * the cards it says are visible.
 */
public final class ScrollGrid
{
    private int columns;
    private final int gap;

    private int left;
    private int top;
    private int width;
    private int bottom;
    private int cardHeight;
    private int scroll;
    /** Height of what heads the list and scrolls away with it, as if it were a first row; 0 for none. */
    private int head;

    public ScrollGrid(final int columns, final int gap)
    {
        this.columns = columns;
        this.gap = gap;
    }

    /**
     * Where the grid sits: its top-left corner, its width and the lowest y a card may reach.
     */
    public void layout(final int left, final int top, final int width, final int bottom, final int cardHeight)
    {
        this.left = left;
        this.top = top;
        this.width = width;
        this.bottom = bottom;
        this.cardHeight = cardHeight;
    }

    /**
     * Something of this height (gap included) above the first row, gone at the first notch of the wheel: the rows then take
     * its place. 0 for none.
     */
    public void setHead(final int height)
    {
        head = height;
    }

    /**
     * Whether what heads the list is in view.
     */
    public boolean headShown()
    {
        return head > 0 && scroll == 0;
    }

    private int rowsTop()
    {
        return headShown() ? top + head : top;
    }

    /** The first visible row. */
    private int firstRow()
    {
        return head > 0 ? Math.max(0, scroll - 1) : scroll;
    }

    /**
     * Fewer columns when the grid is narrow, so each card keeps room for its text.
     */
    public void setColumns(final int columns)
    {
        if (columns != this.columns)
        {
            // Keep the first visible card in view
            scroll = scroll * this.columns / columns;
            this.columns = columns;
        }
    }

    public int cardWidth()
    {
        return (width - (columns - 1) * gap) / columns;
    }

    public int visibleRows()
    {
        return visibleRows(rowsTop());
    }

    private int visibleRows(final int from)
    {
        return Math.max(1, (bottom - from + gap) / (cardHeight + gap));
    }

    public int rows(final int count)
    {
        return (count + columns - 1) / columns;
    }

    /**
     * Keep the scroll inside the list; call before drawing.
     */
    public void clamp(final int count)
    {
        scroll = Math.max(0, Math.min(scroll, maxScroll(count)));
    }

    private int maxScroll(final int count)
    {
        if (head == 0)
        {
            return rows(count) - visibleRows();
        }
        return rows(count) <= visibleRows(top + head) ? 0 : 1 + Math.max(0, rows(count) - visibleRows(top));
    }

    public void scroll(final double wheel)
    {
        scroll -= (int) Math.signum(wheel);
    }

    public void reset()
    {
        scroll = 0;
    }

    /**
     * Scrolls just enough for this card to be in view (the grid laid out this frame).
     */
    public void reveal(final int index, final int count)
    {
        final int row = index / columns;
        if (row < firstRow() || row >= firstRow() + visibleRows())
        {
            scroll = scrollToShow(firstRow(), row, visibleRows(top)) + (head > 0 ? 1 : 0);
        }
        clamp(count);
    }

    /**
     * The scroll (in rows) that shows {@code row}, moving as little as possible from {@code scroll}. Pure.
     */
    public static int scrollToShow(final int scroll, final int row, final int visibleRows)
    {
        if (row < scroll)
        {
            return row;
        }
        if (row >= scroll + visibleRows)
        {
            return row - visibleRows + 1;
        }
        return scroll;
    }

    /**
     * The first visible card's index.
     */
    public int first()
    {
        return firstRow() * columns;
    }

    /**
     * One past the last visible card's index.
     */
    public int end(final int count)
    {
        return Math.min(count, (firstRow() + visibleRows()) * columns);
    }

    public int x(final int index)
    {
        return left + (index % columns) * (cardWidth() + gap);
    }

    public int y(final int index)
    {
        return rowsTop() + (index / columns - firstRow()) * (cardHeight + gap);
    }

    /**
     * The visible card under the mouse, or -1.
     */
    public int hit(final double mouseX, final double mouseY, final int count)
    {
        for (int i = first(); i < end(count); i++)
        {
            if (Ui.inside(mouseX, mouseY, x(i), y(i), cardWidth(), cardHeight))
            {
                return i;
            }
        }
        return -1;
    }

    /**
     * A thin scrollbar this many pixels right of the grid, only when the list overflows.
     */
    public void renderScrollbar(final GuiGraphics graphics, final int count, final int offset)
    {
        final int max = maxScroll(count);
        if (max <= 0)
        {
            return;
        }
        final int trackH = visibleRows(top) * (cardHeight + gap) - gap;
        final int thumbH = Math.max(10, trackH * visibleRows(top) / (visibleRows(top) + max));
        final int thumbY = top + (trackH - thumbH) * scroll / max;
        final int sx = left + width + offset;
        graphics.fill(sx, top, sx + 2, top + trackH, Palette.PAPER_DARK);
        graphics.fill(sx, thumbY, sx + 2, thumbY + thumbH, Palette.LEATHER);
    }
}
