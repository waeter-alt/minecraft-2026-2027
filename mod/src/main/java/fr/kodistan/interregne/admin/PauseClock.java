package fr.kodistan.interregne.admin;

/**
 * The arithmetic of the pause's slide, pure so it is tested alone: how far each clock moved since the last slide. A
 * clock that went back (a world copied, a system clock set back) counts as not moved: a deadline is never pulled
 * earlier, however many pauses there were.
 */
public final class PauseClock
{
    private PauseClock()
    {
    }

    /** Ticks or milliseconds to slide by: {@code now - last}, never negative. */
    public static long elapsed(final long last, final long now)
    {
        return Math.max(0, now - last);
    }

    /** A deadline moved by a slide: only ever later. */
    public static long slid(final long deadline, final long dt)
    {
        return dt > 0 ? deadline + dt : deadline;
    }
}
