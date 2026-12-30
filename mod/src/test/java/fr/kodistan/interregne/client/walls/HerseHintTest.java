package fr.kodistan.interregne.client.walls;

import org.junit.jupiter.api.Test;

import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

class HerseHintTest
{
    private static final int LARGE = 107;
    private static final int HAUT = 24;

    /** 1280x720 at scales 2 and 3: the crosshair, the tutorial's gesture, the spell of the sword in hand (its mod's own settings), the hotbar. */
    @Test
    void itCoversNothingAtScales2And3()
    {
        for (final int[] ecran : new int[][] {{640, 360}, {427, 240}})
        {
            final int cx = ecran[0] / 2;
            final int cy = ecran[1] / 2;
            final int[] geste = {cx - 64, cy + 14, cx + 64, cy + 36};
            final int y = HerseHint.place(cx - LARGE / 2, LARGE, ecran[1], List.of(geste, new int[] {cx - 91, ecran[1] - 50, cx + 91, ecran[1]}));
            for (final int[] zone : new int[][] {geste, {cx - 8, cy - 8, cx + 8, cy + 8}, {cx - 11, ecran[1] - 107, cx + 11, ecran[1] - 73}, {cx - 91, ecran[1] - 50, cx + 91, ecran[1]}})
            {
                assertTrue(y >= zone[3] || y + HAUT <= zone[1], ecran[1] + " : la bulle en " + y + " couvre " + zone[1] + "-" + zone[3]);
            }
        }
    }

    @Test
    void aBannerInItsPlaceSendsItUnderTheCrosshair()
    {
        assertEquals(134, HerseHint.place(160, LARGE, 240, List.of(new int[] {100, 60, 300, 100})));
    }
}
