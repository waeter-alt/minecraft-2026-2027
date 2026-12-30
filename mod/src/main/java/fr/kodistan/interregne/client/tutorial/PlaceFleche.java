package fr.kodistan.interregne.client.tutorial;

import net.minecraft.util.Mth;
import org.jetbrains.annotations.Nullable;

import java.util.List;

/**
 * Where the tutorial's arrow and its label go on the screen so that they cover nothing (G9). Every box is
 * {@code {left, top, right, bottom}}. Trying one obstacle after the other sent the arrow back onto the one before (the G tab,
 * between a banner and the card): here a place is free of all of them or it is not taken. Pure: {@code PlaceFlecheTest}.
 */
final class PlaceFleche
{
    static final int FLECHE = 22;
    static final int MARGE = 22;
    private static final int PAS = 6;
    /** A label farther than this from its arrow says nothing any more. */
    private static final int LOIN = 100;

    private PlaceFleche()
    {
    }

    /**
     * The arrow's centre nearest to (cx, cy) where it and its label are free, on the same side of the screen as asked: an
     * arrow to the left never ends up on the right half. The place asked for when there is none.
     */
    static float[] fleche(final float cx, final float cy, final double cos, final double sin, final int dw, final int width, final int height,
      final List<int[]> obstacles)
    {
        float[] mieux = null;
        double court = Double.MAX_VALUE;
        if (libre(boite(cx, cy), obstacles) && libre(texte(cx, cy, cos, sin, dw, width, height), obstacles))
        {
            return new float[] {cx, cy};
        }
        for (float x = MARGE; x <= width - MARGE; x += PAS)
        {
            if (Math.abs(cos) > 0.3 && (x - width / 2f) * cos < 0)
            {
                continue;
            }
            for (float y = MARGE; y <= height - MARGE; y += PAS)
            {
                final double d = Math.hypot(x - cx, y - cy);
                if (d < court && libre(boite(x, y), obstacles) && libre(texte(x, y, cos, sin, dw, width, height), obstacles))
                {
                    court = d;
                    mieux = new float[] {x, y};
                }
            }
        }
        return mieux == null ? new float[] {cx, cy} : mieux;
    }

    /**
     * A small arrow for a goal the screen hides at (px, py): the free place nearest to it, pointing at
     * it. {x, y, angle}, or null when there is none close enough.
     */
    @Nullable
    static double[] vers(final double px, final double py, final int dw, final int width, final int height, final List<int[]> obstacles)
    {
        double[] mieux = null;
        double court = 2 * LOIN;
        for (int x = MARGE; x <= width - MARGE; x += PAS)
        {
            for (int y = MARGE; y <= height - MARGE; y += PAS)
            {
                final double d = Math.hypot(x - px, y - py);
                if (d >= court || d < FLECHE / 2.0)
                {
                    continue;
                }
                final double angle = Math.atan2(py - y, px - x);
                final int[] fleche = boite(x, y);
                final int[] texte = texte(x, y, Math.cos(angle), Math.sin(angle), dw, width, height);
                if (libre(fleche, obstacles) && libre(texte, obstacles) && !barre(x, y, texte))
                {
                    court = d;
                    mieux = new double[] {x, y, angle};
                }
            }
        }
        return mieux;
    }

    /** The label of an arrow seen in the world, its tip at (px, py): under it, else the nearest free place, else none. */
    @Nullable
    static int[] sous(final double px, final double py, final int dw, final int width, final int height, final List<int[]> obstacles)
    {
        final int x0 = Mth.clamp((int) Math.round(px) - dw / 2, 2, Math.max(2, width - dw - 2));
        final int y0 = Mth.clamp((int) Math.round(py) + 8, 2, height - 10);
        int[] mieux = null;
        double court = LOIN;
        for (int dx = -LOIN; dx <= LOIN; dx += PAS)
        {
            for (int dy = -LOIN; dy <= LOIN; dy += PAS)
            {
                final int x = x0 + dx;
                final int y = y0 + dy;
                final double d = Math.hypot(dx, dy);
                if (d < court && x >= 2 && x + dw + 2 <= width && y >= 2 && y + 10 <= height && libre(new int[] {x - 2, y - 2, x + dw + 2, y + 9}, obstacles))
                {
                    court = d;
                    mieux = new int[] {x - 2, y - 2, x + dw + 2, y + 9};
                }
            }
        }
        return mieux;
    }

    /**
     * Whether this box hides an arrow seen in the world, tip at (px, py) and {@code haut} tall above it: its tip, or a part of
     * its body that shows (verif3, 046).
     *
     * @param deja it did at the last frame: a step of the walk does not make it flicker
     */
    static boolean couverte(final double px, final double py, final double haut, final int[] box, final boolean deja)
    {
        // Its head is 0.6 of its height wide: its side cut by the card's edge hides it too (cv9, 054)
        final double demi = Math.max(4, haut * (deja ? 0.45 : 0.25));
        return px > box[0] - demi && px < box[2] + demi
                 && (py > box[1] - 4 && py < box[3] + 4 || Math.min(py, box[3]) - Math.max(py - haut, box[1]) > haut * (deja ? 0.05 : 0.15));
    }

    /** An edge arrow's label, on the side it comes from. */
    static int[] texte(final float cx, final float cy, final double cos, final double sin, final int dw, final int width, final int height)
    {
        final double arrowHalf = FLECHE / 2.0 + 2;
        final double clearX = arrowHalf + dw / 2.0 + 4;
        final double clearY = arrowHalf + 8.5;
        final double k = Math.min(Math.abs(cos) < 1e-4 ? Double.MAX_VALUE : clearX / Math.abs(cos), Math.abs(sin) < 1e-4 ? Double.MAX_VALUE : clearY / Math.abs(sin));
        final int lx = Mth.clamp((int) Math.round(cx - cos * k) - dw / 2, 2, width - dw - 2);
        final int ly = Mth.clamp((int) Math.round(cy - sin * k) - 4, 2, height - 10);
        return new int[] {lx - 2, ly - 2, lx + dw + 2, ly + 9};
    }

    /** Whether the label, pushed back inside the screen, covers its own arrow. */
    static boolean barre(final double cx, final double cy, final int[] texte)
    {
        final double r = FLECHE / 2.0;
        return texte[0] < cx + r && texte[2] > cx - r && texte[1] < cy + r && texte[3] > cy - r;
    }

    static int[] boite(final float cx, final float cy)
    {
        final int r = FLECHE / 2 + 4;
        return new int[] {Math.round(cx) - r, Math.round(cy) - r, Math.round(cx) + r, Math.round(cy) + r};
    }

    static boolean libre(final int[] a, final List<int[]> obstacles)
    {
        for (final int[] each : obstacles)
        {
            if (touche(a, each))
            {
                return false;
            }
        }
        return true;
    }

    static boolean touche(final int[] a, final int[] box)
    {
        return a[0] < box[2] + 4 && box[0] - 4 < a[2] && a[1] < box[3] + 4 && box[1] - 4 < a[3];
    }
}
