package fr.kodistan.interregne.cite.foule;

/**
 * Who is out at which hour: a pure function of a passer-by's seed and of the world's time of day, so every client agrees
 * without a word from the server. Each one leaves and comes back at its own moment inside these windows (ticks of the day:
 * 0 sunrise, 6000 noon, 12000 sunset, 18000 midnight).
 */
public final class FouleHeures
{
    public static final int JOUR = 24000;
    /** Going home for the night, children first. */
    public static final int SOIR = 11500;
    public static final int SOIR_ETALE = 1700;
    public static final int SOIR_ENFANTS = 800;
    /** Coming out in the morning (the window runs past sunrise). */
    public static final int AUBE = 23000;
    public static final int AUBE_ETALE = 1900;
    /** Those who stay up come out of the tavern and the casino, and leave before the city wakes. */
    public static final int VEILLEE = 12400;
    public static final int VEILLEE_ETALE = 1400;
    public static final int COUCHER = 22200;
    public static final int COUCHER_ETALE = 1400;

    public enum Habitude
    {
        /** Out by day, home at night. */
        JOUR,
        /** Out at night only, in front of the tavern or the casino. */
        VEILLEE,
        /** Out at any hour, all over the city. */
        TOUJOURS
    }

    private FouleHeures()
    {
    }

    public static boolean dehors(final Habitude habitude, final boolean enfant, final long graine, final long heure)
    {
        final long h = FouleLissage.hache(graine ^ 0x736F6972L);
        final double a = (h >>> 8 & 0xFFFF) / 65536.0;
        final double b = (h >>> 24 & 0xFFFF) / 65536.0;
        return switch (habitude)
        {
            case TOUJOURS -> true;
            case JOUR -> !entre(heure, SOIR + a * (enfant ? SOIR_ENFANTS : SOIR_ETALE), AUBE + b * AUBE_ETALE);
            case VEILLEE -> entre(heure, VEILLEE + a * VEILLEE_ETALE, COUCHER + b * COUCHER_ETALE);
        };
    }

    /** Whether this time of day lies between two others, the second possibly past the end of the day. */
    private static boolean entre(final long heure, final double de, final double a)
    {
        final double h = Math.floorMod(heure, (long) JOUR);
        return h >= de && h < a || h + JOUR < a;
    }
}
