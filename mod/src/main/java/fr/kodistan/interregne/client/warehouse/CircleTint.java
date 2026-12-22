package fr.kodistan.interregne.client.warehouse;

import java.util.HashMap;
import java.util.Map;

/**
 * A city's color as light: worked out once per color, the circles then only pick from it. The hue is the city's; how
 * strong and how bright it is are brought within what shows on a blue sky and in the night, since the cities' colors
 * run from maroon to cream.
 *
 * @param pale  the strokes
 * @param vivid the light around them
 * @param deep  the same by day, when pale light melts into the sky
 * @param shade the dark disc under the strokes by day
 */
record CircleTint(int pale, int vivid, int deep, int shade)
{
    /** The network's own violet, until the city's color is known. */
    static final CircleTint UNKNOWN = new CircleTint(0xF0E2FF, 0x7030FF, 0x551AFF, 0x3A0C8C);

    private static final Map<Integer, CircleTint> KNOWN = new HashMap<>();

    static CircleTint of(final Integer rgb)
    {
        return rgb == null ? UNKNOWN : KNOWN.computeIfAbsent(rgb, CircleTint::from);
    }

    private static CircleTint from(final int rgb)
    {
        final float r = (rgb >> 16 & 0xFF) / 255f;
        final float g = (rgb >> 8 & 0xFF) / 255f;
        final float b = (rgb & 0xFF) / 255f;
        final float value = Math.max(r, Math.max(g, b));
        final float saturation = value <= 0 ? 0 : (value - Math.min(r, Math.min(g, b))) / value;
        // Grey stays silver; a pastel gets enough color to be told from white
        final float strong = saturation < 0.05f ? saturation : 0.48f + 0.47f * saturation;
        final float bright = 0.62f + 0.38f * value;
        final int vivid = shift(r, g, b, value, saturation, strong, bright);
        return new CircleTint(mix(vivid, 0xFFFFFF, 0.5f), vivid, shift(r, g, b, value, saturation, Math.min(1, strong * 1.15f), bright * (0.88f - 0.42f * likeTheSky(r, g, b))),
          shift(r, g, b, value, saturation, Math.min(1, strong * 1.2f), bright * 0.34f));
    }

    /** 0 to 1: how close to the sky's a hue is. Seen from its side against it, such a circle has to be darker, not brighter. */
    private static float likeTheSky(final float r, final float g, final float b)
    {
        final float most = Math.max(r, Math.max(g, b));
        final float spread = most - Math.min(r, Math.min(g, b));
        if (spread < 0.05f * most || r == most)
        {
            return 0;
        }
        final float hue = b == most ? 240 + 60 * (r - g) / spread : 120 + 60 * (b - r) / spread;
        return CircleMotion.smooth((75 - Math.abs(hue - 205)) / 50);
    }

    /** The same hue with another saturation and value. */
    private static int shift(final float r, final float g, final float b, final float value, final float saturation, final float newSaturation, final float newValue)
    {
        return channel(r, value, saturation, newSaturation, newValue) << 16 | channel(g, value, saturation, newSaturation, newValue) << 8
                 | channel(b, value, saturation, newSaturation, newValue);
    }

    private static int channel(final float c, final float value, final float saturation, final float newSaturation, final float newValue)
    {
        // How far below the strongest channel this one is, 0 to 1: that is the hue
        final float below = saturation <= 0 ? 0 : (value - c) / (value * saturation);
        return Math.round(255 * newValue * (1 - newSaturation * below));
    }

    static int mix(final int from, final int to, final float share)
    {
        int mixed = 0;
        for (int shift = 16; shift >= 0; shift -= 8)
        {
            final int a = from >> shift & 0xFF;
            mixed |= Math.round(a + ((to >> shift & 0xFF) - a) * share) << shift;
        }
        return mixed;
    }
}
