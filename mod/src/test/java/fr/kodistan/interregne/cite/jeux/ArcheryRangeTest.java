package fr.kodistan.interregne.cite.jeux;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * The targets of the closed range (cite-retouches-1): their state is a pure function of the clock, the seed and the last hit;
 * no two targets ever overlap; a hit target lies down 1.5 s, then goes back to its own rhythm; everything stays in the lane
 * the building leaves free.
 */
class ArcheryRangeTest
{
    private static final long[] SEEDS = {0L, 1L, -7L, 42L, 123456789L, Long.MIN_VALUE + 3};

    @Test
    void theStateIsTheSameForTheSameClockSeedAndHit()
    {
        for (final long seed : SEEDS)
        {
            for (int i = 0; i < ArcheryRange.count(); i++)
            {
                for (long clock = 0; clock < ArcheryGame.DURATION; clock += 7)
                {
                    assertEquals(ArcheryRange.state(i, clock, seed, Long.MIN_VALUE), ArcheryRange.state(i, clock, seed, Long.MIN_VALUE));
                    assertEquals(ArcheryRange.state(i, clock, seed, 300), ArcheryRange.state(i, clock, seed, 300));
                }
            }
        }
        // Two seeds give two different games
        boolean differ = false;
        for (long clock = 0; clock < 200 && !differ; clock++)
        {
            differ = !ArcheryRange.state(2, clock, 1L, Long.MIN_VALUE).equals(ArcheryRange.state(2, clock, 2L, Long.MIN_VALUE));
        }
        assertTrue(differ, "the seed changes nothing");
    }

    @Test
    void noTwoTargetsEverOverlap()
    {
        final int n = ArcheryRange.count();
        for (int a = 0; a < n; a++)
        {
            for (int b = a + 1; b < n; b++)
            {
                final ArcheryRange.Target ta = ArcheryRange.TARGETS[a];
                final ArcheryRange.Target tb = ArcheryRange.TARGETS[b];
                if (ta.slides() || tb.slides())
                {
                    assertNotEquals(ta.depth(), tb.depth(), "targets " + a + " and " + b + " can cross on the same plane");
                    continue;
                }
                if (ta.depth() != tb.depth())
                {
                    continue;
                }
                for (final long seed : SEEDS)
                {
                    for (long clock = 0; clock <= ArcheryGame.DURATION; clock++)
                    {
                        final double gap = Math.abs(ArcheryRange.state(a, clock, seed, Long.MIN_VALUE).across() - ArcheryRange.state(b, clock, seed, Long.MIN_VALUE).across());
                        assertTrue(gap > ta.radius() + tb.radius(), "targets " + a + " and " + b + " touch at " + clock);
                    }
                }
            }
        }
    }

    @Test
    void theTargetsStayInTheLaneAndNeverJump()
    {
        for (final long seed : SEEDS)
        {
            for (int i = 0; i < ArcheryRange.count(); i++)
            {
                final ArcheryRange.Target t = ArcheryRange.TARGETS[i];
                assertTrue(t.depth() <= StandDeTir.MAX_DEPTH, "target " + i + " beyond the lane");
                double previous = ArcheryRange.state(i, 0, seed, Long.MIN_VALUE).across();
                for (long clock = 1; clock <= ArcheryGame.DURATION; clock++)
                {
                    final double a = ArcheryRange.state(i, clock, seed, Long.MIN_VALUE).across();
                    assertTrue(Math.abs(a) + t.radius() <= StandDeTir.LANE_HALF - 0.5 + 1e-9, "target " + i + " leaves the lane at " + clock + ": " + a);
                    assertTrue(Math.abs(a - previous) <= t.speed() + 1e-9, "target " + i + " jumps at " + clock);
                    previous = a;
                }
            }
        }
    }

