package fr.kodistan.interregne.client.arena;

import org.junit.jupiter.api.Test;

import java.util.Arrays;
import java.util.Map;
import java.util.function.IntToDoubleFunction;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

class ZoneStyleTest
{
    @Test
    void theStateFollowsWaitingThenContestedThenWhoHolds()
    {
        assertEquals(ZoneStyle.State.WAITING, ZoneStyle.state(true, true, true, true));
        assertEquals(ZoneStyle.State.CONTESTED, ZoneStyle.state(false, true, true, true));
        assertEquals(ZoneStyle.State.FREE, ZoneStyle.state(false, false, false, false));
        assertEquals(ZoneStyle.State.MINE, ZoneStyle.state(false, false, true, true));
        assertEquals(ZoneStyle.State.ENEMY, ZoneStyle.state(false, false, true, false));
    }

    @Test
    void eachStateHasItsOwnColour()
    {
        assertEquals(ZoneStyle.State.values().length, Arrays.stream(ZoneStyle.State.values()).mapToInt(ZoneStyle.State::rgb).distinct().count());
        final int mine = ZoneStyle.State.MINE.rgb();
        final int enemy = ZoneStyle.State.ENEMY.rgb();
        assertTrue((mine >> 8 & 0xFF) > (mine >> 16 & 0xFF), "mine is green");
        assertTrue((enemy >> 16 & 0xFF) > (enemy >> 8 & 0xFF) + 150, "enemy is red");
    }

    @Test
    void onlyAContestedZoneBlinks()
    {
        final long off = ZoneStyle.BLINK_MILLIS;
        assertTrue(ZoneStyle.alpha(ZoneStyle.State.CONTESTED, off) < ZoneStyle.alpha(ZoneStyle.State.CONTESTED, 0) / 2);
        assertEquals(1F, ZoneStyle.alpha(ZoneStyle.State.CONTESTED, 2 * off));
        for (final ZoneStyle.State state : new ZoneStyle.State[] {ZoneStyle.State.FREE, ZoneStyle.State.MINE, ZoneStyle.State.ENEMY})
        {
            assertEquals(1F, ZoneStyle.alpha(state, 0));
            assertEquals(1F, ZoneStyle.alpha(state, off));
        }
        assertTrue(ZoneStyle.alpha(ZoneStyle.State.WAITING, 0) < 1F);
    }

    @Test
    void theProgressFillsTheRing()
    {
        assertEquals(0, ZoneStyle.filled(0F, 72));
        assertEquals(1, ZoneStyle.filled(0.001F, 72));
        assertEquals(36, ZoneStyle.filled(0.5F, 72));
        assertEquals(72, ZoneStyle.filled(1F, 72));
        assertEquals(72, ZoneStyle.filled(2F, 72));
    }

    @Test
    void theShownProgressFollowsSmoothlyAndDropsAtOnce()
    {
        assertEquals(0.23F, ZoneStyle.towards(0.2F, 0.4F, 0.1F), 1.0E-4F);
        assertEquals(0.4F, ZoneStyle.towards(0.39F, 0.4F, 0.1F));
        assertEquals(0F, ZoneStyle.towards(0.8F, 0F, 0.01F));
        assertEquals(0.9F, ZoneStyle.towards(0.1F, 0.9F, 0.01F), "a hill just walked up to is shown as it is");
    }

    @Test
    void theColoursTakeAnOpacityAndTurnTowardsWhite()
    {
        assertEquals(0x80FF2414, ZoneStyle.argb(0xFF2414, 0.502F));
        assertEquals(0xFF000000, ZoneStyle.argb(0, 3F));
        assertEquals(0xFFFFFF, ZoneStyle.whiten(0x204060, 1F));
        assertEquals(0x204060, ZoneStyle.whiten(0x204060, 0F));
    }

    @Test
    void insideIsTheCylinderTheServerCounts()
    {
        assertTrue(ZoneStyle.inside(3.9, 66, 0, 0, 65, 0, 4, 4));
        assertTrue(ZoneStyle.inside(0, 64, 0, 0, 65, 0, 4, 4));
        assertFalse(ZoneStyle.inside(3, 66, 3, 0, 65, 0, 4, 4));
        assertFalse(ZoneStyle.inside(0, 75, 0, 0, 65, 0, 4, 4));
        assertFalse(ZoneStyle.inside(0, 60, 0, 0, 65, 0, 4, 4));
    }

    @Test
    void theFloorFollowsTheRelief()
    {
        // Feet at 10: the floor is the block under
        assertEquals(10, ZoneStyle.floor(tops(Map.of(9, 1.0)), 10, 2, 4));
        // A slab, then a two-high step
        assertEquals(10.5, ZoneStyle.floor(tops(Map.of(9, 1.0, 10, 0.5)), 10, 2, 4));
        assertEquals(12, ZoneStyle.floor(tops(Map.of(9, 1.0, 10, 1.0, 11, 1.0)), 10, 2, 4));
        // Not climbed past the limit, a pit followed down, a hole left out, a roof over the zone ignored
        assertEquals(13, ZoneStyle.floor(tops(Map.of(10, 1.0, 11, 1.0, 12, 1.0, 13, 1.0)), 10, 2, 4));
        assertEquals(7, ZoneStyle.floor(tops(Map.of(6, 1.0)), 10, 2, 4));
        assertTrue(Double.isNaN(ZoneStyle.floor(tops(Map.of(2, 1.0)), 10, 2, 4)));
        assertEquals(10, ZoneStyle.floor(tops(Map.of(9, 1.0, 14, 1.0)), 10, 2, 4));
    }

    private static IntToDoubleFunction tops(final Map<Integer, Double> blocks)
    {
        return y -> blocks.getOrDefault(y, 0.0);
    }
}
