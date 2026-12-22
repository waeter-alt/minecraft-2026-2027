package fr.kodistan.interregne.client.warehouse;

import fr.kodistan.interregne.colony.ColonyColors;
import org.junit.jupiter.api.Test;

import java.awt.Color;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertTrue;

class CircleTintTest
{
    @Test
    void everyCityColorKeepsItsHueAndShows()
    {
        for (final int rgb : ColonyColors.PALETTE)
        {
            final CircleTint tint = CircleTint.of(rgb);
            final String name = String.format("%06X", rgb);
            final float[] city = hsb(rgb);
            final float[] vivid = hsb(tint.vivid());
            if (city[1] > 0.05f)
            {
                final float gap = Math.abs(city[0] - vivid[0]);
                assertEquals(0, Math.min(gap, 1 - gap), 0.01, name + " changes hue");
                assertTrue(vivid[1] >= 0.4f, name + " is washed out");
            }
            assertTrue(vivid[2] >= 0.8f, name + " is too dark for the night");
            // By day the strokes are read against the dark disc under them
            assertTrue(light(tint.pale()) - light(tint.shade()) > 0.4, name + " does not show by day");
        }
    }

    @Test
    void violetUntilTheCityIsKnown()
    {
        assertSame(CircleTint.UNKNOWN, CircleTint.of(null));
    }

    private static float[] hsb(final int rgb)
    {
        return Color.RGBtoHSB(rgb >> 16 & 0xFF, rgb >> 8 & 0xFF, rgb & 0xFF, null);
    }

    private static double light(final int rgb)
    {
        return (0.2126 * (rgb >> 16 & 0xFF) + 0.7152 * (rgb >> 8 & 0xFF) + 0.0722 * (rgb & 0xFF)) / 255;
    }
}
