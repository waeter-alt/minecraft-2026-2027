package fr.kodistan.interregne.politics;

import net.minecraft.nbt.CompoundTag;
import org.junit.jupiter.api.Test;

import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * The colony Influence store: one reserve per colony id, never negative, spent all or nothing.
 */
class InfluenceStoreTest
{
    @Test
    void creditAddsToTheColonyOnly()
    {
        final Influence store = new Influence();
        assertEquals(0, store.balance(3));
        assertEquals(7, store.credit(3, 7));
        assertEquals(12, store.credit(3, 5));
        assertEquals(12, store.balance(3));
        assertEquals(0, store.balance(4), "another colony is untouched");
    }

    @Test
    void neverBelowZero()
    {
        final Influence store = new Influence();
        store.credit(1, 5);
        assertEquals(0, store.credit(1, -50));
        assertEquals(0, store.balance(1));
        assertEquals(0, store.credit(2, -3), "an empty colony stays at zero");
    }

    @Test
    void takeIsAllOrNothing()
    {
        final Influence store = new Influence();
        store.credit(1, 10);
        assertFalse(store.take(1, 11), "too much: refused");
        assertEquals(10, store.balance(1), "a refused spend changes nothing");
        assertTrue(store.take(1, 10));
        assertEquals(0, store.balance(1));
        assertFalse(store.take(2, 1), "nothing to spend");
    }

    @Test
    void negativeSpendRefused()
    {
        final Influence store = new Influence();
        store.credit(1, 10);
        assertFalse(store.take(1, -5), "a negative spend would be a hidden gain");
        assertEquals(10, store.balance(1));
    }

    @Test
    void saveAndLoadKeepEveryColony()
    {
        final Influence store = new Influence();
        store.credit(1, 10);
        store.credit(42, 3);
        final CompoundTag tag = store.save(new CompoundTag(), null);
        final Influence loaded = Influence.load(tag, null);
        assertEquals(Map.of(1, 10L, 42, 3L), loaded.of());
    }

    @Test
    void oldPlayerTagIsIgnored()
    {
        final CompoundTag old = new CompoundTag();
        final CompoundTag points = new CompoundTag();
        points.putLong("2b3c4d5e-0000-0000-0000-000000000001", 50);
        old.put("points", points);
        assertEquals(Map.of(), Influence.load(old, null).of());
    }

    @Test
    void forgetDropsTheReserve()
    {
        final Influence store = new Influence();
        store.credit(1, 10);
        store.credit(2, 4);
        assertTrue(store.drop(1));
        assertEquals(0, store.balance(1));
        assertEquals(Map.of(2, 4L), store.of());
        assertFalse(store.drop(1), "already gone");
    }
}
