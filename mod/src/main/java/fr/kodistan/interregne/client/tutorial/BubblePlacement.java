package fr.kodistan.interregne.client.tutorial;

import org.jetbrains.annotations.Nullable;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.Comparator;
import java.util.List;
import java.util.function.BiFunction;
import java.util.function.IntUnaryOperator;

/**
 * Where the tutorial's bubble goes on screen, so that it <b>never covers its target</b>, at any GUI scale and window size
 * (Duncan's capture 30: at 388×252 the bubble sat on « Améliorer »). Pure, without Minecraft: the overlay gives it the
 * screen in GUI units and a « lines for this width » function (the game font), the test a worst-case fixed-width font
 * ({@link #fixedWidthLines}), and both measure the bubble with the same {@link #height}.
 * <p>
 * The first valid position wins, in this order (conception 2.3):
 * <ol>
 * <li>outside the window, beside, above or below it, nearest the target;</li>
 * <li>inside the window, beyond the target on one side or in a bottom corner, away from the target's neighbours;</li>
 * <li>steps 1 and 2 again with a narrower bubble (150, 120, then 100: the text takes more lines);</li>
 * <li>on any side of the target, close to it, at each width;</li>
 * <li>last resort: anywhere on screen (grid of 4), even over the window.</li>
 * </ol>
 * A position is valid when the bubble is wholly on screen (margin 4) and touches neither the target (grown by 2) nor the
 * arrow's box. What a screen draws over the world ({@code busy}, the build mode's pieces) is avoided when possible: a
 * position on it is only kept when no position off it exists.
 * <p>
 * <b>Large zones.</b> A zone wider or taller than 40 % of the guided screen (the window, or the screen without one) may
 * declare a <b>core</b>: the part that must stay visible for the bubble to make sense (the first row of cards, the
 * centre of the skill tree). The whole zone is lit, but when no position keeps off it, the « never covers » rule bears on
 * the core: the bubble goes against the zone's inner edge on the side away from the core, or anywhere off the core.
 * <p>
 * {@code null} when no position exists: the caller draws the bubble at the top left and UiShot writes
 * {@code ! bubble-over-spot}. {@code BubblePlacementTest} proves it never happens for the real targets.
 */
public final class BubblePlacement
{
    /** Bubble widths tried, widest first. */
    public static final int[] WIDTHS  = {180, 150, 120, 100};
    public static final int   PAD     = 6;
    public static final int   LINE    = 10;
    /** Room kept between the bubble and the screen's edge. */
    public static final int   MARGIN  = 4;
    /** How much the target grows before the bubble may not touch it. */
    public static final int   SPOT_GROW = 2;
    /** Beyond the arrow: its gap, its size and its bounce, and a little air. */
    public static final int   FAR     = 4 + 16 + 3 + 4;
    /** A zone beyond this share of the guided screen's width or height is large: its core may be what the bubble avoids. */
    public static final double LARGE  = 0.4;
    /** How far sideways a target's neighbours (next cell of a grid) reach, at most. */
    private static final int  NEIGHBOUR_X = 40;
    private static final int  GRID    = 4;

    private BubblePlacement()
    {
    }

    /**
     * A box in GUI units.
     */
    public record Box(int x, int y, int width, int height)
    {
        public static Box of(final int[] xywh)
        {
            return new Box(xywh[0], xywh[1], xywh[2], xywh[3]);
        }

        public boolean contains(final double mx, final double my)
        {
            return mx >= x && mx < x + width && my >= y && my < y + height;
        }

        public boolean intersects(final Box other)
        {
            return overlap(other) > 0;
        }

        public long overlap(final Box other)
        {
            final long w = Math.min(x + width, other.x + other.width) - Math.max(x, other.x);
            final long h = Math.min(y + height, other.y + other.height) - Math.max(y, other.y);
            return w > 0 && h > 0 ? w * h : 0;
        }

        public Box grow(final int by)
        {
            return new Box(x - by, y - by, width + 2 * by, height + 2 * by);
        }

        public int centerX()
        {
            return x + width / 2;
        }

        public int centerY()
        {
            return y + height / 2;
        }

        public int right()
        {
            return x + width;
        }

        public int bottom()
        {
            return y + height;
        }
    }

    /**
     * What the bubble must be placed around.
     *
     * @param width  the screen's width in GUI units
     * @param height the screen's height in GUI units
     * @param target the lit zone, or null for a bubble without target
     * @param core   the part of a large zone that must stay visible, or null
     * @param arrow  all the room the arrow takes while it bounces, or null without arrow
     * @param panel  the window's sheet, or null for a screen without window (build mode, skill tree)
     * @param busy   what a screen without window draws over the world, avoided when possible
     */
    public record Scene(int width, int height, @Nullable Box target, @Nullable Box core, @Nullable Box arrow, @Nullable Box panel, List<Box> busy)
    {
        public Scene
        {
            busy = busy == null ? List.of() : List.copyOf(busy);
        }

