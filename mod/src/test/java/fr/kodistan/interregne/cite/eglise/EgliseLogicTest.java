package fr.kodistan.interregne.cite.eglise;

import com.google.gson.JsonParser;
import org.junit.jupiter.api.Test;

import java.io.IOException;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * The portal hall's and the group board's logic without a server: the config file, the waiting lines, the
 * announcements and their expiry.
 */
class EgliseLogicTest
{
    private static final UUID A = UUID.randomUUID();
    private static final UUID B = UUID.randomUUID();
    private static final UUID C = UUID.randomUUID();

    private static Map<String, PortalConfig.Entry> parse(final String json, final List<String> warnings)
    {
        return PortalConfig.parse(JsonParser.parseString(json), warnings::add);
    }

    // --- the config ------------------------------------------------------------------------------------------

    @Test
    void shippedConfigNamesFourPortalsLucasDungeonsOpen() throws IOException
    {
        try (InputStream in = EgliseLogicTest.class.getResourceAsStream("/data/interregne/cite_portails.json"))
        {
            assertNotNull(in, "data/interregne/cite_portails.json is missing");
            final List<String> warnings = new ArrayList<>();
            final Map<String, PortalConfig.Entry> config = PortalConfig.parse(JsonParser.parseReader(new InputStreamReader(in, StandardCharsets.UTF_8)), warnings::add);
            assertEquals(List.of(), warnings, "the shipped file must read without a warning");
            assertEquals(4, PortalDefs.all().size());
            assertEquals(PortalDefs.all().size(), config.size());
            for (final PortalDefs.Def def : PortalDefs.all())
            {
                assertTrue(config.containsKey(def.id()), def.id() + " is not in the file");
                // Luca's dungeons 1 and 2 lead to their own dimension, at the arrival DonjonInstances knows; the 3rd is not built yet
                final DonjonInstances.Instance instance = DonjonInstances.all().stream().filter(i -> i.id().equals(def.id())).findFirst().orElse(null);
                if (instance == null)
                {
                    assertNull(config.get(def.id()).destination(), def.id() + " has a destination before anybody chose one");
                }
                else
                {
                    assertEquals(instance.arrival(), config.get(def.id()).destination(), def.id() + " must lead to its dungeon's arrival");
                }
            }
            assertEquals("Arène du jour", config.get(PortalDefs.ARENA).name(), "the arena portal keeps only its name");
        }
    }

    @Test
    void aCompleteDestinationIsActive()
    {
        final List<String> warnings = new ArrayList<>();
        final var config = parse("{\"portails\": {\"donjon_3\": {\"nom\": \"Donjon du Croissant\", \"destination\": {\"dimension\": \"minecraft:the_nether\","
                                   + " \"x\": 10.5, \"y\": 64, \"z\": -3, \"orientation\": 90}}}}", warnings);
        assertEquals(List.of(), warnings);
        final PortalConfig.Entry entry = config.get("donjon_3");
        assertEquals("Donjon du Croissant", entry.name());
        assertEquals("minecraft:the_nether", entry.destination().dimension().toString());
        assertEquals(10.5, entry.destination().x());
        assertEquals(-3, entry.destination().z());
        assertEquals(90f, entry.destination().yaw());
    }

    @Test
    void anIncompleteDestinationKeepsThePortalInactiveAndSaysSo()
    {
        final List<String> warnings = new ArrayList<>();
        final var config = parse("{\"portails\": {\"donjon_1\": {\"destination\": {\"dimension\": \"minecraft:overworld\", \"x\": 1, \"y\": 2}},"
                                   + " \"donjon_2\": {\"destination\": {\"dimension\": \"pas une dimension!\", \"x\": 1, \"y\": 2, \"z\": 3}}}}", warnings);
        assertNull(config.get("donjon_1").destination());
        assertNull(config.get("donjon_2").destination());
        assertEquals(2, warnings.size(), warnings.toString());
    }

    @Test
    void anUnknownPortalOrABrokenFileNeverBreaksTheRest()
    {
        final List<String> warnings = new ArrayList<>();
        final var config = parse("{\"portails\": {\"arene_1\": {}, \"donjon_1\": {\"destination\": {\"dimension\": \"minecraft:overworld\", \"x\": 0, \"y\": 70, \"z\": 0}}}}", warnings);
        assertEquals(1, config.size(), "the old arena_1 is no portal anymore");
        assertNotNull(config.get("donjon_1").destination());
        assertEquals(1, warnings.size());
        assertTrue(parse("[1, 2]", new ArrayList<>()).isEmpty());
    }

