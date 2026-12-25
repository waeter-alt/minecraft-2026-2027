package fr.kodistan.interregne.tutorial;

/**
 * Which slot of the hotbar a sword handed to the player takes. In the bag of a full hotbar, it was never found. Pure:
 * {@code PlaceDansLaBarreTest}.
 */
final class PlaceDansLaBarre
{
    static final int VIDE = 0;
    /** A sword worth less than the one given. */
    static final int MOINS_BONNE = 1;
    static final int DIVERS = 2;
    /** A tool, food. */
    static final int UTILE = 3;
    static final int INTOUCHABLE = 4;

    private PlaceDansLaBarre()
    {
    }

    /** The first slot of what is missed the least, or -1 when none may be moved. */
    static int pour(final int[] rangs)
    {
        int mieux = -1;
        for (int i = 0; i < rangs.length; i++)
        {
            if (rangs[i] < INTOUCHABLE && (mieux < 0 || rangs[i] < rangs[mieux]))
            {
                mieux = i;
            }
        }
        return mieux;
    }
}
