package fr.kodistan.interregne.client.arena;

import fr.kodistan.interregne.network.ArenaGimmickPayload;
import net.minecraft.client.DeltaTracker;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.network.chat.Component;
import net.minecraft.util.Mth;

/**
 * The banner of the periodic events (mod/docs/arenes-gameplay.md, 2.5 and 12), at the top centre, for every arena
 * event and the Frenzy: during the warning « Éruption dans 4 s » blinking with a bar filling up; once active, the
 * event's name, what it does, « Fin dans 12 s » and a bar draining. The Frenzy also lights the edges of the screen.
 * Texts by event id ({@code interregne.arena.event.<id>}, {@code .warning}, {@code .active}), with a fallback for an id
 * without its keys yet.
 */
public final class EventBannerHud implements HudPart
{
    public static final String FRENZY = "frenesie";
    /** Captures only (while UiShot runs): the countdown stays as sent, so two frames of one capture show the same figure. */
    private static boolean frozen;

    public static void freeze(final boolean value)
    {
        frozen = value;
    }

    /** Every countdown of the arena HUD stands still while a capture runs ({@link GimmickHudLayer#ticksLeft}). */
    static boolean frozen()
    {
        return frozen && fr.kodistan.interregne.client.dev.DevOverrides.hover != null;
    }

    private static final int PLATE = 0xD0120C08;
    private static final int EDGE = 0xFF000000;
    private static final int WARN = 0xFFFF9A1F;
    private static final int ACTIVE = 0xFFFF4A2E;
    private static final int GOLD = 0xFFFFC940;
    private static final int WHITE = 0xFFFFFFFF;
    private static final int GREY = 0xFFC8C0B0;
    private static final int PAD = 5;
    private static final int BAR = 3;
    /** Never wider than this share of the screen: the top left column and the kill feed stay clear. */
    private static final float MAX_SHARE = 0.44F;

    @Override
    public Anchor anchor()
    {
        return Anchor.TOP_CENTER;
    }

    @Override
    public int order()
    {
        return 0;
    }

    @Override
    public int render(final GuiGraphics graphics, final DeltaTracker delta, final int y)
    {
        final ArenaGimmickPayload state = GimmickHudLayer.state();
        if (state == null || !state.eventRunning())
        {
            return 0;
        }
        final Minecraft mc = Minecraft.getInstance();
        final Font font = mc.font;
        final String id = state.event();
        final String key = "interregne.arena.event." + id;
        final String name = Component.translatableWithFallback(key, capitalized(id)).getString();
        final int left = GimmickHudLayer.ticksLeft(state.ticksLeft());
        final int seconds = Math.max(1, Mth.ceil(left / 20F));
        final float share = state.phaseTicks() <= 0 ? 0F : Mth.clamp((float) left / state.phaseTicks(), 0F, 1F);
        final boolean warning = state.phase() == ArenaGimmickPayload.WARNING;
        final boolean frenzy = FRENZY.equals(id);

        final String title;
        final String under;
        final String corner;
        if (warning)
        {
            title = Component.translatableWithFallback(key + ".warning", name + " dans %s s", seconds).getString();
            under = "";
            corner = "";
        }
        else
        {
            title = name.toUpperCase(java.util.Locale.ROOT);
            under = Component.translatableWithFallback(key + ".active", "").getString();
            corner = Component.translatableWithFallback("interregne.arena.event.ends", "Fin dans %s s", seconds).getString();
        }

        final float scale = HitMarkerHud.scale(mc);
        final float titleScale = 1.5F;
        int inner = (int) Math.ceil(font.width(title) * titleScale);
        inner = Math.max(inner, font.width(under));
        inner = Math.max(inner, font.width(corner));
        final int width = inner + PAD * 2;
        final int lines = under.isEmpty() && corner.isEmpty() ? 0 : (!under.isEmpty() && !corner.isEmpty() ? 2 : 1);
        final int height = PAD + (int) Math.ceil(8 * titleScale) + lines * 10 + 3 + BAR + PAD - 2;
        // The whole banner shrinks to fit when a text is long, never cut
        final float fit = Math.min(scale, graphics.guiWidth() * MAX_SHARE / width);

        final long now = System.currentTimeMillis();
        final float blink = warning ? 0.55F + 0.45F * Mth.sin(now / 90F) : 1F;
        final int accent = frenzy ? GOLD : warning ? WARN : ACTIVE;

        graphics.pose().pushPose();
        graphics.pose().translate(graphics.guiWidth() / 2F, y, 0);
        graphics.pose().scale(fit, fit, 1);
        final int x0 = -width / 2;
        graphics.fill(x0 - 1, -1, x0 + width + 1, height + 1, EDGE);
        graphics.fill(x0, 0, x0 + width, height, PLATE);
        graphics.fill(x0, 0, x0 + width, 1, withAlpha(accent, blink));
        int line = PAD;
        graphics.pose().pushPose();
        graphics.pose().translate(0, line, 0);
        graphics.pose().scale(titleScale, titleScale, 1);
        final int tw = font.width(title);
        graphics.drawString(font, title, -tw / 2, 0, withAlpha(warning ? WARN : frenzy ? GOLD : WHITE, blink), true);
        graphics.pose().popPose();
        line += (int) Math.ceil(8 * titleScale) + 2;
        if (!under.isEmpty())
        {
            graphics.drawString(font, under, -font.width(under) / 2, line, GREY, true);
            line += 10;
        }
        if (!corner.isEmpty())
        {
            graphics.drawString(font, corner, -font.width(corner) / 2, line, accent, true);
            line += 10;
        }
        line += 1;
        // Warning: fills up to the start; active: drains to the end
        final float bar = warning ? 1F - share : share;
        graphics.fill(x0 + PAD, line, x0 + width - PAD, line + BAR, 0x80000000);
        graphics.fill(x0 + PAD, line, x0 + PAD + Math.round((width - PAD * 2) * bar), line + BAR, accent);
        graphics.pose().popPose();
        GimmickHudLayer.span(graphics.guiWidth() / 2F - (width / 2F + 1) * fit, graphics.guiWidth() / 2F + (width / 2F + 1) * fit);

        if (frenzy && !warning)
        {
            frenzyEdges(graphics, now);
        }
        return Math.round((height + 4) * fit);
    }

    /** The Frenzy's glowing edges: a warm pulse all around the screen, thin enough to never hide anything. */
    private static void frenzyEdges(final GuiGraphics graphics, final long now)
    {
        final int w = graphics.guiWidth();
        final int h = graphics.guiHeight();
        final float pulse = 0.5F + 0.5F * Mth.sin(now / 160F);
        for (int i = 0; i < 6; i++)
        {
            final int a = (int) ((70 - i * 11) * (0.6F + 0.4F * pulse));
            if (a <= 0)
            {
                continue;
            }
            final int color = (a << 24) | 0xFF6A10;
            graphics.fill(0, i, w, i + 1, color);
            graphics.fill(0, h - i - 1, w, h - i, color);
            graphics.fill(i, 0, i + 1, h, color);
            graphics.fill(w - i - 1, 0, w - i, h, color);
        }
    }

    private static int withAlpha(final int color, final float alpha)
    {
        return ((int) (((color >>> 24) & 0xFF) * Mth.clamp(alpha, 0F, 1F)) << 24) | (color & 0xFFFFFF);
    }

    private static String capitalized(final String id)
    {
        return id.isEmpty() ? id : Character.toUpperCase(id.charAt(0)) + id.substring(1);
    }
}