    @Test
    void theArenaKeepsOnlyItsNameAndSaysWhatItIgnores()
    {
        final List<String> warnings = new ArrayList<>();
        final var config = parse("{\"portails\": {\"arene\": {\"nom\": \"Arène\", \"destination\": {\"dimension\": \"minecraft:overworld\", \"x\": 0, \"y\": 70, \"z\": 0},"
                                   + " \"jours\": {\"3\": {}}}, \"donjon_2\": {\"jours\": {}}}}", warnings);
        assertNull(config.get("arene").destination(), "the arena leads to the open arena, nowhere else");
        assertEquals("Arène", config.get("arene").name());
        assertEquals(3, warnings.size(), "the arena's destination and both \"jours\" are reported: " + warnings);
        PortalConfig.put(config);
        try
        {
            assertNull(PortalConfig.destination(PortalDefs.byId(PortalDefs.ARENA)));
            assertEquals("Arène", PortalConfig.name(PortalDefs.byId(PortalDefs.ARENA)));
        }
        finally
        {
            PortalConfig.put(Map.of());
        }
    }

    // --- the waiting lines -------------------------------------------------------------------------------------

    @Test
    void aLineIsKeyedByItsPortalAndPeekChangesNothing()
    {
        final PortalQueues q = new PortalQueues();
        final PortalDefs.Def dungeon = PortalDefs.byId("donjon_2");
        assertEquals("donjon_2", PortalQueues.key(dungeon));
        q.join(PortalQueues.key(dungeon), A, 40);
        q.join(PortalQueues.key(dungeon), B, 50);
        assertEquals(List.of(A, B), q.peek("donjon_2"));
        assertEquals(List.of(A, B), q.peek("donjon_2"), "peeking twice gives the same line");
        assertEquals(2, q.size("donjon_2"), "nobody left the line");
        assertEquals(50, q.since("donjon_2", B));
        assertEquals(-1, q.since("donjon_2", C));
        assertEquals(List.of(), q.peek("donjon_3"));
    }

    @Test
    void aLineKeepsItsOrderAndAPlayerWaitsAtOnePortalOnly()
    {
        final PortalQueues q = new PortalQueues();
        assertEquals(1, q.join("arene_1", A, 0));
        assertEquals(2, q.join("arene_1", B, 0));
        assertEquals(2, q.join("arene_1", B, 5), "signing up again keeps the place");
        assertEquals(1, q.join("donjon_1", A, 10), "A moves to another line, where A is first");
        assertEquals(0, q.position("arene_1", A));
        assertEquals(1, q.position("arene_1", B), "B moves up now that A has left");
        assertEquals("donjon_1", q.waitingAt(A));
        assertEquals(List.of(B), q.drain("arene_1"));
        assertEquals(0, q.size("arene_1"));
        assertTrue(q.leave(A));
        assertFalse(q.leave(A));
    }

    @Test
    void aLineHasAMaximumAndExpires()
    {
        final PortalQueues q = new PortalQueues();
        for (int i = 0; i < PortalQueues.MAX_LENGTH; i++)
        {
            assertTrue(q.join("arene_2", UUID.randomUUID(), 0) > 0);
        }
        assertEquals(0, q.join("arene_2", A, 0), "a full line refuses");
        assertEquals(0, q.waitingAt(A) == null ? 0 : 1, "and the refused player is in no line");
        assertEquals(1, q.join("arene_3", C, 100));
        assertEquals(PortalQueues.MAX_LENGTH, q.expire(PortalQueues.EXPIRY_TICKS).size(), "those who joined at tick 0 expire, C does not");
        assertEquals(1, q.size("arene_3"));
        assertEquals(1, q.expire(100 + PortalQueues.EXPIRY_TICKS).size());
    }

    // --- a dungeon's loading -------------------------------------------------------------------------------------

    /** The chunks of donjon_2. */
    private static final int CHUNKS = 256;

    /** A loading past its first tick. */
    private static DonjonInstances.Loading loading()
    {
        final DonjonInstances.Loading loading = new DonjonInstances.Loading();
        assertFalse(loading.over(CHUNKS, CHUNKS, 0));
        return loading;
    }

    @Test
    void aSlowButSteadyLoadingIsWaitedFor()
    {
        final DonjonInstances.Loading loading = loading();
        for (int tick = 1; tick < CHUNKS; tick++)
        {
            assertFalse(loading.over(CHUNKS - tick, CHUNKS - tick, tick * 160L), "given up after " + tick * 160L + " ms, while it still loads");
        }
        assertTrue(loading.over(0, 0, CHUNKS * 160L), "still waiting once everything is loaded");
    }

