package fr.kodistan.interregne.client.tutorial;

import com.mojang.math.Axis;
import fr.kodistan.interregne.InterregneMod;
import fr.kodistan.interregne.client.build.BuildModeScreen;
import fr.kodistan.interregne.client.dev.LayoutProbe;
import fr.kodistan.interregne.client.hud.InterregneHud;
import fr.kodistan.interregne.client.ui.Palette;
import fr.kodistan.interregne.client.ui.ParchmentScreen;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.Component;
import net.minecraft.util.FormattedCharSequence;
import net.minecraft.util.Mth;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.EventPriority;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.ScreenEvent;
import org.jetbrains.annotations.Nullable;

import java.lang.ref.WeakReference;
import java.lang.reflect.Field;
import java.util.ArrayList;
import java.util.List;

/**
 * The tutorial drawn over a screen: the screen darkened around the target, a pulsing gold frame on it, a big bouncing
 * arrow pointing at it, and a parchment bubble saying what to do (« Étape n/15 », the text, a small « Passer le tuto »).
 * <p>
 * It is drawn after the screen, in GUI units, so it follows the GUI scale with no sum of its own. It never blocks a click:
 * a target computed wrong would otherwise lock the player in his menu. Only « Passer le tuto » is taken.
 * <p>
 * The arrow and the bubble keep off the window's content when they can: the arrow comes in from the window's edge
 * closest to the target, the bubble goes outside the window when there is room, otherwise away from the target's
 * neighbours (the other choices of a list or a grid). Under the mouse the bubble fades, so what it covers can be read.
 */
@EventBusSubscriber(modid = InterregneMod.MODID, value = Dist.CLIENT)
public final class Overlay
{
    private static final int SHADE        = 0x99000000;
    private static final int GOLD         = 0xFFFFC940;
    private static final int GOLD_EDGE    = 0xFF6B4A00;
    private static final int ARROW        = 16;
    private static final int ARROW_GAP    = 4;
    private static final int BOUNCE       = 3;
    private static final int BUBBLE_MAX_W = 180;
    private static final int PAD          = 6;
    private static final int LINE         = 10;
    private static final int MARGIN       = 4;
    private static final String SKIP      = "Passer le tuto";
    private static final String SCROLL    = "Fais défiler. ";
    /** The smallest arrow squeezed between a target and the screen's edge. */
    private static final int ARROW_MIN    = 10;
    /** The bubble's opacity while the mouse is over it. */
    private static final int FADED        = 0x50;
    /** How far sideways a target's neighbours reach, at most. */
    private static final int NEIGHBOUR_X  = 40;

    @Nullable
    private static Field[] panelFields;
    private static boolean panelLooked;

    private static WeakReference<Screen> skipScreen = new WeakReference<>(null);
    private static int skipX;
    private static int skipY;
    private static int skipW;
    private static int skipH;

    private Overlay()
    {
    }

    @SubscribeEvent(priority = EventPriority.LOWEST)
    public static void onRenderPost(final ScreenEvent.Render.Post event)
    {
        final Screen screen = event.getScreen();
        final Guides.Shown shown = Guides.shown(screen);
        if (shown == null)
        {
            skipScreen = new WeakReference<>(null);
            return;
        }
        final GuiGraphics graphics = event.getGuiGraphics();
        LayoutProbe.layer(2);
        graphics.pose().pushPose();
        graphics.pose().translate(0, 0, 450);
        draw(graphics, Minecraft.getInstance().font, screen, shown, event.getMouseX(), event.getMouseY());
        graphics.pose().popPose();
        LayoutProbe.layer(1);
    }

    @SubscribeEvent
    public static void onMouse(final ScreenEvent.MouseButtonPressed.Pre event)
    {
        if (skipScreen.get() == event.getScreen() && event.getScreen() != null
              && event.getMouseX() >= skipX && event.getMouseX() < skipX + skipW && event.getMouseY() >= skipY && event.getMouseY() < skipY + skipH)
        {
            ClientTutorial.skip();
            skipScreen = new WeakReference<>(null);
            event.setCanceled(true);
        }
    }

