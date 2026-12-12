package fr.kodistan.interregne.client.arena;

import fr.kodistan.interregne.network.ArenaEventPayload;
import org.junit.jupiter.api.Test;

import java.util.UUID;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;

/**
 * What the client makes of the events the server sends when the training dummy is killed (ArenaMannequinTests checks
 * the server sends them): the very same as for an enemy player, nobody's side (colony -1).
 */
class MannequinAnnouncerTest
{
    private static final UUID KILLER = UUID.randomUUID();
    private static final UUID DUMMY = UUID.randomUUID();

    private static ArenaEventPayload event(final ArenaEventPayload.Kind kind)
    {
        return new ArenaEventPayload(kind, KILLER, "Duncan", 3, DUMMY, "Mannequin", -1, 1, 1, false, true);
    }

    @Test
    void theCrowdCheersTheDummysDeath()
    {
        assertEquals(Announcer.Crowd.KILL, Announcer.crowd(event(ArenaEventPayload.Kind.KILL)));
    }

    @Test
    void theAnnouncerCallsTheFirstBloodOnTheDummy()
    {
        final Announcer.Announcement announcement = Announcer.of(event(ArenaEventPayload.Kind.FIRST_BLOOD), true);
        assertNotNull(announcement);
        assertEquals("interregne.arena.announce.first_blood", announcement.titleKey());
        assertEquals("Duncan", announcement.who());
        assertNotNull(announcement.voice(), "the first blood has its voice");
    }
}
