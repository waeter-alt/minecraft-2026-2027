package fr.kodistan.interregne.dev.gametest;

import java.util.concurrent.locks.LockSupport;

/** The GameTest server runs its ticks back to back, a thousand a second: what other threads do (chunks, paths) needs real time. */
final class TempsReel
{
    private TempsReel()
    {
    }

    /**
     * Holds the server's thread that long. A single park is not enough: every task handed to this thread wakes it, and a
     * chunk being loaded hands it hundreds, so the wait was skipped just when it was needed.
     */
    static void laisser(final long millis)
    {
        final long fin = System.nanoTime() + millis * 1_000_000L;
        for (long reste = fin - System.nanoTime(); reste > 0; reste = fin - System.nanoTime())
        {
            LockSupport.parkNanos(reste);
        }
    }
}