    private static void draw(final GuiGraphics graphics, final Font font, final Screen screen, final Guides.Shown shown, final int mouseX, final int mouseY)
    {
        final int width = screen.width;
        final int height = screen.height;
        final Anchors.Rect rect = shown.anchor() == null ? null : Anchors.get(shown.anchor());
        String text = shown.text();
        final long now = System.currentTimeMillis();
        final int bounce = Math.round(BOUNCE * (0.5f + 0.5f * Mth.sin(now / 160f)));

        final int[] panel = panel(screen);
        int side = -1;
        if (rect != null && rect.hidden() == 0)
        {
            if (rect.contains(mouseX, mouseY))
            {
                Guides.hover(shown);
            }
            spotlight(graphics, width, height, rect, now);
            side = arrowSide(rect, width, height, panel);
            arrowAt(graphics, rect, side, bounce, width, height);
        }
        else if (rect != null)
        {
            // Scrolled out of its area: point at the edge it hides behind
            text = SCROLL + text;
            side = rect.hidden() < 0 ? 2 : 3;
            arrowAt(graphics, rect, side, bounce, width, height);
        }
        bubble(graphics, font, width, height, rect, side, shown.header(), text, screen, mouseX, mouseY, panel, busy(screen));
    }

    // --- Spotlight ---

    private static void spotlight(final GuiGraphics graphics, final int width, final int height, final Anchors.Rect rect, final long now)
    {
        final int x0 = Math.max(0, rect.x() - 2);
        final int y0 = Math.max(0, rect.y() - 2);
        final int x1 = Math.min(width, rect.x() + rect.width() + 2);
        final int y1 = Math.min(height, rect.y() + rect.height() + 2);
        graphics.fill(0, 0, width, y0, SHADE);
        graphics.fill(0, y1, width, height, SHADE);
        graphics.fill(0, y0, x0, y1, SHADE);
        graphics.fill(x1, y0, width, y1, SHADE);
        // The frame breathes in opacity over about 1.2 s
        final float pulse = 0.55f + 0.45f * Mth.sin((float) (now % 1200) / 1200f * Mth.TWO_PI);
        final int color = ((int) (pulse * 255) << 24) | (GOLD & 0xFFFFFF);
        graphics.fill(x0, y0, x1, y0 + 2, color);
        graphics.fill(x0, y1 - 2, x1, y1, color);
        graphics.fill(x0, y0 + 2, x0 + 2, y1 - 2, color);
        graphics.fill(x1 - 2, y0 + 2, x1, y1 - 2, color);
    }

    /**
     * The arrow's side for the screen open now (UiShot reads it by reflection): see {@link #arrowSide}.
     */
    static int roomiest(final Anchors.Rect rect, final int width, final int height)
    {
        return arrowSide(rect, width, height, panel(Minecraft.getInstance().screen));
    }

    /**
     * Where the arrow comes from (0 right, 1 left, 2 below, 3 above): from the window's edge closest to the target, so it
     * crosses as little of the window as possible and does not land on the next row or cell of a list. Without a window
     * known, or when no side has room on screen, the side with the most room.
     */
    static int arrowSide(final Anchors.Rect rect, final int width, final int height, @Nullable final int[] panel)
    {
        if (panel != null && inside(rect, panel))
        {
            final int[] gap = {panel[0] + panel[2] - (rect.x() + rect.width()), rect.x() - panel[0], panel[1] + panel[3] - (rect.y() + rect.height()),
              rect.y() - panel[1]};
            int best = -1;
            for (int i = 0; i < gap.length; i++)
            {
                if (arrowSize(rect, i, width, height) > 0 && (best < 0 || gap[i] < gap[best]))
                {
                    best = i;
                }
            }
            if (best >= 0)
            {
                return best;
            }
        }
        return mostRoom(rect, width, height);
    }

