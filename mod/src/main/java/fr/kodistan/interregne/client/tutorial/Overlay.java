package fr.kodistan.interregne.client.tutorial;

import com.mojang.math.Axis;
import fr.kodistan.interregne.InterregneMod;
import fr.kodistan.interregne.client.build.BuildModeScreen;
import fr.kodistan.interregne.client.dev.LayoutProbe;
import fr.kodistan.interregne.client.hud.InterregneHud;
import fr.kodistan.interregne.client.tutorial.BubblePlacement.Box;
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
import org.lwjgl.glfw.GLFW;

import java.lang.ref.WeakReference;
import java.lang.reflect.Field;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;

/**
 * The tutorial drawn over a screen: the screen darkened around the lit zone, a pulsing gold frame on it, a big bouncing
 * arrow pointing at it, and a parchment bubble (« Étape n/21 », the text, « Passer le tuto » and, for an explanation,
 * « Suivant »).
 * <p>
 * It is drawn after the screen, in GUI units, so it follows the GUI scale with no sum of its own. The bubble is placed by
 * {@link BubblePlacement}: it <b>never covers its target</b> (nor the core of a large zone), at any GUI scale.
 * <p>
 * <b>Clicks</b> (conception 2.2), judged by {@link ClickGate} on the frame drawn last: during a guided sub-step, a click
 * outside the lit zone is refused and logged ({@code Tutoriel : clic hors zone refusé}); during an explanation only
 * « Suivant » passes. « Suivant » and « Passer le tuto » are taken by the bubble: their press and their release never
 * reach the screen below. Escape always passes, and closes the screen as usual. A target expected but absent locks
 * nothing. Under the mouse the bubble fades, so what it covers can be read.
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
    private static final int PAD          = BubblePlacement.PAD;
    private static final int LINE         = BubblePlacement.LINE;
    private static final int MARGIN       = BubblePlacement.MARGIN;
    private static final String SKIP      = "Passer le tuto";
    private static final String NEXT      = "Suivant";
    private static final String SCROLL    = "Fais défiler. ";
    /** The smallest arrow squeezed between a target and the screen's edge. */
    private static final int ARROW_MIN    = 10;
    /** The bubble's opacity while the mouse is over it. */
    private static final int FADED        = 0x50;

    @Nullable
    private static Field[] panelFields;
    private static boolean panelLooked;

    /** One verdict per click, kept from the press to the release. */
    private static final ClickGate GATE = new ClickGate();
    /** The screen the last frame was drawn on, and what it showed. */
    private static WeakReference<Screen> frameScreen = new WeakReference<>(null);
    private static ClickGate.Frame frame = ClickGate.Frame.NONE;
    @Nullable
    private static Guides.Shown frameShown;
    @Nullable
    private static BubblePlacement.Placement framePlacement;
    /** No position kept the bubble off its target (UiShot writes {@code ! bubble-over-spot}). */
    private static boolean frameOverSpot;
    /** The screen's size when the last frame was drawn: after a resize, what it holds is stale until the next frame. */
    private static int frameWidth;
    private static int frameHeight;
    private static final Set<String> warnedOverSpot = new HashSet<>();

    private Overlay()
    {
    }

    // --- Drawing ---

    @SubscribeEvent(priority = EventPriority.LOWEST)
    public static void onRenderPost(final ScreenEvent.Render.Post event)
    {
        final Screen screen = event.getScreen();
        final Guides.Shown shown = Guides.shown(screen);
        frameScreen = new WeakReference<>(screen);
        frameWidth = screen.width;
        frameHeight = screen.height;
        if (shown == null)
        {
            frame = ClickGate.Frame.NONE;
            frameShown = null;
            framePlacement = null;
            frameOverSpot = false;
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

    private static void draw(final GuiGraphics graphics, final Font font, final Screen screen, final Guides.Shown shown, final int mouseX, final int mouseY)
    {
        final int width = screen.width;
        final int height = screen.height;
        final Anchors.Rect rect = shown.anchor() == null ? null : Anchors.get(shown.anchor());
        String text = shown.text();
        final long now = System.currentTimeMillis();
        final int bounce = Math.round(BOUNCE * (0.5f + 0.5f * Mth.sin(now / 160f)));

        final int[] panel = panel(screen);
        Box target = null;
        Box core = null;
        Box arrowBox = null;
        Box spot = null;
        if (rect != null && rect.hidden() == 0)
        {
            spotlight(graphics, width, height, rect, now);
            final int side = arrowSide(rect, width, height, panel);
            arrowAt(graphics, rect, side, bounce, width, height);
            target = box(rect);
            spot = target;
            arrowBox = Box.of(arrowBox(rect, side, width, height));
            final Anchors.Rect c = Anchors.core(shown.anchor());
            core = c == null ? null : box(c);
        }
        else if (rect != null)
        {
            // Scrolled out of its area: point at the edge it hides behind
            text = SCROLL + text;
            final int side = rect.hidden() < 0 ? 2 : 3;
            arrowAt(graphics, rect, side, bounce, width, height);
            target = box(rect);
            arrowBox = Box.of(arrowBox(rect, side, width, height));
        }
        final List<Box> busy = new ArrayList<>();
        for (final int[] b : busy(screen))
        {
            busy.add(Box.of(b));
        }
        final BubblePlacement.Scene scene = new BubblePlacement.Scene(width, height, target, core, arrowBox, panel == null ? null : Box.of(panel), busy);
        final String bubbleText = text;
        BubblePlacement.Placement at = BubblePlacement.place(scene, w -> rows(font, shown, bubbleText, w));
        frameOverSpot = at == null;
        if (at == null)
        {
            // No room anywhere off the target: the narrowest bubble at the top left, and a line in the log (and in UiShot)
            final int w = Math.min(BubblePlacement.WIDTHS[BubblePlacement.WIDTHS.length - 1], width - 2 * MARGIN);
            final int lines = rows(font, shown, bubbleText, w - 2 * PAD);
            at = new BubblePlacement.Placement(MARGIN, MARGIN, w, BubblePlacement.height(lines), lines, BubblePlacement.Way.ANYWHERE, false);
            if (warnedOverSpot.add(String.valueOf(shown.anchor())))
            {
                InterregneMod.LOGGER.warn("Tutoriel : aucune place pour la bulle hors de « {} » ({}x{})", shown.anchor(), width, height);
            }
        }
        framePlacement = at;
        frameShown = shown;
        final Box[] buttons = bubble(graphics, font, at, shown, bubbleText, mouseX, mouseY);
        final Box next = buttons[0];
        final Box skip = buttons[1];
        if (screen instanceof BuildModeScreen)
        {
            final List<Box> allowed = new ArrayList<>();
            for (final String id : new String[] {Anchors.BUILD_DOCK, Anchors.BUILD_CONFIRM, Anchors.BUILD_CATALOGUE})
            {
                final Anchors.Rect r = Anchors.get(id);
                if (r != null && r.hidden() == 0)
                {
                    allowed.add(box(r));
                }
            }
            frame = ClickGate.Frame.build(shown.explain(), at.box(), next, skip, busy, allowed);
        }
        else
        {
            frame = ClickGate.Frame.window(shown.explain(), spot, at.box(), next, skip);
        }
    }

    private static Box box(final Anchors.Rect rect)
    {
        return new Box(rect.x(), rect.y(), rect.width(), rect.height());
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

    /**
     * The bubble's line count for an inner width, as {@link BubblePlacement#rows} counts it.
     */
    private static int rows(final Font font, final Guides.Shown shown, final String text, final int inner)
    {
        return BubblePlacement.rows(font.split(Component.literal(shown.header()), inner).size(), font.split(Component.literal(text), inner).size(),
          stacked(font, shown, inner));
    }

    private static boolean stacked(final Font font, final Guides.Shown shown, final int inner)
    {
        return BubblePlacement.stacked(shown.explain(), font.width(SKIP), nextWidth(font), inner);
    }

    private static int nextWidth(final Font font)
    {
        return font.width(NEXT) + 8;
    }

    /**
     * Draws the bubble at its place and returns its buttons: « Suivant » (null for an action) and « Passer le tuto ».
     */
    private static Box[] bubble(final GuiGraphics graphics, final Font font, final BubblePlacement.Placement at, final Guides.Shown shown,
      final String text, final int mouseX, final int mouseY)
    {
        final int x = at.x();
        final int y = at.y();
        final int bw = at.width();
        final int bh = at.height();
        final int inner = bw - 2 * PAD;
        final List<FormattedCharSequence> header = font.split(Component.literal(shown.header()), inner);
        final List<FormattedCharSequence> lines = font.split(Component.literal(text), inner);
        final int row = at.buttonsY();
        final int nextW = nextWidth(font);
        // Too narrow for both: « Passer le tuto » goes up to the row kept for it (rows), never cut to « Passer »
        final int skipY = stacked(font, shown, inner) ? row - LINE - 1 : row;
        final Box skip = new Box(x + PAD, skipY, font.width(SKIP), LINE);
        final Box next = shown.explain() ? new Box(x + bw - PAD - nextW, row - 1, nextW, LINE + 2) : null;
        final boolean onSkip = skip.contains(mouseX, mouseY);
        final boolean onNext = next != null && next.contains(mouseX, mouseY);
        // Over the bubble but not on a button: it fades, so what it covers can be read
        final boolean faded = !onSkip && !onNext && at.box().contains(mouseX, mouseY);

        InterregneHud.roundedPlate(graphics, x, y, x + bw, y + bh, fade(Palette.PAPER, faded), fade(Palette.EDGE, faded), fade(Palette.PAPER_LIGHT, faded));
        int ty = y + PAD;
        for (final FormattedCharSequence line : header)
        {
            graphics.drawString(font, line, x + PAD, ty, fade(Palette.MUTED, faded), false);
            ty += LINE;
        }
        for (final FormattedCharSequence line : lines)
        {
            graphics.drawString(font, line, x + PAD, ty, fade(Palette.INK, faded), false);
            ty += LINE;
        }
        graphics.drawString(font, Component.literal(SKIP).withStyle(s -> s.withUnderlined(onSkip)), skip.x(), skip.y() + 1,
          onSkip ? Palette.INK : fade(Palette.MUTED, faded), false);
        if (next != null)
        {
            InterregneHud.roundedPlate(graphics, next.x(), next.y(), next.right(), next.bottom(), onNext ? Palette.GREEN_HOVER : fade(Palette.GREEN, faded),
              fade(Palette.EDGE, faded), fade(Palette.GREEN_LIGHT, faded));
            graphics.drawString(font, NEXT, next.x() + 4, next.y() + 2, fade(Palette.GREEN_TEXT, faded), false);
        }
        return new Box[] {next, skip};
    }

    private static int fade(final int color, final boolean faded)
    {
        return faded ? (FADED << 24) | (color & 0xFFFFFF) : color;
    }

    /**
     * What a screen without a window draws over the world, for the bubble to keep off: the build mode's pieces, nothing
     * for the others.
     */
    static List<int[]> busy(@Nullable final Screen screen)
    {
        return screen instanceof BuildModeScreen build ? build.occupied() : List.of();
    }

    // --- Clicks and keys ---

    private static ClickGate.Frame frameFor(@Nullable final Screen screen)
    {
        return screen != null && frameScreen.get() == screen ? frame : ClickGate.Frame.NONE;
    }

    @SubscribeEvent(priority = EventPriority.HIGHEST)
    public static void onMousePressed(final ScreenEvent.MouseButtonPressed.Pre event)
    {
        final ClickGate.Frame f = frameFor(event.getScreen());
        final ClickGate.Verdict verdict = GATE.press(event.getButton(), event.getMouseX(), event.getMouseY(), f);
        switch (verdict)
        {
            case NEXT -> {
                final Guides.Shown shown = frameShown;
                if (shown != null)
                {
                    Guides.next(shown);
                }
            }
            case SKIP -> ClientTutorial.skip();
            case BLOCK -> {
                if (f.bubble() == null || !f.bubble().contains(event.getMouseX(), event.getMouseY()))
                {
                    // The replay's proof that a click outside the lit zone is refused (conception 5.17)
                    InterregneMod.LOGGER.info("Tutoriel : clic hors zone refusé ({}, {}, {})", event.getScreen().getClass().getSimpleName(),
                      (int) event.getMouseX(), (int) event.getMouseY());
                }
            }
            default -> {
            }
        }
        if (verdict.cancels())
        {
            event.setCanceled(true);
        }
    }

    @SubscribeEvent(priority = EventPriority.HIGHEST)
    public static void onMouseReleased(final ScreenEvent.MouseButtonReleased.Pre event)
    {
        if (GATE.release(event.getButton()).cancels())
        {
            event.setCanceled(true);
        }
    }

    @SubscribeEvent(priority = EventPriority.HIGHEST)
    public static void onMouseDragged(final ScreenEvent.MouseDragged.Pre event)
    {
        if (GATE.drag(event.getMouseButton()).cancels())
        {
            event.setCanceled(true);
        }
    }

    @SubscribeEvent(priority = EventPriority.HIGHEST)
    public static void onKeyPressed(final ScreenEvent.KeyPressed.Pre event)
    {
        if (!ClickGate.allowsKey(event.getKeyCode() == GLFW.GLFW_KEY_ESCAPE, frameFor(event.getScreen()), typingTarget()))
        {
            event.setCanceled(true);
        }
    }

    @SubscribeEvent(priority = EventPriority.HIGHEST)
    public static void onCharTyped(final ScreenEvent.CharacterTyped.Pre event)
    {
        if (!ClickGate.allowsKey(false, frameFor(event.getScreen()), typingTarget()))
        {
            event.setCanceled(true);
        }
    }

    /**
     * Whether the lit target is a text field shown on screen (the warehouse's search): keys then reach it.
     */
    private static boolean typingTarget()
    {
        final Guides.Shown shown = frameShown;
        return shown != null && Anchors.typing(shown.anchor()) && Anchors.visible(shown.anchor());
    }

    // --- What the test tools read ---

    /**
     * Whether the last frame was drawn on this screen at its current size. A capture taken right after a GUI scale change,
     * before the screen drew again (a black image in the replay), would otherwise read the bubble of the previous scale
     * and report it {@code ! bubble-cut} on the smaller screen.
     */
    private static boolean drawnNow(@Nullable final Screen screen)
    {
        return screen != null && frameScreen.get() == screen && frameWidth == screen.width && frameHeight == screen.height;
    }

    /**
     * The verdicts' frame drawn last on this screen at its current size ({@link ClickGate.Frame#NONE} for a screen without
     * guide, or not drawn since its last resize).
     */
    public static ClickGate.Frame lastFrame(@Nullable final Screen screen)
    {
        return drawnNow(screen) ? frame : ClickGate.Frame.NONE;
    }

    /**
     * The bubble drawn last on this screen at its current size, or null.
     */
    @Nullable
    public static BubblePlacement.Placement lastPlacement(@Nullable final Screen screen)
    {
        return drawnNow(screen) ? framePlacement : null;
    }

    /**
     * Whether the bubble drawn last on this screen had to sit on its target (no position off it).
     */
    public static boolean lastOverSpot(@Nullable final Screen screen)
    {
        return drawnNow(screen) && frameOverSpot;
    }

    /**
     * The 1st version's placement, kept for the test tools' reflection until they move to {@link #lastPlacement}: the
     * bubble drawn last, or the top left.
     *
     * @deprecated the bubble is placed by {@link BubblePlacement}
     */
    @Deprecated
    static int[] place(@Nullable final Anchors.Rect rect, final int side, final int bw, final int bh, final int width, final int height)
    {
        final BubblePlacement.Placement at = lastPlacement(Minecraft.getInstance().screen);
        return at == null ? new int[] {MARGIN, MARGIN} : new int[] {at.x(), at.y()};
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
