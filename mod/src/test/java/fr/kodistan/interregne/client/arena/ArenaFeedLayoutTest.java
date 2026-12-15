package fr.kodistan.interregne.client.arena;

import fr.kodistan.interregne.network.ArenaEventPayload;
import org.junit.jupiter.api.Test;

import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * The PvP HUD's layout (spec 6.1) and the announcer's line: kill feed under the vanilla effect rows, lines that expire,
 * announcements in order, multi-kill over streak.
 */
class ArenaFeedLayoutTest
{
    private static final UUID A = UUID.randomUUID();
    private static final UUID B = UUID.randomUUID();

    @Test
    void theFeedStartsUnderTheOccupiedEffectRows()
    {
        final int margin = 6;
        assertEquals(margin, ArenaHudLayer.Layout.feedTop(false, false, false, margin), "no effect: at the margin");
        // One row of beneficial icons, 24 high from y = 1
        assertEquals(1 + 24 + 3, ArenaHudLayer.Layout.feedTop(true, false, false, margin));
        // The harmful row is one row lower, even without a beneficial effect
        assertEquals(1 + 26 + 24 + 3, ArenaHudLayer.Layout.feedTop(true, true, false, margin));
        assertEquals(1 + 26 + 24 + 3, ArenaHudLayer.Layout.feedTop(false, true, false, margin));
        // Demo mode pushes the icons 15 lower
        assertEquals(1 + 15 + 24 + 3, ArenaHudLayer.Layout.feedTop(true, false, true, margin));
    }

    @Test
    void feedLinesExpireAfterSixSecondsAndTheNewestComesFirst()
    {
        final List<long[]> events = new ArrayList<>();
        for (int i = 0; i < 8; i++)
        {
            events.add(new long[] {i, 1000L * i});
        }
        final long now = 7500;
        final List<long[]> lines = ArenaHudLayer.Layout.feed(events, e -> e[1], e -> true, now);
        assertEquals(5, lines.size(), "five lines at most");
        assertEquals(7, lines.get(0)[0], "newest on top");
        assertEquals(3, lines.get(4)[0]);

        final List<long[]> later = ArenaHudLayer.Layout.feed(events, e -> e[1], e -> true, 12_500);
        // Received at 7 000: 5.5 s old, still there; at 6 000: 6.5 s old, gone
        assertEquals(1, later.size());
        assertEquals(7, later.get(0)[0]);
        assertTrue(ArenaHudLayer.Layout.feed(events, e -> e[1], e -> true, 13_000).isEmpty(), "exactly 6 s: gone");
    }

    @Test
    void onlyKillsGoToTheFeed()
    {
        final List<long[]> events = List.of(new long[] {0, 0}, new long[] {1, 0}, new long[] {2, 0});
        final List<long[]> lines = ArenaHudLayer.Layout.feed(events, e -> e[1], e -> e[0] != 1, 100);
        assertEquals(2, lines.size());
        assertEquals(2, lines.get(0)[0]);
        assertEquals(0, lines.get(1)[0]);
    }

    @Test
    void bigTextsZoomInFadeOutAndFitTheScreen()
    {
        assertEquals(1.6F, ArenaHudLayer.Layout.zoom(0, 250), 1e-4);
        assertEquals(1F, ArenaHudLayer.Layout.zoom(250, 250), 1e-4);
        assertEquals(1F, ArenaHudLayer.Layout.alpha(1000, 2750, 500), 1e-4);
        assertEquals(0.5F, ArenaHudLayer.Layout.alpha(2500, 2750, 500), 1e-4);
        assertEquals(0F, ArenaHudLayer.Layout.alpha(2750, 2750, 500), 1e-4);
        // 100 wide at scale 4 would be 400 on a 427 screen: brought down to 90 %
        assertEquals(0.9F * 427 / 100, ArenaHudLayer.Layout.fit(4F, 100, 427), 1e-4);
        assertEquals(2F, ArenaHudLayer.Layout.fit(2F, 100, 427), 1e-4);
    }

    @Test
    void announcementsComeOneAtATimeInTheirOrder()
    {
        final Announcer.Queue queue = new Announcer.Queue();
        final Announcer.Announcement first = new Announcer.Announcement("first", null, "a", null, true);
        final Announcer.Announcement second = new Announcer.Announcement("second", null, "a", null, true);
        queue.offer(first);
        queue.offer(second);
        assertNull(queue.advance(0, 1000), "the arena's name is still shown");
        assertEquals(first, queue.advance(1000, 1000));
        assertNull(queue.advance(1000 + Announcer.SHOWN_MS - 1, 0), "the first one is still on screen");
        assertEquals(first, queue.current());
        assertEquals(second, queue.advance(1000 + Announcer.SHOWN_MS, 0));
        assertNull(queue.advance(1000 + 2 * Announcer.SHOWN_MS, 0));
        assertNull(queue.current());
    }