    @Test
    void monstersMayStandStillWhileTheBlocksComeIn()
    {
        final DonjonInstances.Loading loading = loading();
        for (int tick = 1; tick < CHUNKS; tick++)
        {
            assertFalse(loading.over(CHUNKS - tick, 246, tick * 160L), "given up after " + tick * 160L + " ms without a monster, while the blocks come in");
        }
    }

    @Test
    void aChunkThatNeverLoadsDoesNotShutTheDungeonForGood()
    {
        final DonjonInstances.Loading loading = loading();
        for (int tick = 0; tick < 600; tick++)
        {
            assertFalse(loading.over(0, 1, 10_000 + tick * 50L), "given up " + tick * 50L + " ms after the last chunk");
        }
        assertTrue(loading.over(0, 1, 40_000), "still waiting 30 s after the last chunk");
    }

    @Test
    void aFrozenTickIsNotAStall()
    {
        final DonjonInstances.Loading loading = loading();
        assertFalse(loading.over(100, 200, 50));
        assertFalse(loading.over(100, 200, 40_050), "given up after a single tick, of 40 s");
    }

    @Test
    void quickTicksAreNotAStall()
    {
        // The GameTests' server ticks as fast as it can
        final DonjonInstances.Loading loading = loading();
        for (int tick = 1; tick <= 3000; tick++)
        {
            assertFalse(loading.over(100, 200, tick * 5L), "given up after " + tick * 5L + " ms");
        }
    }

    @Test
    void theFirstTickIsNotBelieved()
    {
        final DonjonInstances.Loading loading = new DonjonInstances.Loading();
        assertFalse(loading.over(0, 0, 0), "chunks on their way out passed for loaded ones");
        assertFalse(loading.over(200, 250, 50));
        assertTrue(loading.over(0, 0, 100));
    }

    // --- the board -----------------------------------------------------------------------------------------------

    private static GroupPosts.Post post(final UUID who, final boolean dungeon, final int target, final long at)
    {
        return new GroupPosts.Post(who, "joueur", dungeon, target, "", at);
    }

    @Test
    void oneAnnouncementPerPlayerNewestFirst()
    {
        final GroupPosts posts = new GroupPosts();
        assertTrue(posts.post(post(A, false, 3, 100), 100));
        assertTrue(posts.post(post(B, true, 1, 200), 200));
        assertTrue(posts.post(post(A, false, 0, 300), 300), "posting again replaces");
        assertEquals(2, posts.size());
        final List<GroupPosts.Post> list = posts.list(300);
        assertEquals(A, list.get(0).player());
        assertEquals(0, list.get(0).target());
        assertEquals(B, list.get(1).player());
        assertTrue(posts.withdraw(A));
        assertFalse(posts.withdraw(A));
    }

    @Test
    void announcementsExpireAfterTwentyMinutes()
    {
        final GroupPosts posts = new GroupPosts();
        posts.post(post(A, false, 1, 0), 0);
        posts.post(post(B, false, 1, 6000), 6000);
        assertEquals(2, posts.list(GroupPosts.LIFETIME - 1).size());
        assertEquals(1, posts.list(GroupPosts.LIFETIME).size(), "A's announcement is gone at exactly twenty minutes");
        assertEquals(B, posts.list(GroupPosts.LIFETIME).get(0).player());
        assertEquals(0, posts.list(6000 + GroupPosts.LIFETIME).size());
    }

    @Test
    void theBoardRefusesNonsenseAndOverflow()
    {
        final GroupPosts posts = new GroupPosts();
        assertFalse(posts.post(post(A, false, 8, 0), 0), "there are only seven arenas");
        assertFalse(posts.post(post(A, true, 4, 0), 0), "and three dungeons");
        assertFalse(posts.post(post(A, true, -1, 0), 0));
        for (int i = 0; i < GroupPosts.MAX_POSTS; i++)
        {
            assertTrue(posts.post(post(UUID.randomUUID(), false, 1, 0), 0));
        }
        assertFalse(posts.post(post(A, false, 1, 0), 0), "a full board takes no newcomer");
        final UUID known = posts.list(0).get(0).player();
        assertTrue(posts.post(post(known, true, 2, 1), 1), "but lets a poster change theirs");
    }

    @Test
    void aNoteIsOneShortLineWithoutFormattingCodes()
    {
        assertEquals("Cherche soigneur", GroupPosts.sanitize("  Cherche   soigneur \n"));
        assertEquals("rouge", GroupPosts.sanitize("§crouge"));
        assertEquals("ab", GroupPosts.sanitize("a\u0000b"));
        assertEquals(GroupPosts.MAX_NOTE, GroupPosts.sanitize("x".repeat(200)).length());
        assertEquals("", GroupPosts.sanitize("§§"));
    }
}
