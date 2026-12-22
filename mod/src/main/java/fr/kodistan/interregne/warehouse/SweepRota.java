package fr.kodistan.interregne.warehouse;

import java.util.List;

/**
 * Whose turn it is in the warehouse's sweep: every stop of the list gets exactly one turn per period, spread evenly over
 * it, instead of all of them in the same tick.
 */
final class SweepRota<T>
{
    private List<T> stops = List.of();
    private int period;
    private int elapsed;
    private int next;

    /**
     * @return true when the round is finished (or was never started, or the period was changed): {@link #begin} a new one.
     */
    boolean over(final int wantedPeriod)
    {
        return period != wantedPeriod || elapsed >= period;
    }

    void begin(final List<T> newStops, final int newPeriod)
    {
        stops = newStops;
        period = newPeriod;
        elapsed = 0;
        next = 0;
    }

    /**
     * @return a stop whose turn has come, null when there is none (left) this tick.
     */
    T poll()
    {
        return next < stops.size() && (long) next * period < (elapsed + 1L) * stops.size() ? stops.get(next++) : null;
    }

    /** One tick later. */
    void step()
    {
        elapsed++;
    }

    void clear()
    {
        begin(List.of(), 0);
    }
}