    @Test
    void aBurstKeepsOnlyTheLastFewWaiting()
    {
        final Announcer.Queue queue = new Announcer.Queue();
        for (int i = 0; i < Announcer.MAX_WAITING + 3; i++)
        {
            queue.offer(new Announcer.Announcement("n" + i, null, "a", null, true));
        }
        assertEquals(Announcer.MAX_WAITING, queue.waiting());
        assertEquals("n3", queue.advance(0, 0).titleKey(), "the oldest ones were dropped");
    }

    @Test
    void theMultiKillWinsOverTheStreak()
    {
        final Announcer.Announcement both = Announcer.of(kill(5, 5), true);
        assertNotNull(both);
        assertEquals("interregne.arena.announce.penta", both.titleKey());
        assertEquals("interregne.arena.announce.streak.5", both.streakKey(), "the streak is written under it");
        assertEquals(AnnouncerKeys.PENTA, both.voice(), "the penta's voice: played only once its recording exists");

        final Announcer.Announcement enemy = Announcer.of(kill(2, 4), false);
        assertEquals("interregne.arena.announce.double", enemy.titleKey());
        assertEquals("doublee_ennemie", enemy.voice());

        final Announcer.Announcement streak = Announcer.of(kill(0, 3), false);
        assertEquals("interregne.arena.announce.streak.3", streak.titleKey());
        assertNull(streak.streakKey());
        assertEquals("interregne.arena.announce.streak.8", Announcer.of(kill(0, 12), true).titleKey());

        assertNull(Announcer.of(kill(0, 2), true), "a plain kill: the feed shows it, no announcement");
    }

    @Test
    void theCrowdCheersEveryKillButNotAFall()
    {
        assertEquals(Announcer.Crowd.KILL, Announcer.crowd(kill(0, 1)));
        assertEquals(Announcer.Crowd.BIG, Announcer.crowd(kill(3, 3)));
        assertEquals(Announcer.Crowd.NONE, Announcer.crowd(new ArenaEventPayload(ArenaEventPayload.Kind.KILL, ArenaEventPayload.NOBODY, "",
          -1, B, "b", -1, 0, 0, false, false)));
        assertEquals(Announcer.Crowd.KILL, Announcer.crowd(new ArenaEventPayload(ArenaEventPayload.Kind.KILL, A, "a", -1, B, "b", -1, 1, 0,
          false, false)), "a kill that paid nothing is still cheered");
        assertNull(Announcer.of(new ArenaEventPayload(ArenaEventPayload.Kind.KILL, ArenaEventPayload.NOBODY, "", -1, B, "b", -1, 0, 0,
          false, false), false));
    }

    @Test
    void anAnnouncementStaysHighAndNeverReachesTheCrosshair()
    {
        // Room enough: at its share of the height, full size
        assertEquals(new ArenaHudLayer.Layout.Slot(97, 1F), ArenaHudLayer.Layout.announce(540, 60, 33, false, 0));
        // A tall top centre stack: under it, still full size
        assertEquals(new ArenaHudLayer.Layout.Slot(123, 1F), ArenaHudLayer.Layout.announce(540, 120, 33, false, 0));
        // A short screen with a tall stack: smaller, its bottom 20 above the middle
        final ArenaHudLayer.Layout.Slot tight = ArenaHudLayer.Layout.announce(240, 70, 33, false, 0);
        assertEquals(73, tight.top());
        assertTrue(tight.top() + 33 * tight.fit() <= 240 / 2 - 20 + 0.01F);
        // A vanilla title under it: above the title
        assertTrue(ArenaHudLayer.Layout.announce(240, 0, 33, true, 0).top() + 33 <= 240 / 2 - 41);
    }

