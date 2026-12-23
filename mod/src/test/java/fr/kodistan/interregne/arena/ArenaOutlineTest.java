package fr.kodistan.interregne.arena;

import org.junit.jupiter.api.Test;

import java.util.Map;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** Who sees whom outlined in the arena: the living players of one's own colony only, nobody out of the arena. */
class ArenaOutlineTest
{
    private static final UUID SELF = UUID.randomUUID();
    private static final UUID MATE = UUID.randomUUID();
    private static final UUID ENEMY = UUID.randomUUID();
    private static final UUID LONER = UUID.randomUUID();
    private static final String CAMP = "arene_c7";
    private static final Map<UUID, Integer> CAMPS = Map.of(SELF, 7, MATE, 7, ENEMY, 8, LONER, -1);

    @Test
    void aLivingPlayerOfOnesColonyIsOutlined()
    {
        assertTrue(ArenaCamps.outlined(CAMPS, SELF, MATE, CAMP));
        assertTrue(ArenaCamps.outlined(CAMPS, SELF, MATE, null), "no team received yet");
    }

    @Test
    void anotherColonyOrNoColonyIsNot()
    {
        assertFalse(ArenaCamps.outlined(CAMPS, SELF, ENEMY, "arene_c8"));
        assertFalse(ArenaCamps.outlined(CAMPS, SELF, LONER, "arene_solo"));
        assertFalse(ArenaCamps.outlined(Map.of(LONER, -1, ENEMY, -1), LONER, ENEMY, null), "two players without colony are not one camp");
    }

    @Test
    void theDeadAndOneselfAreNot()
    {
        assertFalse(ArenaCamps.outlined(CAMPS, SELF, MATE, ArenaTeams.DEAD));
        assertFalse(ArenaCamps.outlined(CAMPS, SELF, SELF, CAMP));
    }

    @Test
    void nobodyOnceOutOfTheArena()
    {
        assertFalse(ArenaCamps.outlined(Map.of(), SELF, MATE, CAMP), "the exit sends an empty map to the one leaving");
        assertFalse(ArenaCamps.outlined(Map.of(SELF, 7), SELF, MATE, CAMP), "a mate who left is no longer in the map");
    }
}
