package fr.kodistan.interregne.music;

import org.junit.jupiter.api.Test;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Random;
import java.util.Set;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * How the pools are read from the sound events, and how a track is drawn: never the same twice in a row.
 */
class TrackPoolsTest
{
    @Test
    void aPoolIsEveryEventNamedAfterIt()
    {
        final List<String> events = List.of("music.colonie.village_b", "music.colonie.village_a", "music.cite.theme", "legionnaire.hurt",
          "music.colonie.", "music.colonies.x", "music.creatif.aria_math");
        assertEquals(List.of("music.colonie.village_a", "music.colonie.village_b"), TrackPools.tracks(events, TrackPools.COLONY), "sorted by name, whatever the reading order");
        assertEquals(List.of("music.cite.theme"), TrackPools.tracks(events, TrackPools.CITY));
        assertEquals(List.of("music.creatif.aria_math"), TrackPools.tracks(events, TrackPools.CREATIVE));
    }

    @Test
    void aPlaceholderGivesWayToTheFirstRealTrack()
    {
        final List<String> onlyStandIns = List.of("music.colonie.placeholder_x", "music.colonie.placeholder_y");
        assertEquals(2, TrackPools.tracks(onlyStandIns, TrackPools.COLONY).size(), "a pool of stand-ins plays them, so the mechanism can be tested");

        final List<String> withReal = List.of("music.colonie.placeholder_x", "music.colonie.village_zelda", "music.colonie.placeholder_y");
        assertEquals(List.of("music.colonie.village_zelda"), TrackPools.tracks(withReal, TrackPools.COLONY), "a real track makes every stand-in go");
        assertTrue(TrackPools.isPlaceholder("music.colonie.placeholder_x", TrackPools.COLONY));
        assertFalse(TrackPools.isPlaceholder("music.colonie.village_zelda", TrackPools.COLONY));
    }

    @Test
    void aMiniGamePlaysItsOwnTrackElseTheFirstOfThePool()
    {
        final List<String> events = List.of("music.minijeu.stand_de_tir", "music.minijeu.course", "music.cite.theme", "music.minijeux.x");
        final List<String> pool = TrackPools.tracks(events, TrackPools.MINIGAME);
        assertEquals(List.of("music.minijeu.course", "music.minijeu.stand_de_tir"), pool, "the minijeu pool is read like the others");
        assertEquals("music.minijeu.stand_de_tir", TrackPools.minigameTrack(pool, "stand_de_tir"), "a game gets the track it asks for");
        assertEquals("music.minijeu.course", TrackPools.minigameTrack(pool, "absent"), "a game whose track is missing still has music");
        assertNull(TrackPools.minigameTrack(List.of(), "stand_de_tir"), "an empty pool: the game is played in silence");
    }

    @Test
    void aMiniGameWinsOverTheCityAndGivesBackTheMusicWhenItEnds()
    {
        final ZoneTracker tracker = new ZoneTracker();
        final CityZone city = CityZone.square("minecraft:overworld", 0, 0, 100);
        assertEquals(MusicSource.CITY, tracker.update(city, "minecraft:overworld", 0, 0, true, true, true, false, false, false));
        assertEquals(MusicSource.MINIGAME, tracker.update(city, "minecraft:overworld", 0, 0, true, true, true, true, false, false), "a game under way wins over the city");
        assertTrue(tracker.silencesVanilla());
        assertEquals(MusicSource.CITY, tracker.update(city, "minecraft:overworld", 0, 0, true, true, true, false, false, false), "the game over, the city takes the music back");
        assertEquals(MusicSource.MINIGAME, tracker.update(null, "minecraft:overworld", 500, 500, false, false, false, true, false, false), "anywhere, not only in the city");
        assertEquals(MusicSource.SURVIVAL, tracker.update(null, "minecraft:overworld", 500, 500, false, false, false, false, false, false));
        assertTrue(tracker.silencesVanilla(), "Minecraft's music waits a moment after the game, as after a zone");
    }

    @Test
    void theCityPlaysTheFirstTrackOfItsPool()
    {
        assertEquals("music.cite.a", TrackPools.theme(List.of("music.cite.a", "music.cite.b")));
        assertNull(TrackPools.theme(List.of()), "no theme, no city music: the colony or survival music goes on");
    }

    @Test
    void noTrackTwiceInARow()
    {
        final List<String> pool = List.of("a", "b", "c", "d");
        final Random random = new Random(42);
        String last = null;
        final Set<String> seen = new HashSet<>();
        for (int i = 0; i < 2000; i++)
        {
            final String next = TrackPools.pick(pool, last, random::nextInt);
            assertTrue(pool.contains(next));
            assertFalse(next.equals(last), "the same track came twice in a row at draw " + i);
            seen.add(next);
            last = next;
        }
        assertEquals(4, seen.size(), "every track gets drawn");
    }

    @Test
    void everyOtherTrackStaysEquallyLikely()
    {
        final List<String> pool = List.of("a", "b", "c");
        final int[] counts = new int[3];
        final Random random = new Random(7);
        for (int i = 0; i < 3000; i++)
        {
            // Last was "b": a and c share the draws
            counts[pool.indexOf(TrackPools.pick(pool, "b", random::nextInt))]++;
        }
        assertEquals(0, counts[1]);
        assertTrue(Math.abs(counts[0] - counts[2]) < 300, "a and c should be about even: " + counts[0] + " / " + counts[2]);
    }

    @Test
    void edgesOfThePool()
    {
        assertNull(TrackPools.pick(new ArrayList<>(), null, bound -> 0), "an empty pool has nothing to play");
        assertEquals("only", TrackPools.pick(List.of("only"), "only", bound -> 0), "a lone track repeats: nothing else to play");
        assertTrue(List.of("a", "b").contains(TrackPools.pick(List.of("a", "b"), "gone", bound -> bound - 1)), "a last track that left the pool counts as none");
    }

    @Test
    void creativeTracksMixIntoTheWildButNotIntoPlacesWithTheirOwnMood()
    {
        assertTrue(TrackPools.creativeMixesInto("music.game"));
        assertTrue(TrackPools.creativeMixesInto("music.overworld.meadow"));
        assertFalse(TrackPools.creativeMixesInto("music.overworld.deep_dark"));
        assertFalse(TrackPools.creativeMixesInto("music.under_water"));
        assertFalse(TrackPools.creativeMixesInto("music.nether.crimson_forest"));
        assertFalse(TrackPools.creativeMixesInto("music.end"));
        assertFalse(TrackPools.creativeMixesInto("music.menu"));
        assertFalse(TrackPools.creativeMixesInto("music.creative"), "the creative event already holds those tracks");
    }

    @Test
    void each_arena_has_its_own_track()
    {
        final List<String> pool = List.of("music.arene.karacho", "music.arene.megalomaniac");
        assertEquals("music.arene.megalomaniac", TrackPools.arenaTrack(pool, "tenebres"));
        assertEquals("music.arene.karacho", TrackPools.arenaTrack(pool, "feu"));
        assertEquals("music.arene.karacho", TrackPools.arenaTrack(pool, "inconnue"));
        assertNull(TrackPools.arenaTrack(List.of(), "feu"));
    }
}
