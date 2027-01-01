package fr.kodistan.interregne.client.arena;

import fr.kodistan.interregne.network.ArenaEventPayload;
import org.junit.jupiter.api.Test;

import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * The PvP HUD's layout (spec 6.1) and what the announcer says: kill feed under the vanilla effect rows, lines that
 * expire, multi-kill over streak.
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
    void theFeedGoesUnderTheStripRatherThanAgainstIt()
    {
        assertEquals(6, ArenaHudLayer.Layout.besideStrip(6, 300, 0, 0), "no strip there");
        assertEquals(6, ArenaHudLayer.Layout.besideStrip(6, 300, 292, 50), "clear of it");
        assertEquals(53, ArenaHudLayer.Layout.besideStrip(6, 299, 292, 50), "too close");
        assertEquals(53, ArenaHudLayer.Layout.besideStrip(6, 200, 292, 50), "over it");
        assertEquals(60, ArenaHudLayer.Layout.besideStrip(60, 200, 292, 50), "already lower, under the effects");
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
        assertEquals(3, lines.size(), "three lines at most");
        assertEquals(7, lines.get(0)[0], "newest on top");
        assertEquals(5, lines.get(2)[0]);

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

    private static ArenaEventPayload kill(final int multiKill, final int streak)
    {
        return new ArenaEventPayload(ArenaEventPayload.Kind.KILL, A, "a", 1, B, "b", 2, streak, multiKill, false, true);
    }
}