    /**
     * The side with the most room around the target: 0 right, 1 left, 2 below, 3 above.
     */
    private static int mostRoom(final Anchors.Rect rect, final int width, final int height)
    {
        final int right = width - (rect.x() + rect.width());
        final int left = rect.x();
        final int below = height - (rect.y() + rect.height());
        final int above = rect.y();
        // Sideways room counts a little more: a bubble is wider than tall
        final int[] room = {right, left, below * 2, above * 2};
        int best = 0;
        for (int i = 1; i < room.length; i++)
        {
            if (room[i] > room[best])
            {
                best = i;
            }
        }
        return best;
    }

    /**
     * The screen's room between the target and the screen's edge on this side.
     */
    private static int room(final Anchors.Rect rect, final int side, final int width, final int height)
    {
        return switch (side)
        {
            case 0 -> width - (rect.x() + rect.width());
            case 1 -> rect.x();
            case 2 -> height - (rect.y() + rect.height());
            default -> rect.y();
        };
    }

    /**
     * The arrow's size on this side: full when it fits with its gap, smaller and with its tip just on the target's edge
     * when the target hugs the screen's edge, 0 when even that does not fit.
     */
    static int arrowSize(final Anchors.Rect rect, final int side, final int width, final int height)
    {
        final int room = room(rect, side, width, height);
        if (room >= ARROW_GAP + ARROW + BOUNCE + 1)
        {
            return ARROW;
        }
        final int squeezed = Math.min(ARROW, room + 2 - BOUNCE - 1);
        return squeezed >= ARROW_MIN ? squeezed : 0;
    }

    private static int arrowGap(final int size)
    {
        return size >= ARROW ? ARROW_GAP : -2;
    }

    /**
     * The arrow's centre for this bounce ({@code x, y}).
     */
    private static int[] arrowCentre(final Anchors.Rect rect, final int side, final int size, final int bounce)
    {
        final int reach = arrowGap(size) + size / 2 + bounce;
        return switch (side)
        {
            case 0 -> new int[] {rect.x() + rect.width() + reach, rect.centerY()};
            case 1 -> new int[] {rect.x() - reach, rect.centerY()};
            case 2 -> new int[] {rect.centerX(), rect.y() + rect.height() + reach};
            default -> new int[] {rect.centerX(), rect.y() - reach};
        };
    }

    /**
     * All the room the arrow takes while it bounces ({@code x, y, width, height}).
     */
    private static int[] arrowBox(final Anchors.Rect rect, final int side, final int width, final int height)
    {
        final int size = Math.max(ARROW_MIN, arrowSize(rect, side, width, height));
        final int[] near = arrowCentre(rect, side, size, 0);
        final int[] far = arrowCentre(rect, side, size, BOUNCE);
        final int half = size / 2 + 2;
        final int x0 = Math.min(near[0], far[0]) - half;
        final int y0 = Math.min(near[1], far[1]) - half;
        return new int[] {x0, y0, Math.max(near[0], far[0]) + half - x0, Math.max(near[1], far[1]) + half - y0};
    }

    private static void arrowAt(final GuiGraphics graphics, final Anchors.Rect rect, final int side, final int bounce, final int width, final int height)
    {
        final int size = Math.max(ARROW_MIN, arrowSize(rect, side, width, height));
        final int[] c = arrowCentre(rect, side, size, bounce);
        final float angle = switch (side)
        {
            case 0 -> Mth.PI;
            case 1 -> 0;
            case 2 -> -Mth.HALF_PI;
            default -> Mth.HALF_PI;
        };
        arrow(graphics, c[0], c[1], size, angle, GOLD, GOLD_EDGE);
    }

