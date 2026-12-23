package fr.kodistan.interregne.music;

import org.junit.jupiter.api.Test;

import java.util.ArrayList;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * A mini-game's music takes over the city's theme (Duncan, 2026-12-12): the theme fades away and the game's track waits in
 * silence until it is gone, never two at once; at the end of the game the theme comes back with a fade in if the player is
 * still in the city, not if they left; walking in or out of the city during the game neither restarts nor doubles
 * anything. The playback is simulated with the same rules as {@code ClientMusic} (ZoneTracker decides, a change of owner
 * fades the current track out, a new track waits while another is audible).
 */
class MusicPriorityTest
{
    private static final String DIM = "minecraft:overworld";
    private static final CityZone CITY = CityZone.square(DIM, 0, 0, 100);
    /** The shooting stand's track, in ticks. */
    private static final int GAME_TRACK = 1252;

    /** A track as ClientMusic plays it: which source it is for, its volume, and how long it lasts. */
    private static final class Track
    {
        final MusicSource source;
        final Voice voice;
        final int length;
        int age;

        Track(final MusicSource source, final boolean waiting, final int length)
        {
            this.source = source;
            this.voice = new Voice(waiting);
            this.length = length;
        }
    }

    /** ClientMusic's rules, one tick at a time. */
    private static final class Player
    {
        final ZoneTracker tracker = new ZoneTracker();
        final List<Track> fading = new ArrayList<>();
        final List<Track> started = new ArrayList<>();
        MusicSource owner = MusicSource.SURVIVAL;
        Track current;
        boolean game;
        boolean gamePlayed;
        double z;
        float lastCityVolume = -1;

        void tick()
        {
            final MusicSource now = tracker.update(CITY, DIM, 0, z, false, true, false, game, false, false);
            if (now != owner)
            {
                if (current != null)
                {
                    current.voice.fadeOut(now == MusicSource.MINIGAME ? Voice.YIELD_TICKS : Fade.OUT_TICKS);
                    fading.add(current);
                    current = null;
                }
                owner = now;
            }
            fading.removeIf(t -> t.voice.gone());
            if (current != null)
            {
                current.voice.hold(Voice.mustWait(fading.stream().map(t -> t.voice).toList()));
                if (current.length > 0 && current.age >= current.length)
                {
                    current = null;
                }
            }
            if (current == null && owner != MusicSource.SURVIVAL && !(owner == MusicSource.MINIGAME && gamePlayed))
            {
                current = new Track(owner, Voice.mustWait(fading.stream().map(t -> t.voice).toList()), owner == MusicSource.MINIGAME ? GAME_TRACK : 0);
                started.add(current);
                if (owner == MusicSource.MINIGAME)
                {
                    gamePlayed = true;
                }
            }
            final List<Track> all = new ArrayList<>(fading);
            if (current != null)
            {
                all.add(current);
            }
            for (final Track t : all)
            {
                final float before = t.voice.volume();
                t.voice.tick();
                t.age++;
                final float after = t.voice.volume();
                if (t.age > 1)
                {
                    assertTrue(Math.abs(after - before) <= 1F / Voice.YIELD_TICKS + 1e-5F, "no jump: " + t.source + " " + before + " → " + after);
                }
            }
            assertTrue(all.stream().filter(t -> t.voice.volume() > 0F && t.age > 1).count() <= 1,
              "never two tracks heard at once: " + all.stream().map(t -> t.source + "=" + t.voice.volume()).toList());
        }

        void ticks(final int n)
        {
            for (int i = 0; i < n; i++)
            {
                tick();
            }
        }

        Track playing(final MusicSource source)
        {
            return current != null && current.source == source ? current : null;
        }
    }

    private static Player inCityWithTheTheme()
    {
        final Player p = new Player();
        p.z = 0;
        p.ticks(200);
        final Track theme = p.playing(MusicSource.CITY);
        assertNotNull(theme);
        assertEquals(1F, theme.voice.volume(), "the theme at full volume");
        return p;
    }

