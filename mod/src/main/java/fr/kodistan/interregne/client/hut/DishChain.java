package fr.kodistan.interregne.client.hut;

import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Deque;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.function.Function;

/**
 * From a dish down to what the player has to bring: which things are made on the way, nearest first, and which are raw.
 *
 * @param made the dish (first) and the ingredients some building prepares
 * @param raw  what nobody prepares, to be supplied
 */
public record DishChain<K>(List<K> made, List<K> raw)
{
    /** More steps than this would not fit a hover panel; what lies deeper is left as something to bring. */
    static final int MAX_STEPS = 5;

    /**
     * @param inputs what a thing is made of; empty when nobody makes it
     */
    public static <K> DishChain<K> of(final K dish, final Function<K, List<K>> inputs)
    {
        final List<K> made = new ArrayList<>();
        final List<K> raw = new ArrayList<>();
        final Set<K> seen = new HashSet<>();
        final Deque<K> todo = new ArrayDeque<>(List.of(dish));
        seen.add(dish);
        while (!todo.isEmpty())
        {
            final K next = todo.poll();
            final List<K> from = made.size() < MAX_STEPS ? inputs.apply(next) : List.of();
            if (from.isEmpty())
            {
                raw.add(next);
                continue;
            }
            made.add(next);
            for (final K input : from)
            {
                if (seen.add(input))
                {
                    todo.add(input);
                }
            }
        }
        return new DishChain<>(made, raw);
    }
}
