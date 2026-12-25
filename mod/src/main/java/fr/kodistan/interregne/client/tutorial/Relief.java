package fr.kodistan.interregne.client.tutorial;

/**
 * Whether the player is down in a ravine or a cave, his goal far above: the arrow then points through the rock, and he stayed
 * there until he died. Pure: {@code ReliefTest}.
 */
final class Relief
{
    /** The goal at least this much higher. */
    private static final int PLUS_HAUT = 10;
    /** The ground around at least this much higher: more than a jump or a terrace. */
    private static final int PAROI = 8;

    private Relief()
    {
    }

    /** @param autour the ground's height a few steps away, in every direction */
    static boolean enfonce(final int y, final int but, final int[] autour)
    {
        int parois = 0;
        for (final int each : autour)
        {
            parois += each >= y + PAROI ? 1 : 0;
        }
        // A ravine is open at both ends: not every side
        return but >= y + PLUS_HAUT && parois * 8 >= autour.length * 5;
    }
}