        /**
         * Whether the target is a large zone whose core may be what the bubble avoids.
         */
        public boolean largeZone()
        {
            if (target == null || core == null)
            {
                return false;
            }
            final int gw = panel != null ? panel.width() : width;
            final int gh = panel != null ? panel.height() : height;
            return target.width() > LARGE * gw || target.height() > LARGE * gh;
        }
    }

    /** How the position was found, for UiShot's lines. */
    public enum Way
    {
        OUTSIDE, INSIDE, SIDE, ZONE_EDGE, ANYWHERE, NO_TARGET
    }

    /**
     * The bubble: its box, its line count at this width ({@link #rows}), how it was found, and whether it had to sit on a
     * busy piece.
     */
    public record Placement(int x, int y, int width, int height, int lines, Way way, boolean onBusy)
    {
        public Box box()
        {
            return new Box(x, y, width, height);
        }

        /**
         * The top of the bottom row (« Passer le tuto » on the left, or on the row above when {@link #stacked}; « Suivant »
         * on the right).
         */
        public int buttonsY()
        {
            return y + PAD + LINE + lines * LINE + 2;
        }
    }

    /**
     * The bubble's height for this many lines of text: the header, the text, the row of « Suivant » and « Passer le tuto ».
     */
    public static int height(final int lines)
    {
        return PAD + LINE + lines * LINE + 2 + LINE + PAD - 2;
    }

    /**
     * The « lines » a bubble counts below its header's first line, for one inner width: the header's other lines (a long
     * system name, « Catalogue de construction », wraps instead of spilling past the bubble and the screen's edge), the
     * text's, and one row of its own for « Passer le tuto » when it does not fit beside « Suivant ». The label is never
     * shortened: « Passer » alone reads as « skip this step ».
     */
    public static int rows(final int headerLines, final int textLines, final boolean stacked)
    {
        return Math.max(1, headerLines) - 1 + Math.max(1, textLines) + (stacked ? 1 : 0);
    }

    /**
     * Whether « Passer le tuto » takes a row of its own, just above the bottom row where « Suivant » sits on the right:
     * only for an explanation, when both do not fit side by side with a gap of 6.
     */
    public static boolean stacked(final boolean explain, final int skipWidth, final int nextWidth, final int inner)
    {
        return explain && skipWidth + 6 + nextWidth > inner;
    }

    /**
     * The text's line count, wrapped at word boundaries, in a font where every character is {@code charWidth} wide: the
     * worst case the test measures with (the game font's widest letters are 6 with their spacing). A word longer than a
     * line is cut.
     */
    public static int fixedWidthLines(final String text, final int width, final int charWidth)
    {
        final int perLine = Math.max(1, width / charWidth);
        int lines = 0;
        for (final String paragraph : text.split("\n", -1))
        {
            int used = 0;
            lines++;
            for (final String word : paragraph.split(" "))
            {
                if (word.isEmpty())
                {
                    continue;
                }
                int len = word.length();
                final int need = used == 0 ? len : used + 1 + len;
                if (need <= perLine)
                {
                    used = need;
                    continue;
                }
                if (used > 0)
                {
                    lines++;
                }
                while (len > perLine)
                {
                    len -= perLine;
                    lines++;
                }
                used = len;
            }
        }
        return lines;
    }

    /**
     * The widths tried on this screen, widest first: never wider than the screen minus its margins.
     */
    static int[] widths(final int screenWidth)
    {
        final int max = screenWidth - 2 * MARGIN;
        final List<Integer> out = new ArrayList<>();
        for (final int w : WIDTHS)
        {
            final int v = Math.min(w, max);
            if (v > 0 && !out.contains(v))
            {
                out.add(v);
            }
        }
        return out.stream().mapToInt(Integer::intValue).toArray();
    }

    /**
     * Where the bubble goes, or null when no position keeps it off the target (or off the core of a large zone).
     *
     * @param lines the text's line count for an inner width (the bubble's width minus its padding)
     */
    @Nullable
    public static Placement place(final Scene scene, final IntUnaryOperator lines)
    {
        return place(new Search(scene, lines, null));
    }

