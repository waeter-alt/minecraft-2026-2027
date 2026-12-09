package fr.kodistan.interregne.cite.jeux;

/**
 * The blinking of the casino's sign bulbs: every bulb switches every 10 ticks, and bulbs of the two phases are never lit
 * together, so a frame of alternating phases chases around the sign. Computed at display time only.
 */
public final class Ampoules
{
    /** Ticks a bulb stays lit, then dark. */
    public static final int DEMI_PERIODE = 10;

    private Ampoules()
    {
    }

    public static boolean allumee(final long gameTime, final boolean phase)
    {
        return Math.floorMod(Math.floorDiv(gameTime, DEMI_PERIODE) + (phase ? 1 : 0), 2) == 0;
    }
}