    /**
     * A big arrow drawn with fills, centred on (cx, cy), pointing at {@code angle} (radians, 0 = right, y down). Shared by
     * the screen overlay and the HUD's edge arrow.
     */
    public static void arrow(final GuiGraphics graphics, final float cx, final float cy, final int size, final float angle, final int fill, final int edge)
    {
        graphics.pose().pushPose();
        graphics.pose().translate(cx, cy, 0);
        graphics.pose().mulPose(Axis.ZP.rotation(angle));
        arrowShape(graphics, size + 2, edge);
        arrowShape(graphics, size, fill);
        graphics.pose().popPose();
    }

    private static void arrowShape(final GuiGraphics graphics, final int size, final int color)
    {
        final int half = size / 2;
        final int shaft = Math.max(2, size / 6);
        // Shaft: the back half, a third of the height
        graphics.fill(-half, -shaft, 0, shaft, color);
        // Head: columns shrinking toward the tip
        for (int x = 0; x < half; x++)
        {
            final int h = half - x;
            graphics.fill(x, -h, x + 1, h, color);
        }
    }

    // --- Bubble ---

    private static void bubble(final GuiGraphics graphics, final Font font, final int width, final int height, @Nullable final Anchors.Rect rect,
      final int side, final String header, final String text, final Screen screen, final int mouseX, final int mouseY, @Nullable final int[] panel,
      final List<int[]> busy)
    {
        final int bw = Math.max(60, Math.min(BUBBLE_MAX_W, width - 2 * MARGIN - 8));
        final List<FormattedCharSequence> lines = font.split(Component.literal(text), bw - 2 * PAD);
        final int bh = PAD + LINE + lines.size() * LINE + 2 + LINE + PAD - 2;
        final int[] at = place(rect, side, bw, bh, width, height, panel, busy);
        final int x = at[0];
        final int y = at[1];
        int ty = y + PAD + LINE + lines.size() * LINE;
        skipW = font.width(SKIP);
        skipH = LINE;
        skipX = x + bw - PAD - skipW;
        skipY = ty + 2;
        skipScreen = new WeakReference<>(screen);
        final boolean hover = mouseX >= skipX && mouseX < skipX + skipW && mouseY >= skipY && mouseY < skipY + skipH;
        // Over the bubble but not on « Passer le tuto »: it fades, so what it covers can be read (clicks go through anyway)
        final boolean faded = !hover && mouseX >= x && mouseX < x + bw && mouseY >= y && mouseY < y + bh;

        InterregneHud.roundedPlate(graphics, x, y, x + bw, y + bh, fade(Palette.PAPER, faded), fade(Palette.EDGE, faded), fade(Palette.PAPER_LIGHT, faded));
        graphics.drawString(font, header, x + PAD, y + PAD, fade(Palette.MUTED, faded), false);
        ty = y + PAD + LINE;
        for (final FormattedCharSequence line : lines)
        {
            graphics.drawString(font, line, x + PAD, ty, fade(Palette.INK, faded), false);
            ty += LINE;
        }
        graphics.drawString(font, Component.literal(SKIP).withStyle(s -> s.withUnderlined(hover)), skipX, skipY + 1, hover ? Palette.INK : Palette.MUTED, false);
    }

    private static int fade(final int color, final boolean faded)
    {
        return faded ? (FADED << 24) | (color & 0xFFFFFF) : color;
    }

    /**
     * Where the bubble goes on the screen open now (UiShot reads it by reflection): see the method below.
     */
    static int[] place(@Nullable final Anchors.Rect rect, final int side, final int bw, final int bh, final int width, final int height)
    {
        final Screen screen = Minecraft.getInstance().screen;
        return place(rect, side, bw, bh, width, height, panel(screen), busy(screen));
    }