    /**
     * Where a bubble of free height goes: {@code heightOf} gives its whole height for a whole width (the tutorial's
     * one-sentence bubble, whose rows are not those of {@link #height}). Same rules as {@link #place(Scene, IntUnaryOperator)}.
     */
    @Nullable
    public static Placement placeSized(final Scene scene, final IntUnaryOperator heightOf)
    {
        return place(new Search(scene, w -> 1, heightOf));
    }

    @Nullable
    private static Placement place(final Search search)
    {
        final Scene scene = search.scene;
        final int[] widths = widths(scene.width());
        final Box target = scene.target();
        if (target == null)
        {
            search.forbid(scene.arrow());
            for (final int w : widths)
            {
                if (search.offer(w, BubblePlacement::noTarget, Way.NO_TARGET))
                {
                    return search.found;
                }
            }
            return search.anywhere(widths, Way.NO_TARGET);
        }

        search.forbid(target.grow(SPOT_GROW), scene.arrow());
        final boolean large = scene.largeZone();
        // 1-3: outside then inside the window, narrower each time
        for (final int w : widths)
        {
            if (search.offer(w, BubblePlacement::outside, Way.OUTSIDE) || search.offer(w, BubblePlacement::inside, Way.INSIDE))
            {
                return search.found;
            }
        }
        if (large)
        {
            // The whole zone cannot stay clear: only its core must, and the bubble goes against the zone's inner edge
            // away from it rather than anywhere on the window
            search.forbid(scene.core().grow(SPOT_GROW), scene.arrow());
            for (final int w : widths)
            {
                if (search.offer(w, BubblePlacement::zoneEdge, Way.ZONE_EDGE))
                {
                    return search.found;
                }
            }
            return search.anywhere(widths, Way.ANYWHERE);
        }
        // 4: any side of the target, close to it
        for (final int w : widths)
        {
            if (search.offer(w, BubblePlacement::sides, Way.SIDE))
            {
                return search.found;
            }
        }
        // 5: anywhere on screen
        return search.anywhere(widths, Way.ANYWHERE);
    }

    /**
     * Whether this placement is valid for the scene: wholly on screen with its margin, off the target (or, for a large
     * zone with its core, off the core) and off the arrow. What the test checks for every case.
     */
    public static boolean valid(final Scene scene, final Placement p)
    {
        final Box box = p.box();
        if (!onScreen(scene, box))
        {
            return false;
        }
        if (scene.arrow() != null && box.intersects(scene.arrow()))
        {
            return false;
        }
        if (scene.target() == null)
        {
            return true;
        }
        final Box keep = scene.largeZone() && (p.way() == Way.ZONE_EDGE || p.way() == Way.ANYWHERE) ? scene.core() : scene.target();
        return !box.intersects(keep.grow(SPOT_GROW));
    }

    private static boolean onScreen(final Scene scene, final Box box)
    {
        return box.x() >= MARGIN && box.y() >= MARGIN && box.right() <= scene.width() - MARGIN && box.bottom() <= scene.height() - MARGIN;
    }

    // --- Candidates ---

    private static int clamp(final int value, final int size, final int screen)
    {
        return Math.max(MARGIN, Math.min(value, screen - size - MARGIN));
    }

    private static int[] at(final Scene s, final int[] size, final int x, final int y)
    {
        return new int[] {clamp(x, size[0], s.width()), clamp(y, size[1], s.height())};
    }

    private static List<int[]> noTarget(final Scene s, final int[] size)
    {
        final List<int[]> out = new ArrayList<>();
        final int cx = (s.width() - size[0]) / 2;
        if (s.panel() != null)
        {
            out.add(at(s, size, cx, s.panel().bottom() + MARGIN));
            out.add(at(s, size, cx, s.height() - size[1] - 8));
            // Still at the bottom, clear of the right column's buttons, before covering the window's header
            out.add(at(s, size, s.panel().x() + MARGIN, s.height() - size[1] - 8));
            out.add(at(s, size, cx, MARGIN));
        }
        else
        {
            // No window (the build mode): the top of the screen, over the sky, leaves the town in view (naif-2)
            out.add(at(s, size, cx, MARGIN));
            out.add(at(s, size, cx, s.height() - size[1] - 8));
        }
        // Beside a screen's own sheets (the build mode's, top left): the top right corner keeps the sentence on one line
        out.add(at(s, size, s.width() - size[0] - MARGIN, MARGIN));
        return out;
    }

