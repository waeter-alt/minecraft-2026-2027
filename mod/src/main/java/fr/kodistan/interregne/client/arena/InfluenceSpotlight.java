package fr.kodistan.interregne.client.arena;

import org.jetbrains.annotations.Nullable;

import java.util.List;

/**
 * Where the Influence gauge goes while a gain is shown (docs/oneshot/arenes-retours-2-conception.md, 3.2): centred above
 * the crosshair, about five times its width at rest. Pure, tested without a client (InfluenceSpotlightTest). Every
 * figure is in the arena HUD's scaled space ({@link ArenaHudLayer}).
 * <p>
 * The place is worked out when the gauge sets off, from what the last frame drew: the top centre stack, the left
 * column, the kill feed's lines and the vanilla title. From the top down: the stack, an elimination's announcement, the
 * gauge, the crosshair. The announcement makes way for the gauge above the crosshair (ArenaHudLayer places it over it),
 * as long as it keeps its smallest size under the stack: that bottom is counted with the stack's. There is no fallback
 * under the crosshair: that band is already full (the title's subtitle, the parts under the centre), and none of it
 * reads the boxes declared. When nothing fits, {@link #place} gives null and the gauge grows where it is
 * ({@link #inPlace}), beside the announcement.
 * <p>
 * The kill feed is drawn after the gauge and steps down under the boxes declared before it ({@link #dodge}). A place
 * that leaves the feed where it is comes first; one where the feed has to step down below the gauge comes next.
 */
public final class InfluenceSpotlight
{
    /** The gauge's bottom stays this far above the crosshair: the hit marker, the « +N PV » and the aim keep clear. */
    public static final int AIM_CLEAR = 30;
    /** Between the gauge and the top centre stack, the vanilla title, the column or the feed. */
    public static final int GAP = 4;
    public static final int MARGIN = 6;
    /** The gauge's main row, and the line of the source under it when there is room. */
    public static final int ROW = 18;
    public static final int SOURCE_ROW = 9;
    /** Width wanted, as a multiple of the width at rest, its floor, and the share of the screen it never passes. */
    public static final float WANTED = 5F;
    public static final float LEAST = 3.5F;
    public static final float SCREEN_SHARE = 0.6F;
    /** GimmickHudLayer.CENTRE_SHARE: the share of the screen's width the top centre stack may take. */
    static final float CENTRE_SHARE = 0.44F;

    private InfluenceSpotlight()
    {
    }

    /** A box, right and bottom excluded. */
    public record Rect(int left, int top, int right, int bottom)
    {
        public int width()
        {
            return right - left;
        }

        public int height()
        {
            return bottom - top;
        }

        public boolean hits(@Nullable final Rect other)
        {
            return other != null && left < other.right && right > other.left && top < other.bottom && bottom > other.top;
        }

        boolean overlapsRows(final int fromY, final int toY)
        {
            return top < toY && bottom > fromY;
        }

        Rect movedTo(final int y)
        {
            return new Rect(left, y, right, y + height());
        }
    }

    /**
     * What the last frame drew.
     *
     * @param width       the screen's width
     * @param height      the screen's height
     * @param aimY        the crosshair's y
     * @param stackBottom the lowest of the top centre stack and of an announcement at its smallest, 0 without either
     * @param column      the left column (bonuses and the gauge's place at rest), null when empty
     * @param feed        the kill feed's lines as drawn
     * @param title       the vanilla title's band when one is shown, else null
     * @param announcement an elimination's announcement as drawn this frame, else null: the gauge grown where it is stops
     *                    short of it
     */
    public record Scene(int width, int height, int aimY, int stackBottom, @Nullable Rect column, List<Rect> feed, @Nullable Rect title,
      @Nullable Rect announcement)
    {
    }

    /** The width wanted for a gauge this wide at rest, before what is around it. */
    static int wanted(final Scene scene, final int restWidth)
    {
        return Math.min(Math.round(WANTED * restWidth), (int) Math.floor(SCREEN_SHARE * scene.width()));
    }