    /**
     * Where the bubble goes, as below, then off what a screen without a window draws over the world ({@code busy}: the build
     * mode's cards, hint and dock). The build mode's hint (« Pointez le sol ») sits at the bottom centre, where a bubble
     * without a target would go, and it is the very instruction of the step.
     */
    static int[] place(@Nullable final Anchors.Rect rect, final int side, final int bw, final int bh, final int width, final int height, @Nullable final int[] panel,
      final List<int[]> busy)
    {
        final int[] at = place(rect, side, bw, bh, width, height, panel);
        if (busy.isEmpty() || covered(at, bw, bh, busy) == 0)
        {
            return at;
        }
        final List<int[]> tries = new ArrayList<>();
        for (final int[] box : busy)
        {
            // Just above or below each piece, at the bubble's column, then at the piece's
            tries.add(new int[] {at[0], box[1] - MARGIN - bh});
            tries.add(new int[] {at[0], box[1] + box[3] + MARGIN});
            tries.add(new int[] {box[0] + (box[2] - bw) / 2, box[1] - MARGIN - bh});
        }
        tries.add(new int[] {(width - bw) / 2, MARGIN});
        tries.add(new int[] {width - bw - MARGIN, MARGIN});
        tries.add(new int[] {width - bw - MARGIN, height - bh - MARGIN});
        tries.add(new int[] {width - bw - MARGIN, (height - bh) / 2});
        final int[] spot = rect == null || side < 0 ? null : new int[] {rect.x() - 2, rect.y() - 2, rect.width() + 4, rect.height() + 4};
        final int[] arrow = rect == null || side < 0 ? null : arrowBox(rect, side, width, height);
        int[] best = at;
        long bestScore = covered(at, bw, bh, busy) * 10_000L;
        for (final int[] raw : tries)
        {
            final int[] t = {clamp(raw[0], width - bw), clamp(raw[1], height - bh)};
            if (spot != null && (covers(t, bw, bh, spot) || covers(t, bw, bh, arrow)))
            {
                continue;
            }
            final long dx = t[0] - at[0];
            final long dy = t[1] - at[1];
            final long score = covered(t, bw, bh, busy) * 10_000L + dx * dx + dy * dy;
            if (score < bestScore)
            {
                best = t;
                bestScore = score;
            }
        }
        return best;
    }

    private static long covered(final int[] at, final int bw, final int bh, final List<int[]> boxes)
    {
        long sum = 0;
        for (final int[] box : boxes)
        {
            sum += area(at, bw, bh, box);
        }
        return sum;
    }

    /**
     * What a screen without a window draws over the world, for the bubble to keep off: the build mode's pieces, nothing
     * for the others.
     */
    static List<int[]> busy(@Nullable final Screen screen)
    {
        return screen instanceof BuildModeScreen build ? build.occupied() : List.of();
    }