    @Test
    void theGameTakesOverAfterTheThemeHasFadedAway()
    {
        final Player p = inCityWithTheTheme();
        final Track theme = p.current;
        p.game = true;
        p.tick();
        final Track game = p.playing(MusicSource.MINIGAME);
        assertNotNull(game, "the game's track starts with the game, to last as long as it");
        assertTrue(game.voice.held(), "but silent while the theme fades");
        int heldTicks = 0;
        while (game.voice.held())
        {
            heldTicks++;
            p.tick();
        }
        assertTrue(theme.voice.gone(), "the theme is gone first");
        assertTrue(heldTicks <= Voice.YIELD_TICKS + 1, "the theme makes room in about a second: " + heldTicks);
        p.ticks(Fade.IN_TICKS);
        assertEquals(1F, game.voice.volume(), 1e-4F, "then the game's track fades in to full");
    }

    @Test
    void theThemeComesBackWithAFadeInWhenTheGameEndsInTheCity()
    {
        final Player p = inCityWithTheTheme();
        p.game = true;
        p.ticks(GAME_TRACK + 5);
        assertNull(p.current, "the game's track played once, never again");
        p.game = false;
        p.tick();
        final Track back = p.playing(MusicSource.CITY);
        assertNotNull(back, "the theme comes back");
        assertTrue(back.voice.volume() <= Fade.FLOOR + 1F / Fade.IN_TICKS, "from silence, not at full volume");
        p.ticks(Fade.IN_TICKS);
        assertEquals(1F, back.voice.volume(), 1e-4F);
    }

    @Test
    void theThemeWaitsForAGameCutShort()
    {
        final Player p = inCityWithTheTheme();
        p.game = true;
        p.ticks(300);
        final Track game = p.current;
        p.game = false;
        p.tick();
        final Track back = p.playing(MusicSource.CITY);
        assertNotNull(back);
        assertTrue(game.voice.fadingOut(), "the game's track fades out");
        p.ticks(Fade.OUT_TICKS + Fade.IN_TICKS + 5);
        assertEquals(1F, back.voice.volume(), 1e-4F, "and the theme fades in after it");
    }

    @Test
    void theThemeDoesNotComeBackForAPlayerWhoLeftDuringTheGame()
    {
        final Player p = inCityWithTheTheme();
        p.game = true;
        p.ticks(100);
        p.z = 500;
        p.ticks(GAME_TRACK);
        p.game = false;
        p.ticks(300);
        assertEquals(MusicSource.SURVIVAL, p.owner);
        assertNull(p.current, "no theme outside the city");
        assertTrue(p.fading.isEmpty());
    }

    @Test
    void walkingInAndOutDuringTheGameChangesNothing()
    {
        final Player p = new Player();
        p.z = 500;
        p.ticks(20);
        p.game = true;
        p.tick();
        final Track game = p.current;
        assertNotNull(game);
        final int before = p.started.size();
        for (int i = 0; i < 6; i++)
        {
            p.z = i % 2 == 0 ? 0 : 500;
            p.ticks(60);
            assertSame(game, p.current, "the same track goes on");
            assertEquals(before, p.started.size(), "nothing started again");
            assertTrue(p.fading.isEmpty(), "nothing fading");
        }
        assertEquals(1F, game.voice.volume(), 1e-4F);
        // The game ends inside: the theme comes in; ends outside: nothing
        p.z = 0;
        p.ticks(GAME_TRACK);
        p.game = false;
        p.tick();
        assertNotNull(p.playing(MusicSource.CITY));
    }

    @Test
    void aWaitingTrackIsSilentAndTheOldOneNeverCut()
    {
        final Voice old = new Voice(false);
        for (int i = 0; i < Fade.IN_TICKS; i++)
        {
            old.tick();
        }
        old.fadeOut(Voice.YIELD_TICKS);
        final Voice fresh = new Voice(Voice.mustWait(List.of(old)));
        assertEquals(0F, fresh.volume());
        float last = old.volume();
        while (!old.gone())
        {
            old.tick();
            fresh.hold(Voice.mustWait(List.of(old)));
            fresh.tick();
            assertTrue(last - old.volume() <= 1F / Voice.YIELD_TICKS + 1e-5F, "a fade, not a cut");
            last = old.volume();
            assertTrue(old.volume() == 0F || fresh.volume() == 0F);
        }
        // Released on the tick the old one went silent: one step of the fade in, no more
        assertTrue(fresh.volume() > 0F && fresh.volume() <= 1F / Fade.IN_TICKS + 1e-5F, "fade in from silence: " + fresh.volume());
    }
}
