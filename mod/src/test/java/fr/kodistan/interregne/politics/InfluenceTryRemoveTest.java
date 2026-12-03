package fr.kodistan.interregne.politics;

import org.junit.jupiter.api.Test;

import java.util.Map;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * Paying with Influence (a kit at the arena counter): all or nothing, never a partial debit like {@link Influence#remove}.
 */
class InfluenceTryRemoveTest
{
    private static final UUID PLAYER = UUID.randomUUID();

    @Test
    void enoughIsTaken()
    {
        final Influence data = Influence.of(Map.of(PLAYER, 40L));
        assertTrue(data.take(PLAYER, 30));
        assertEquals(10, data.balance(PLAYER));
    }

    @Test
    void exactlyEnoughIsTaken()
    {
        final Influence data = Influence.of(Map.of(PLAYER, 30L));
        assertTrue(data.take(PLAYER, 30));
        assertEquals(0, data.balance(PLAYER));
    }

    @Test
    void notEnoughTakesNothing()
    {
        final Influence data = Influence.of(Map.of(PLAYER, 29L));
        assertFalse(data.take(PLAYER, 30));
        assertEquals(29, data.balance(PLAYER), "the balance moved on a refusal");
        assertFalse(data.isDirty(), "nothing to save after a refusal");
    }

    @Test
    void aPlayerWithoutInfluencePaysOnlyFreeThings()
    {
        final Influence data = Influence.of(Map.of());
        assertFalse(data.take(PLAYER, 1));
        assertTrue(data.take(PLAYER, 0), "a free kit is always paid");
        assertEquals(0, data.balance(PLAYER));
    }

    @Test
    void aNegativeAmountIsNeverAGain()
    {
        final Influence data = Influence.of(Map.of(PLAYER, 5L));
        assertFalse(data.take(PLAYER, -10));
        assertEquals(5, data.balance(PLAYER));
    }
}