    /**
     * Where the bubble goes, always wholly on screen, never on the target nor on the arrow:
     * <ol>
     * <li>outside the window when there is room beside, above or below it, as near the target as it can;</li>
     * <li>otherwise inside, away from the target's neighbours (its row and the rows around, its column): beyond the
     * target on one of its sides or in a bottom corner of the screen, whichever covers the least of them, then the
     * nearest;</li>
     * <li>without a window known, beyond the arrow as before.</li>
     * </ol>
     * Without a target, at the bottom centre, below the window if it fits there.
     */
    static int[] place(@Nullable final Anchors.Rect rect, final int side, final int bw, final int bh, final int width, final int height, @Nullable final int[] panel)
    {
        if (panel == null)
        {
            return besideArrow(rect, side, bw, bh, width, height);
        }
        if (rect == null || side < 0)
        {
            final int below = panel[1] + panel[3] + MARGIN;
            final int x = clamp((width - bw) / 2, width - bw);
            return below + bh <= height - MARGIN ? new int[] {x, below} : besideArrow(rect, side, bw, bh, width, height);
        }
        final int[] arrow = arrowBox(rect, side, width, height);
        final int[] spot = {rect.x() - 2, rect.y() - 2, rect.width() + 4, rect.height() + 4};
        // Outside the window: beside it at the target's height, or above / below it at the target's column
        final List<int[]> outside = new ArrayList<>();
        if (panel[0] - 2 * MARGIN >= bw)
        {
            outside.add(new int[] {panel[0] - MARGIN - bw, clamp(rect.centerY() - bh / 2, height - bh)});
        }
        if (width - (panel[0] + panel[2]) - 2 * MARGIN >= bw)
        {
            outside.add(new int[] {panel[0] + panel[2] + MARGIN, clamp(rect.centerY() - bh / 2, height - bh)});
        }
        if (panel[1] - 2 * MARGIN >= bh)
        {
            outside.add(new int[] {clamp(rect.centerX() - bw / 2, width - bw), panel[1] - MARGIN - bh});
        }
        if (height - (panel[1] + panel[3]) - 2 * MARGIN >= bh)
        {
            outside.add(new int[] {clamp(rect.centerX() - bw / 2, width - bw), panel[1] + panel[3] + MARGIN});
        }
        int[] best = null;
        long bestScore = Long.MAX_VALUE;
        for (final int[] at : outside)
        {
            final long score = distance(at, bw, bh, rect);
            if (!covers(at, bw, bh, spot) && !covers(at, bw, bh, arrow) && score < bestScore)
            {
                best = at;
                bestScore = score;
            }
        }
        if (best != null)
        {
            return best;
        }
        // Inside: the target's neighbours are the cells of its row and of the rows just around, and of its column. Sideways
        // only the next cell's start: a wide button would otherwise make the whole width of the window its neighbour, and
        // push the bubble onto what the step is about (the Filons' result above « Ramasser »)
        final int reachX = Math.min(rect.width(), NEIGHBOUR_X);
        final int reachY = 2 * Math.max(rect.height(), 16);
        final int[] neighbours = {rect.x() - reachX, rect.y() - reachY, rect.width() + 2 * reachX, rect.height() + 2 * reachY};
        final int far = ARROW_GAP + ARROW + BOUNCE + 4;
        final List<int[]> inside = new ArrayList<>();
        inside.add(new int[] {rect.x() + rect.width() + far, rect.centerY() - bh / 2});
        inside.add(new int[] {rect.x() - far - bw, rect.centerY() - bh / 2});
        inside.add(new int[] {rect.centerX() - bw / 2, rect.y() + rect.height() + far});
        inside.add(new int[] {rect.centerX() - bw / 2, rect.y() - far - bh});
        inside.add(new int[] {MARGIN, height - bh - MARGIN});
        inside.add(new int[] {width - bw - MARGIN, height - bh - MARGIN});
        for (final int[] raw : inside)
        {
            final int[] at = {clamp(raw[0], width - bw), clamp(raw[1], height - bh)};
            if (covers(at, bw, bh, spot) || covers(at, bw, bh, arrow))
            {
                continue;
            }
            final long score = area(at, bw, bh, neighbours) * 10_000L + distance(at, bw, bh, rect);
            if (score < bestScore)
            {
                best = at;
                bestScore = score;
            }
        }
        return best != null ? best : besideArrow(rect, side, bw, bh, width, height);
    }

