package fr.kodistan.interregne.client.arena;

import java.util.List;

/** How the kill feed's lines keep out of what the HUD already shows. Pure, tested without a client. */
public final class InfluenceSpotlight
{
    private InfluenceSpotlight()
    {
    }

    /** A box, right and bottom excluded. */
    public record Rect(int left, int top, int right, int bottom)
    {
        public int height()
        {
            return bottom - top;
        }

        public boolean hits(final Rect other)
        {
            return left < other.right && right > other.left && top < other.bottom && bottom > other.top;
        }

        Rect movedTo(final int y)
        {
            return new Rect(left, y, right, y + height());
        }
    }

    /** The y where a kill feed line wanted at {@code line} goes: under every box it would cover. */
    public static int dodge(final Rect line, final List<Rect> boxes)
    {
        Rect at = line;
        // Each step goes under one box: never more steps than boxes
        for (int step = 0; step <= boxes.size(); step++)
        {
            Rect hit = null;
            for (final Rect box : boxes)
            {
                if (box.hits(at))
                {
                    hit = box;
                    break;
                }
            }
            if (hit == null)
            {
                return at.top();
            }
            at = at.movedTo(hit.bottom() + 1);
        }
        return at.top();
    }
}
