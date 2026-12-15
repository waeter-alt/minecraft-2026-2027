package fr.kodistan.interregne.client.tutorial;

import com.mojang.math.Axis;
import fr.kodistan.interregne.client.hud.InterregneHud;
import fr.kodistan.interregne.client.ui.Palette;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.util.Mth;

/**
 * The tutorial's small drawings, in pixels so they follow the GUI scale: a mouse with its button lit, a key cap, a tick,
 * the gold frame and the arrow. No texture: they stay sharp at every scale and need no asset.
 */
public final class Dessin
{
    public static final int GOLD      = 0xFFFFC940;
    public static final int GOLD_EDGE = 0xFF6B4A00;
    public static final int GOLD_DARK = 0xFFB07A10;
    private static final int OUTLINE  = 0xFF1E1A14;
    private static final int BODY     = 0xFFE8E4DA;
    private static final int BODY_LOW = 0xFFB9B3A5;
    private static final int SHINE    = 0xFFFFFFFF;

    /** A mouse's size: {@link #souris}. */
    public static final int SOURIS_W = 11;
    public static final int SOURIS_H = 15;

    public enum Bouton
    {
        GAUCHE, DROIT, MOLETTE
    }

    private Dessin()
    {
    }

    /**
     * A mouse seen from above, {@link #SOURIS_W} by {@link #SOURIS_H}, with one button lit in gold. {@code pulse} 0..1
     * brightens the lit button, so the eye catches it without reading.
     */
    public static void souris(final GuiGraphics g, final int x, final int y, final Bouton bouton, final float pulse)
    {
        final int w = SOURIS_W;
        final int h = SOURIS_H;
        // Outline with rounded corners
        g.fill(x + 2, y, x + w - 2, y + 1, OUTLINE);
        g.fill(x + 1, y + 1, x + w - 1, y + 2, OUTLINE);
        g.fill(x, y + 2, x + w, y + h - 3, OUTLINE);
        g.fill(x + 1, y + h - 3, x + w - 1, y + h - 1, OUTLINE);
        g.fill(x + 3, y + h - 1, x + w - 3, y + h, OUTLINE);
        // Body
        g.fill(x + 2, y + 1, x + w - 2, y + 2, BODY);
        g.fill(x + 1, y + 2, x + w - 1, y + h - 3, BODY);
        g.fill(x + 2, y + h - 3, x + w - 2, y + h - 1, BODY_LOW);
        g.fill(x + 1, y + h - 5, x + w - 1, y + h - 3, BODY_LOW);
        // The two buttons: the top 6 rows, split in the middle
        final int split = x + w / 2;
        final int lit = mix(GOLD_DARK, GOLD, pulse);
        if (bouton == Bouton.GAUCHE)
        {
            g.fill(x + 2, y + 1, split, y + 2, lit);
            g.fill(x + 1, y + 2, split, y + 7, lit);
        }
        else if (bouton == Bouton.DROIT)
        {
            g.fill(split + 1, y + 1, x + w - 2, y + 2, lit);
            g.fill(split + 1, y + 2, x + w - 1, y + 7, lit);
        }
        g.fill(split, y + 1, split + 1, y + 7, OUTLINE);
        g.fill(x + 1, y + 7, x + w - 1, y + 8, OUTLINE);
        // The wheel
        g.fill(split - 1, y + 2, split + 2, y + 6, bouton == Bouton.MOLETTE ? lit : 0xFF5A5650);
        g.fill(split, y + 3, split + 1, y + 5, bouton == Bouton.MOLETTE ? SHINE : 0xFF8A857C);
        // A light edge on the body's left
        g.fill(x + 1, y + 8, x + 2, y + h - 5, SHINE);
    }

    /**
     * A key cap with its label, 13 high; returns its width.
     */
    public static int touche(final GuiGraphics g, final Font font, final int x, final int y, final String label, final boolean lit)
    {
        final int width = Math.max(13, font.width(label) + 6);
        final int height = 13;
        g.fill(x + 1, y, x + width - 1, y + height, OUTLINE);
        g.fill(x, y + 1, x + width, y + height - 1, OUTLINE);
        final int face = lit ? GOLD : 0xFFE2DED4;
        final int lip = lit ? GOLD_DARK : 0xFF8C887E;
        g.fill(x + 1, y + 1, x + width - 1, y + height - 3, face);
        g.fill(x + 1, y + height - 3, x + width - 1, y + height - 1, lip);
        g.fill(x + 1, y + 1, x + width - 1, y + 2, lit ? 0xFFFFF0B8 : SHINE);
        g.drawString(font, label, x + (width - font.width(label) + 1) / 2, y + 3, 0xFF2A2A2A, false);
        return width;
    }

    public static int largeurTouche(final Font font, final String label)
    {
        return Math.max(13, font.width(label) + 6);
    }

