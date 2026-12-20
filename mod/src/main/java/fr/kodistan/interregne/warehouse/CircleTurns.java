package fr.kodistan.interregne.warehouse;

import java.util.ArrayList;
import java.util.Iterator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * Which of a city's transfers the players get to see: its huts open their circles about one after the other, a few at a
 * time, however many are at work. Only the show waits its turn here, the goods have already moved. A hut waits once:
 * what it moves meanwhile replaces what it had to show, and the hut waiting for the longest comes next, so that none is
 * left out.
 *
 * @param <K> a hut
 * @param <S> what there is to show
 */
public final class CircleTurns<K, S>
{
    /** Ticks from a transfer's packet to its hut's circle being closed again, when the goods leave the hut and when they reach it. */
    public static final int LEAVE_TICKS = 118;
    public static final int REACH_TICKS = 168;
    /** Goods worked in a hut are shown coming back once the eye has seen the ingredients arrive. */
    static final int ROUND_TRIP_TICKS = 110;

    /** One hut's turn: what reaches it, what leaves it, either may be null. */
    record Turn<S>(S in, S out)
    {
        int ticks()
        {
            return in == null ? LEAVE_TICKS : out == null ? REACH_TICKS : ROUND_TRIP_TICKS + LEAVE_TICKS;
        }
    }

    private final Map<K, Turn<S>> waiting = new LinkedHashMap<>();
    /** When each open circle closes. */
    private final List<Long> open = new ArrayList<>();
    private long nextAt;

    void offer(final K hut, final boolean reaches, final S shown)
    {
        // Keeps the place of a hut already in the line
        waiting.merge(hut, reaches ? new Turn<>(shown, null) : new Turn<>(null, shown),
          (old, last) -> new Turn<>(last.in == null ? old.in : last.in, last.out == null ? old.out : last.out));
    }

    /**
     * @param most circles open at the same time, at most
     * @return the turn that starts now, null when there is none.
     */
    Turn<S> poll(final long now, final int most)
    {
        open.removeIf(end -> end <= now);
        if (most <= 0)
        {
            waiting.clear();
        }
        if (waiting.isEmpty() || open.size() >= most || now < nextAt)
        {
            return null;
        }
        final Iterator<Turn<S>> first = waiting.values().iterator();
        final Turn<S> turn = first.next();
        first.remove();
        open.add(now + turn.ticks());
        // One after the other, not by threes
        nextAt = now + LEAVE_TICKS / most;
        return turn;
    }

    boolean idle(final long now)
    {
        return waiting.isEmpty() && now >= nextAt && open.stream().allMatch(end -> end <= now);
    }
}
