package fr.kodistan.interregne.client.voix;

/**
 * When the voice mod's own setup guide opens by itself: once per connection, after a moment with nothing on screen, until the
 * player finished or passed it (the mod remembers that in its settings).
 */
final class OuvertureGuide
{
    /** Quiet ticks in a row before it opens: fewer than the tutorial's pauses (60), so it comes before them. */
    static final int CALME = 40;

    private int calme;
    private boolean ouvert;

    /**
     * One tick: whether the guide opens now.
     *
     * @param joignable the voice server answered: a closed port never brings the guide up
     * @param aFaire    the guide was neither finished nor passed
     * @param libre     no screen, no fight, nothing under way
     */
    boolean tick(final boolean joignable, final boolean aFaire, final boolean libre)
    {
        calme = !ouvert && joignable && aFaire && libre ? calme + 1 : 0;
        if (calme < CALME)
        {
            return false;
        }
        calme = 0;
        ouvert = true;
        return true;
    }

    void deconnexion()
    {
        calme = 0;
        ouvert = false;
    }
}