    @Test
    void theTargetsDoWhatTheirKindSays()
    {
        for (final long seed : SEEDS)
        {
            for (int i = 0; i < ArcheryRange.count(); i++)
            {
                final ArcheryRange.Target t = ArcheryRange.TARGETS[i];
                int down = 0;
                for (long clock = 0; clock < ArcheryGame.DURATION; clock++)
                {
                    if (!ArcheryRange.state(i, clock, seed, Long.MIN_VALUE).up())
                    {
                        down++;
                    }
                }
                switch (t.kind())
                {
                    // Down 1 to 2 s in every 3 to 5 s: between a fifth and two thirds of the game
                    case BASCULE -> assertTrue(down >= ArcheryGame.DURATION / 5 && down <= ArcheryGame.DURATION * 2 / 3, "red " + i + " down " + down);
                    case GLISSE -> assertEquals(0, down, "a blue target fell on its own");
                    // One second in three
                    case GLISSE_BASCULE -> assertEquals(ArcheryGame.DURATION / 3, down, 20, "gold down " + down);
                }
            }
            // The two red targets are never in step
            boolean apart = false;
            for (long clock = 0; clock < ArcheryGame.DURATION && !apart; clock++)
            {
                apart = ArcheryRange.state(0, clock, seed, Long.MIN_VALUE).up() != ArcheryRange.state(1, clock, seed, Long.MIN_VALUE).up();
            }
            assertTrue(apart, "the red targets fall together");
        }
        assertEquals(5, ArcheryRange.TargetKind.BASCULE.value());
        assertEquals(7, ArcheryRange.TargetKind.GLISSE.value());
        assertEquals(10, ArcheryRange.TargetKind.GLISSE_BASCULE.value());
    }

    @Test
    void aHitTargetLiesDownThenGoesBackToItsRhythm()
    {
        for (final long seed : SEEDS)
        {
            for (int i = 0; i < ArcheryRange.count(); i++)
            {
                // A moment it stands on its own
                long hit = 100;
                while (!ArcheryRange.state(i, hit, seed, Long.MIN_VALUE).up())
                {
                    hit++;
                }
                for (long clock = hit; clock < hit + ArcheryRange.KNOCKED; clock++)
                {
                    assertFalse(ArcheryRange.state(i, clock, seed, hit).up(), "target " + i + " stands " + (clock - hit) + " ticks after a hit");
                    assertTrue(ArcheryRange.state(i, clock, seed, hit).tilt() > 0);
                }
                for (long clock = hit + ArcheryRange.KNOCKED; clock < hit + 200; clock++)
                {
                    assertEquals(ArcheryRange.state(i, clock, seed, Long.MIN_VALUE), ArcheryRange.state(i, clock, seed, hit), "target " + i + " forgot its rhythm");
                }
                // Before the hit, nothing changes
                assertEquals(ArcheryRange.state(i, hit - 1, seed, Long.MIN_VALUE), ArcheryRange.state(i, hit - 1, seed, hit));
                // The fall is eased, the lying target fully down
                assertTrue(ArcheryRange.state(i, hit, seed, hit).tilt() < 1);
                assertEquals(1.0, ArcheryRange.state(i, hit + ArcheryRange.FALL + 1, seed, hit).tilt(), 1e-9);
            }
        }
    }

    @Test
    void thePlanesAreTheTargetsDepthsNearestFirst()
    {
        for (int k = 1; k < ArcheryRange.PLANES.length; k++)
        {
            assertTrue(ArcheryRange.PLANES[k] > ArcheryRange.PLANES[k - 1]);
        }
        for (final ArcheryRange.Target t : ArcheryRange.TARGETS)
        {
            boolean found = false;
            for (final int plane : ArcheryRange.PLANES)
            {
                found |= plane == t.depth();
            }
            assertTrue(found, "no plane at " + t.depth());
        }
        assertEquals(ArcheryRange.LAST_PLANE, ArcheryRange.PLANES[ArcheryRange.PLANES.length - 1]);
    }
}