    private static List<int[]> outside(final Scene s, final int[] size)
    {
        final List<int[]> out = new ArrayList<>();
        final Box p = s.panel();
        final Box t = s.target();
        if (p == null)
        {
            return out;
        }
        final int bw = size[0];
        final int bh = size[1];
        // An arrow sticking out of the window (from a button on its edge) pushes the bubble past its tip, on its side
        final Box a = s.arrow();
        out.add(at(s, size, (a == null ? p.x() : Math.min(p.x(), a.x())) - MARGIN - bw, t.centerY() - bh / 2));
        out.add(at(s, size, (a == null ? p.right() : Math.max(p.right(), a.right())) + MARGIN, t.centerY() - bh / 2));
        out.add(at(s, size, t.centerX() - bw / 2, (a == null ? p.y() : Math.min(p.y(), a.y())) - MARGIN - bh));
        out.add(at(s, size, t.centerX() - bw / 2, (a == null ? p.bottom() : Math.max(p.bottom(), a.bottom())) + MARGIN));
        // Only the ones really outside: clamped back onto the window, they are the inside's business
        out.removeIf(c -> new Box(c[0], c[1], bw, bh).intersects(p));
        out.sort(Comparator.comparingLong(c -> distance(c, size, t)));
        return out;
    }

    /**
     * Inside the window (or anywhere without one): beyond the target on each side, or in a bottom corner, whichever covers
     * least of the target's neighbours (its row and the rows around, its column), then the nearest.
     */
    private static List<int[]> inside(final Scene s, final int[] size)
    {
        final Box t = s.target();
        final int bw = size[0];
        final int bh = size[1];
        final int reachX = Math.min(t.width(), NEIGHBOUR_X);
        final int reachY = 2 * Math.max(t.height(), 16);
        final Box neighbours = new Box(t.x() - reachX, t.y() - reachY, t.width() + 2 * reachX, t.height() + 2 * reachY);
        final List<int[]> out = new ArrayList<>();
        out.add(at(s, size, t.right() + FAR, t.centerY() - bh / 2));
        out.add(at(s, size, t.x() - FAR - bw, t.centerY() - bh / 2));
        out.add(at(s, size, t.centerX() - bw / 2, t.bottom() + FAR));
        out.add(at(s, size, t.centerX() - bw / 2, t.y() - FAR - bh));
        // Just past the neighbours, on the target's row: near it without hiding the next cell (a list's empty column)
        out.add(at(s, size, neighbours.right() + 2, t.centerY() - bh / 2));
        out.add(at(s, size, neighbours.x() - 2 - bw, t.centerY() - bh / 2));
        out.add(at(s, size, MARGIN, s.height() - bh - MARGIN));
        out.add(at(s, size, s.width() - bw - MARGIN, s.height() - bh - MARGIN));
        out.sort(Comparator.comparingLong(c -> new Box(c[0], c[1], bw, bh).overlap(neighbours) * 10_000L + distance(c, size, t)));
        return out;
    }

    /**
     * Each side of the target, just past it and beyond the arrow, centred on it or flush with either end.
     */
    private static List<int[]> sides(final Scene s, final int[] size)
    {
        final Box t = s.target().grow(SPOT_GROW);
        final int bw = size[0];
        final int bh = size[1];
        final List<int[]> out = new ArrayList<>();
        for (final int gap : new int[] {1, FAR})
        {
            for (final int y : new int[] {t.centerY() - bh / 2, t.y(), t.bottom() - bh})
            {
                out.add(at(s, size, t.right() + gap, y));
                out.add(at(s, size, t.x() - gap - bw, y));
            }
            for (final int x : new int[] {t.centerX() - bw / 2, t.x(), t.right() - bw})
            {
                out.add(at(s, size, x, t.bottom() + gap));
                out.add(at(s, size, x, t.y() - gap - bh));
            }
        }
        out.sort(Comparator.comparingLong(c -> distance(c, size, s.target())));
        return out;
    }

    /**
     * Against the zone's inner edge, the side farthest from the core first, at the zone's centre then the core's.
     */
    private static List<int[]> zoneEdge(final Scene s, final int[] size)
    {
        final Box z = s.target();
        final Box c = s.core();
        final int bw = size[0];
        final int bh = size[1];
        // Room between the core and each edge of the zone: right, left, below, above
        final int[] room = {z.right() - c.right(), c.x() - z.x(), z.bottom() - c.bottom(), c.y() - z.y()};
        final Integer[] order = {0, 1, 2, 3};
        Arrays.sort(order, Comparator.comparingInt(i -> -room[i]));
        final List<int[]> out = new ArrayList<>();
        for (final int side : order)
        {
            final int[] across = side < 2 ? new int[] {z.centerY() - bh / 2, c.centerY() - bh / 2, z.y() + MARGIN, z.bottom() - MARGIN - bh}
              : new int[] {z.centerX() - bw / 2, c.centerX() - bw / 2, z.x() + MARGIN, z.right() - MARGIN - bw};
            for (final int a : across)
            {
                switch (side)
                {
                    case 0 -> out.add(at(s, size, z.right() - MARGIN - bw, a));
                    case 1 -> out.add(at(s, size, z.x() + MARGIN, a));
                    case 2 -> out.add(at(s, size, a, z.bottom() - MARGIN - bh));
                    default -> out.add(at(s, size, a, z.y() + MARGIN));
                }
            }
        }
        return out;
    }