    /**
     * A tick, 7 by 6, drawn at {@code scale} (0..1) around its centre: it « lands » when the scale goes from 1.6 to 1.
     */
    public static void coche(final GuiGraphics g, final float cx, final float cy, final float scale, final int color)
    {
        g.pose().pushPose();
        g.pose().translate(cx, cy, 0);
        g.pose().scale(scale, scale, 1);
        g.pose().translate(-3.5f, -3f, 0);
        g.fill(0, 3, 1, 4, color);
        g.fill(1, 4, 2, 5, color);
        g.fill(2, 5, 3, 6, color);
        g.fill(3, 4, 4, 5, color);
        g.fill(4, 3, 5, 4, color);
        g.fill(5, 2, 6, 3, color);
        g.fill(6, 1, 7, 2, color);
        g.fill(1, 3, 2, 4, color);
        g.fill(2, 4, 3, 5, color);
        g.fill(3, 3, 4, 4, color);
        g.fill(4, 2, 5, 3, color);
        g.fill(5, 1, 6, 2, color);
        g.fill(6, 0, 7, 1, color);
        g.pose().popPose();
    }

    /**
     * The gold frame around a target, 2 px, breathing over 1.2 s; {@code alpha} 0..1 fades it in.
     */
    public static void cadre(final GuiGraphics g, final int x0, final int y0, final int x1, final int y1, final long now, final float alpha)
    {
        final float pulse = 0.55f + 0.45f * Mth.sin((float) (now % 1200) / 1200f * Mth.TWO_PI);
        final int a = Mth.clamp((int) (pulse * alpha * 255), 0, 255);
        final int color = a << 24 | GOLD & 0xFFFFFF;
        final int dark = Mth.clamp((int) (alpha * 160), 0, 255) << 24 | GOLD_EDGE & 0xFFFFFF;
        // A dark rim outside the gold, so it reads on parchment as on the sky
        g.fill(x0 - 1, y0 - 1, x1 + 1, y0, dark);
        g.fill(x0 - 1, y1, x1 + 1, y1 + 1, dark);
        g.fill(x0 - 1, y0, x0, y1, dark);
        g.fill(x1, y0, x1 + 1, y1, dark);
        g.fill(x0, y0, x1, y0 + 2, color);
        g.fill(x0, y1 - 2, x1, y1, color);
        g.fill(x0, y0 + 2, x0 + 2, y1 - 2, color);
        g.fill(x1 - 2, y0 + 2, x1, y1 - 2, color);
    }

    /**
     * A big arrow drawn with fills, centred on (cx, cy), pointing at {@code angle} (radians, 0 = right, y down).
     */
    public static void fleche(final GuiGraphics g, final float cx, final float cy, final int size, final float angle, final int fill, final int edge)
    {
        g.pose().pushPose();
        g.pose().translate(cx, cy, 0);
        g.pose().mulPose(Axis.ZP.rotation(angle));
        forme(g, size + 2, edge);
        forme(g, size, fill);
        g.pose().popPose();
    }

    private static void forme(final GuiGraphics g, final int size, final int color)
    {
        final int half = size / 2;
        final int shaft = Math.max(2, size / 6);
        g.fill(-half, -shaft, 0, shaft, color);
        for (int x = 0; x < half; x++)
        {
            final int h = half - x;
            g.fill(x, -h, x + 1, h, color);
        }
    }

    /**
     * The parchment plate of the tutorial's bubbles and card.
     */
    public static void parchemin(final GuiGraphics g, final int x0, final int y0, final int x1, final int y1, final boolean alerte)
    {
        // A soft shadow under it, so it lifts off the screen below
        g.fill(x0 + 2, y1, x1 + 1, y1 + 2, 0x40000000);
        g.fill(x1, y0 + 2, x1 + 2, y1, 0x40000000);
        InterregneHud.roundedPlate(g, x0, y0, x1, y1, alerte ? Palette.RED_SOFT : Palette.PAPER, alerte ? Palette.RED : Palette.EDGE,
          alerte ? 0xFFF7E0D8 : Palette.PAPER_LIGHT);
    }

    /**
     * A colour between two, {@code t} 0..1, alpha included.
     */
    public static int mix(final int from, final int to, final float t)
    {
        final float k = Mth.clamp(t, 0, 1);
        int out = 0;
        for (int shift = 0; shift <= 24; shift += 8)
        {
            final int a = from >>> shift & 0xFF;
            final int b = to >>> shift & 0xFF;
            out |= Math.round(a + (b - a) * k) << shift;
        }
        return out;
    }

    /**
     * A colour with this alpha (0..1) times its own.
     */
    public static int alpha(final int color, final float alpha)
    {
        final int a = Mth.clamp(Math.round((color >>> 24) * alpha), 0, 255);
        return a << 24 | color & 0xFFFFFF;
    }

    /**
     * An ease-out curve, 0..1 to 0..1.
     */
    public static float doux(final float t)
    {
        final float k = Mth.clamp(t, 0, 1);
        return 1 - (1 - k) * (1 - k) * (1 - k);
    }

    /**
     * French punctuation kept on its word's line: a no-break space before « : ? ! ; » and after «, so a line never starts
     * with a lone « ? ».
     */
    public static String insecables(final String text)
    {
        return text.replaceAll(" ([:?!;»])", " $1").replace("« ", "« ");
    }
}
