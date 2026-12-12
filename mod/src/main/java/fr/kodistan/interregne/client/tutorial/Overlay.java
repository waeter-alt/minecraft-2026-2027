package fr.kodistan.interregne.client.tutorial;

import com.mojang.math.Axis;
import fr.kodistan.interregne.InterregneMod;
import fr.kodistan.interregne.client.dev.LayoutProbe;
import fr.kodistan.interregne.client.hud.InterregneHud;
import fr.kodistan.interregne.client.ui.Palette;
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
import java.util.List;

/**
 * The tutorial drawn over a screen: the screen darkened around the target, a pulsing gold frame on it, a big bouncing
 * arrow pointing at it, and a parchment bubble saying what to do (« Étape n/15 », the text, a small « Passer le tuto »).
 * <p>
 * It is drawn after the screen, in GUI units, so it follows the GUI scale with no sum of its own. It never blocks a click:
 * a target computed wrong would otherwise lock the player in his menu. Only « Passer le tuto » is taken.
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

        int side = -1;
        if (rect != null && rect.hidden() == 0)
        {
            if (rect.contains(mouseX, mouseY))
            {
                Guides.hover(shown);
            }
            spotlight(graphics, width, height, rect, now);
            side = roomiest(rect, width, height);
            arrowAt(graphics, rect, side, bounce);
        }
        else if (rect != null)
        {
            // Scrolled out of its area: point at the edge it hides behind
            text = SCROLL + text;
            side = rect.hidden() < 0 ? 2 : 3;
            arrowAt(graphics, rect, side, bounce);
        }
        bubble(graphics, font, width, height, rect, side, shown.header(), text, screen, mouseX, mouseY);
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
     * The side with the most room around the target: 0 right, 1 left, 2 below, 3 above.
     */
    static int roomiest(final Anchors.Rect rect, final int width, final int height)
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

    private static void arrowAt(final GuiGraphics graphics, final Anchors.Rect rect, final int side, final int bounce)
    {
        final int reach = ARROW_GAP + ARROW / 2 + bounce;
        final int cx;
        final int cy;
        final float angle;
        switch (side)
        {
            case 0 -> {
                cx = rect.x() + rect.width() + reach;
                cy = rect.centerY();
                angle = Mth.PI;
            }
            case 1 -> {
                cx = rect.x() - reach;
                cy = rect.centerY();
                angle = 0;
            }
            case 2 -> {
                cx = rect.centerX();
                cy = rect.y() + rect.height() + reach;
                angle = -Mth.HALF_PI;
            }
            default -> {
                cx = rect.centerX();
                cy = rect.y() - reach;
                angle = Mth.HALF_PI;
            }
        }
        arrow(graphics, cx, cy, ARROW, angle, GOLD, GOLD_EDGE);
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
      final int side, final String header, final String text, final Screen screen, final int mouseX, final int mouseY)
    {
        final int bw = Math.max(60, Math.min(BUBBLE_MAX_W, width - 2 * MARGIN - 8));
        final List<FormattedCharSequence> lines = font.split(Component.literal(text), bw - 2 * PAD);
        final int bh = PAD + LINE + lines.size() * LINE + 2 + LINE + PAD - 2;
        final int[] at = place(rect, side, bw, bh, width, height);
        final int x = at[0];
        final int y = at[1];

        InterregneHud.roundedPlate(graphics, x, y, x + bw, y + bh, Palette.PAPER, Palette.EDGE, Palette.PAPER_LIGHT);
        graphics.drawString(font, header, x + PAD, y + PAD, Palette.MUTED, false);
        int ty = y + PAD + LINE;
        for (final FormattedCharSequence line : lines)
        {
            graphics.drawString(font, line, x + PAD, ty, Palette.INK, false);
            ty += LINE;
        }
        skipW = font.width(SKIP);
        skipH = LINE;
        skipX = x + bw - PAD - skipW;
        skipY = ty + 2;
        skipScreen = new WeakReference<>(screen);
        final boolean hover = mouseX >= skipX && mouseX < skipX + skipW && mouseY >= skipY && mouseY < skipY + skipH;
        graphics.drawString(font, Component.literal(SKIP).withStyle(s -> s.withUnderlined(hover)), skipX, skipY + 1, hover ? Palette.INK : Palette.MUTED, false);
    }

    /**
     * Where the bubble goes: beyond the arrow, on the target's roomiest side, always wholly on screen; if it would still
     * cover the target, at the top or the bottom of the screen; without a target, at the bottom centre.
     */
    static int[] place(@Nullable final Anchors.Rect rect, final int side, final int bw, final int bh, final int width, final int height)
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
}