    private static long distance(final int[] at, final int[] size, @Nullable final Box target)
    {
        if (target == null)
        {
            return 0;
        }
        final long dx = at[0] + size[0] / 2 - target.centerX();
        final long dy = at[1] + size[1] / 2 - target.centerY();
        return dx * dx + dy * dy;
    }

    /**
     * The search in progress: the boxes the bubble may not touch, the first valid position off the busy pieces (found),
     * and the valid position covering least of them (fallback).
     */
    private static final class Search
    {
        private final Scene scene;
        private final IntUnaryOperator lines;
        @Nullable
        private final IntUnaryOperator heightOf;
        private final List<Box> forbidden = new ArrayList<>();
        @Nullable
        private Placement found;
        @Nullable
        private Placement fallback;
        private long fallbackBusy = Long.MAX_VALUE;

        Search(final Scene scene, final IntUnaryOperator lines, @Nullable final IntUnaryOperator heightOf)
        {
            this.scene = scene;
            this.lines = lines;
            this.heightOf = heightOf;
        }

        void forbid(@Nullable final Box... boxes)
        {
            forbidden.clear();
            for (final Box b : boxes)
            {
                if (b != null)
                {
                    forbidden.add(b);
                }
            }
        }

        /**
         * The bubble's width and height at this width ({@code w, h, lines}).
         */
        int[] size(final int w)
        {
            if (heightOf != null)
            {
                return new int[] {w, heightOf.applyAsInt(w), 1};
            }
            final int n = Math.max(1, lines.applyAsInt(w - 2 * PAD));
            return new int[] {w, height(n), n};
        }

        /**
         * Tries the candidates in order.
         *
         * @return whether a valid position off the busy pieces was found
         */
        boolean offer(final int width, final BiFunction<Scene, int[], List<int[]>> candidates, final Way way)
        {
            final int[] size = size(width);
            for (final int[] c : candidates.apply(scene, size))
            {
                if (tryAt(c[0], c[1], size, way))
                {
                    return true;
                }
            }
            return false;
        }

        boolean tryAt(final int x, final int y, final int[] size, final Way way)
        {
            final Box box = new Box(x, y, size[0], size[1]);
            if (!onScreen(scene, box))
            {
                return false;
            }
            for (final Box f : forbidden)
            {
                if (box.intersects(f))
                {
                    return false;
                }
            }
            long busy = 0;
            for (final Box b : scene.busy())
            {
                busy += box.overlap(b);
            }
            final Placement p = new Placement(x, y, size[0], size[1], size[2], way, busy > 0);
            if (busy == 0)
            {
                found = p;
                return true;
            }
            if (busy < fallbackBusy)
            {
                fallback = p;
                fallbackBusy = busy;
            }
            return false;
        }

        @Nullable
        Placement anywhere(final int[] widths, final Way way)
        {
            final Placement p = grid(widths, way);
            return p != null ? p : fallback;
        }

        /**
         * The nearest valid position off the busy pieces on a grid of 4, at the widest width that has one.
         */
        @Nullable
        private Placement grid(final int[] widths, final Way way)
        {
            final Box t = scene.target();
            final int tx = t != null ? t.centerX() : scene.width() / 2;
            final int ty = t != null ? t.centerY() : scene.height();
            for (final int w : widths)
            {
                final int[] size = size(w);
                Placement best = null;
                long bestScore = Long.MAX_VALUE;
                for (int y = MARGIN; y + size[1] <= scene.height() - MARGIN; y += GRID)
                {
                    for (int x = MARGIN; x + size[0] <= scene.width() - MARGIN; x += GRID)
                    {
                        final Placement before = found;
                        if (!tryAt(x, y, size, way))
                        {
                            continue;
                        }
                        final Placement p = found;
                        found = before;
                        final long dx = x + size[0] / 2 - tx;
                        final long dy = y + size[1] / 2 - ty;
                        final long score = dx * dx + dy * dy;
                        if (score < bestScore)
                        {
                            best = p;
                            bestScore = score;
                        }
                    }
                }
                if (best != null)
                {
                    return best;
                }
            }
            return null;
        }
    }
}