    @Test
    void anAnnouncementStaysAboveTheInfluenceGauge()
    {
        // The gauge out above the crosshair at 120: the announcement goes higher than its usual place (97)
        assertEquals(new ArenaHudLayer.Layout.Slot(84, 1F), ArenaHudLayer.Layout.announce(540, 60, 33, false, 120));
        // Little room between the stack and the gauge: smaller, still above it
        final ArenaHudLayer.Layout.Slot tight = ArenaHudLayer.Layout.announce(540, 60, 33, false, 90);
        assertEquals(63, tight.top());
        assertTrue(tight.fit() < 1F && tight.top() + 33 * tight.fit() <= 90 - 3 + 0.01F, "above the gauge: " + tight);
        // No room even at its smallest: the gauge is the one to move, the announcement is as without it
        assertEquals(ArenaHudLayer.Layout.announce(540, 60, 33, false, 0), ArenaHudLayer.Layout.announce(540, 60, 33, false, 80));
        assertEquals(83, ArenaHudLayer.Layout.announceLeast(60, 33));
        assertEquals(GimmickHudLayer.TOP + 20, ArenaHudLayer.Layout.announceLeast(0, 33));
    }

    /**
     * The gauge out for a capture, then an announcement: the gauge starts where it leaves the announcement no room and
     * moves down. Frame by frame as ArenaHudLayer and InfluenceGauge do it, at every height the top centre stack can have.
     */
    @Test
    void anAnnouncementArrivingOnACaptureEndsUpAboveTheGauge()
    {
        final int[][] sizes = {{854, 480, 2}, {1553, 1011, 2}, {1553, 1011, 3}, {1553, 1011, 4}, {1920, 1080, 4}};
        int movedDown = 0;
        for (final int[] size : sizes)
        {
            final int gui = size[2];
            final float scale = gui > 2 ? 1.95F / gui : 1F;
            final int screenHeight = (int) Math.ceil(size[1] / (double) gui);
            final int width = (int) ((int) Math.ceil(size[0] / (double) gui) / scale);
            // An announcement's title and the line under it, as ArenaHudLayer sizes them
            final float block = 8 * Math.max(2.5F, 5F / gui) + 3 + 9 * Math.max(1F, 2.25F / gui);
            for (int stack = 1; stack <= 130; stack++)
            {
                final InfluenceSpotlight.Rect out = InfluenceSpotlight.place(
                  aboveCrosshair(width, (int) (screenHeight / scale), ArenaHudLayer.Layout.aboveGauge(stack, 0, scale)), 40);
                if (out == null)
                {
                    continue;
                }
                final int before = (int) (out.top() * scale);
                // The announcement's first frame still reads the place the capture chose
                int kept = ArenaHudLayer.Layout.gaugeKept(0, before, stack, block);
                final InfluenceSpotlight.Scene scene = aboveCrosshair(width, (int) (screenHeight / scale),
                  ArenaHudLayer.Layout.aboveGauge(stack, ArenaHudLayer.Layout.announceLeast(stack, block), scale));
                final InfluenceSpotlight.Rect now = InfluenceSpotlight.collides(out, scene) ? InfluenceSpotlight.place(scene, 40) : out;
                if (now == null)
                {
                    continue;
                }
                final int after = (int) (now.top() * scale);
                if (after > before && before - ArenaHudLayer.Layout.GAP < ArenaHudLayer.Layout.announceLeast(stack, block))
                {
                    movedDown++;
                }
                // Then the frames of the new place, and the gauge gone: the announcement does not drop back
                for (final int top : new int[] {after, after, 0})
                {
                    kept = ArenaHudLayer.Layout.gaugeKept(kept, top, stack, block);
                    final ArenaHudLayer.Layout.Slot slot = ArenaHudLayer.Layout.announce(screenHeight, stack, block, false, kept);
                    assertTrue(slot.top() + block * slot.fit() <= after - ArenaHudLayer.Layout.GAP + 0.01F,
                      "over the gauge: " + slot + ", gauge at " + before + " then " + after + ", stack " + stack + ", " + size[0] + "x"
                        + size[1] + "@" + gui);
                }
            }
        }
        assertTrue(movedDown > 0, "the case of a gauge that has to move down is covered");
    }

    /** A screen with nothing but the top centre stack, the crosshair in its middle. */
    private static InfluenceSpotlight.Scene aboveCrosshair(final int width, final int height, final int stackBottom)
    {
        return new InfluenceSpotlight.Scene(width, height, height / 2, stackBottom, null, List.of(), null, null);
    }

    private static ArenaEventPayload kill(final int multiKill, final int streak)
    {
        return new ArenaEventPayload(ArenaEventPayload.Kind.KILL, A, "a", 1, B, "b", 2, streak, multiKill, false, true);
    }
}