    /**
     * The place above the crosshair, or null when it does not fit: centred, its bottom {@link #AIM_CLEAR} above the
     * crosshair and above the vanilla title, its top under the top centre stack, beside the left column and the feed.
     * Two rows (the source under the figure) when there is room, else one.
     */
    @Nullable
    public static Rect place(final Scene scene, final int restWidth)
    {
        final int cx = scene.width() / 2;
        int bottom = scene.aimY() - AIM_CLEAR;
        if (scene.title() != null)
        {
            bottom = Math.min(bottom, scene.title().top() - GAP);
        }
        final int minTop = Math.max(MARGIN, scene.stackBottom() + GAP);
        final int wanted = wanted(scene, restWidth);
        final int least = (int) Math.ceil(LEAST * restWidth);
        for (final boolean feedSteps : new boolean[] {false, true})
        {
            for (final int rows : new int[] {ROW + SOURCE_ROW, ROW})
            {
                final int top = bottom - rows;
                if (top < minTop)
                {
                    continue;
                }
                int half = Math.min(wanted / 2, Math.min(cx - MARGIN, scene.width() - MARGIN - cx));
                if (scene.column() != null && scene.column().overlapsRows(top - GAP, bottom + GAP))
                {
                    half = Math.min(half, cx - scene.column().right() - GAP);
                }
                if (!feedSteps)
                {
                    for (final Rect line : scene.feed())
                    {
                        if (line.overlapsRows(top - GAP, bottom + GAP))
                        {
                            half = Math.min(half, line.left() - GAP - cx);
                        }
                    }
                }
                if (2 * half >= least)
                {
                    return new Rect(cx - half, top, cx + half, bottom);
                }
            }
        }
        return null;
    }

    /**
     * The gauge grown where it is, top left, when {@link #place} found nothing: as wide as wanted, short of the feed's
     * lines beside it, of an announcement and of the vanilla title, and of the middle of the screen when the top centre
     * stack comes down that far or the gauge itself is as low as the aim (the parts under the crosshair take the middle);
     * never narrower than at rest.
     */
    public static Rect inPlace(final Scene scene, final int x, final int y, final int restWidth)
    {
        final int bottom = y + ROW;
        int right = Math.min(x + wanted(scene, restWidth), scene.width() - MARGIN);
        for (final Rect line : scene.feed())
        {
            if (line.overlapsRows(y - GAP, bottom + GAP))
            {
                right = Math.min(right, line.left() - GAP);
            }
        }
        // Many bonuses bring the gauge down to the crosshair's height, where the middle is taken too: the aim, then the
        // parts under it
        if (scene.stackBottom() > y - GAP || bottom > scene.aimY() - AIM_CLEAR)
        {
            right = Math.min(right, (int) (scene.width() * (0.5F - CENTRE_SHARE / 2)) - GAP);
        }
        if (scene.title() != null && scene.title().overlapsRows(y - GAP, bottom + GAP))
        {
            right = Math.min(right, scene.title().left() - GAP);
        }
        if (scene.announcement() != null && scene.announcement().overlapsRows(y - GAP, bottom + GAP))
        {
            right = Math.min(right, scene.announcement().left() - GAP);
        }
        return new Rect(x, y, Math.max(right, x + restWidth), bottom);
    }

    /**
     * Whether the place taken is cut now: the top centre stack came within {@link #GAP} of it, a vanilla title or the column reaches
     * it, or the screen got smaller. The gauge then goes back at once rather than jump elsewhere. The feed is not
     * looked at: it steps down under the gauge ({@link #dodge}).
     */
    public static boolean collides(final Rect place, final Scene scene)
    {
        // The same gap as when it was chosen: an announcement that no longer fits above it moves it
        return scene.stackBottom() + GAP > place.top()
          || place.hits(scene.title())
          || place.hits(scene.column())
          || place.right() > scene.width() || place.bottom() > scene.height();
    }

    /** {@link #collides} for a gauge grown where it is ({@link #inPlace}): it sits in the column, beside the stack. */
    public static boolean collidesInPlace(final Rect place, final Scene scene)
    {
        return scene.stackBottom() > place.top() && place.right() > (int) (scene.width() * (0.5F - CENTRE_SHARE / 2)) - GAP
          || place.hits(scene.title())
          || place.hits(scene.announcement())
          || place.right() > scene.width() || place.bottom() > scene.height();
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
