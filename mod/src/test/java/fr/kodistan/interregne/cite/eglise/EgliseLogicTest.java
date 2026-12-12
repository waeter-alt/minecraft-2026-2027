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
    void shippedConfigNamesFourPortalsAllInactive() throws IOException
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
                assertNull(config.get(def.id()).destination(), def.id() + " has a destination before anybody chose one");
            }
            final Map<Integer, PortalConfig.Entry> days = config.get(PortalDefs.ARENA).days();
            assertEquals(PortalDefs.ARENA_DAYS, days.size(), "one arena per day of the week");
            days.forEach((day, entry) -> assertNull(entry.destination(), "the arena of day " + day + " has a destination before anybody chose one"));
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
    void theArenaRefusesADayOutsideOneToSeven()
    {
        final List<String> warnings = new ArrayList<>();
        final String dest = "{\"destination\": {\"dimension\": \"minecraft:overworld\", \"x\": 0, \"y\": 70, \"z\": 0}}";
        final var config = parse("{\"portails\": {\"arene\": {\"jours\": {\"0\": " + dest + ", \"8\": " + dest + ", \"lundi\": " + dest + ", \"3\": " + dest + "}}}}", warnings);
        assertEquals(3, warnings.size(), warnings.toString());
        assertEquals(java.util.Set.of(3), config.get("arene").days().keySet(), "only day 3 is kept");
        assertNotNull(config.get("arene").days().get(3).destination());
    }

    @Test
    void theArenaHasNoDestinationOfItsOwn()
    {
        final List<String> warnings = new ArrayList<>();
        final var config = parse("{\"portails\": {\"arene\": {\"destination\": {\"dimension\": \"minecraft:overworld\", \"x\": 0, \"y\": 70, \"z\": 0}, \"jours\": {}},"
                                   + " \"donjon_2\": {\"jours\": {}}}}", warnings);
        assertNull(config.get("arene").destination(), "the arena leads where the day says, nowhere else");
        assertEquals(2, warnings.size(), "the arena's own destination and a dungeon's days are both reported: " + warnings);
    }

    // --- the waiting lines -------------------------------------------------------------------------------------

    @Test
    void theArenaLineOfOneDayNeverLeadsToTheNextDaysArena()
    {
        final PortalQueues q = new PortalQueues();
        final PortalDefs.Def arena = PortalDefs.byId(PortalDefs.ARENA);
        final PortalDefs.Def dungeon = PortalDefs.byId("donjon_2");
        assertEquals("arene@3", PortalQueues.key(arena, 3));
        assertEquals("donjon_2", PortalQueues.key(dungeon, 3), "a dungeon's line does not depend on the day");
        q.join(PortalQueues.key(arena, 3), A, 0);
        q.join(PortalQueues.key(arena, 3), B, 0);
        q.join(PortalQueues.key(dungeon, 3), C, 0);
        assertEquals(List.of(), q.dropOtherDays(arena.id(), PortalQueues.key(arena, 3)), "the same day keeps its line");
        assertEquals(2, q.size("arene@3"));
        // Midnight: Wednesday's line is emptied, nobody is moved to Thursday's line nor kept for Thursday's arena
        assertEquals(List.of(A, B), q.dropOtherDays(arena.id(), PortalQueues.key(arena, 4)));
        assertEquals(0, q.size("arene@3"));
        assertEquals(0, q.size("arene@4"), "nobody waits for the next day's arena without signing up again");
        assertEquals(List.of(), q.drain(PortalQueues.key(arena, 4)), "an opening arena of the next day sends nobody from the day before");
        assertNull(q.waitingAt(A));
        assertEquals(1, q.size("donjon_2"), "the dungeon's line is untouched");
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