    /**
     * The bubble beyond the arrow, on its side, wholly on screen; if it would still cover the target, at the top or the
     * bottom of the screen; without a target, at the bottom centre.
     */
    private static int[] besideArrow(@Nullable final Anchors.Rect rect, final int side, final int bw, final int bh, final int width, final int height)
    {
        int x;
        int y;
        if (rect == null || side < 0)
        {
            x = (width - bw) / 2;
            y = height - bh - 8;
            return new int[] {clamp(x, width - bw), clamp(y, height - bh)};
        }
        final int far = ARROW_GAP + ARROW + BOUNCE + 4;
        switch (side)
        {
            case 0 -> {
                x = rect.x() + rect.width() + far;
                y = rect.centerY() - bh / 2;
            }
            case 1 -> {
                x = rect.x() - far - bw;
                y = rect.centerY() - bh / 2;
            }
            case 2 -> {
                x = rect.centerX() - bw / 2;
                y = rect.y() + rect.height() + far;
            }
            default -> {
                x = rect.centerX() - bw / 2;
                y = rect.y() - far - bh;
            }
        }
        x = clamp(x, width - bw);
        y = clamp(y, height - bh);
        if (overlaps(x, y, bw, bh, rect))
        {
            final int top = MARGIN;
            final int bottom = clamp(height - bh - MARGIN, height - bh);
            y = !overlaps(x, bottom, bw, bh, rect) ? bottom : !overlaps(x, top, bw, bh, rect) ? top : y;
        }
        return new int[] {x, y};
    }

    private static int clamp(final int value, final int max)
    {
        return Math.max(MARGIN, Math.min(value, max - MARGIN));
    }

    private static boolean overlaps(final int x, final int y, final int w, final int h, final Anchors.Rect rect)
    {
        return x < rect.x() + rect.width() && rect.x() < x + w && y < rect.y() + rect.height() && rect.y() < y + h;
    }

    /**
     * Whether the bubble at {@code at} covers the box {@code x, y, width, height}.
     */
    private static boolean covers(final int[] at, final int bw, final int bh, final int[] box)
    {
        return area(at, bw, bh, box) > 0;
    }

    private static long area(final int[] at, final int bw, final int bh, final int[] box)
    {
        final long w = Math.min(at[0] + bw, box[0] + box[2]) - Math.max(at[0], box[0]);
        final long h = Math.min(at[1] + bh, box[1] + box[3]) - Math.max(at[1], box[1]);
        return w > 0 && h > 0 ? w * h : 0;
    }

    /**
     * Squared distance between the bubble's centre and the target's.
     */
    private static long distance(final int[] at, final int bw, final int bh, final Anchors.Rect rect)
    {
        final long dx = at[0] + bw / 2 - rect.centerX();
        final long dy = at[1] + bh / 2 - rect.centerY();
        return dx * dx + dy * dy;
    }

    private static boolean inside(final Anchors.Rect rect, final int[] panel)
    {
        return rect.x() >= panel[0] && rect.y() >= panel[1] && rect.x() + rect.width() <= panel[0] + panel[2] && rect.y() + rect.height() <= panel[1] + panel[3];
    }

    /**
     * The window's sheet ({@code x, y, width, height}) of an Interrègne window, or null for another screen (the build
     * mode, the skill tree). {@code ParchmentScreen}'s fields are protected: read by reflection rather than opening the
     * window's class for the tutorial alone.
     */
    @Nullable
    static int[] panel(@Nullable final Screen screen)
    {
        if (!(screen instanceof ParchmentScreen))
        {
            return null;
        }
        if (!panelLooked)
        {
            panelLooked = true;
            try
            {
                final Field[] fields = new Field[4];
                final String[] names = {"x0", "y0", "w", "h"};
                for (int i = 0; i < names.length; i++)
                {
                    fields[i] = ParchmentScreen.class.getDeclaredField(names[i]);
                    fields[i].setAccessible(true);
                }
                panelFields = fields;
            }
            catch (final ReflectiveOperationException | RuntimeException e)
            {
                InterregneMod.LOGGER.warn("Tutoriel : cadre des fenêtres illisible, la bulle se place sans lui", e);
                panelFields = null;
            }
        }
        if (panelFields == null)
        {
            return null;
        }
        try
        {
            final int[] panel = new int[4];
            for (int i = 0; i < 4; i++)
            {
                panel[i] = panelFields[i].getInt(screen);
            }
            return panel[2] > 0 && panel[3] > 0 ? panel : null;
        }
        catch (final ReflectiveOperationException | RuntimeException e)
        {
            return null;
        }
    }
}
