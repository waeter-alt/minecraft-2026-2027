package fr.kodistan.interregne.cite.eglise;

import java.time.Clock;
import java.time.Instant;
import java.time.ZoneId;

/**
 * Which arena the arena portal leads to: one per day of the week, Paris time, day 1 = Monday … day 7 = Sunday (the
 * order of atelier/docs/semaine.md). The clock is replaceable so tests can freeze the day.
 */
public final class ArenaDuJour
{
    public static final ZoneId PARIS = ZoneId.of("Europe/Paris");

    private static volatile Clock clock = Clock.systemUTC();

    private ArenaDuJour()
    {
    }

    /**
     * The day of the arena (1…7) at this instant.
     */
    public static int jour(final Instant instant)
    {
        return instant.atZone(PARIS).getDayOfWeek().getValue();
    }

    public static int jour()
    {
        return jour(now());
    }

    public static Instant now()
    {
        return clock.instant();
    }

    /**
     * Replaces the clock (tests); null puts the system clock back.
     */
    public static void clock(final Clock replacement)
    {
        clock = replacement == null ? Clock.systemUTC() : replacement;
    }
}
