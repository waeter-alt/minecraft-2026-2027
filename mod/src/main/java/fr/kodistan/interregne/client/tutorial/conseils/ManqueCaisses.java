package fr.kodistan.interregne.client.tutorial.conseils;

/**
 * Whether the town has no crate to sell, as « Vends une caisse » needs it. Pure. The server counts the crates of the
 * warehouse every 5 s and says zero while the warehouse is not loaded, far from the town: a zero only counts once it has
 * lasted near the town, so the card does not switch back and forth between two tasks.
 */
public final class ManqueCaisses
{
    /** More than the time between two counts of the server. */
    public static final long DELAI_MS = 6_000;

    private boolean manque;
    private long depuis = -1;

    /**
     * @param caisses the crates in the warehouse as last counted
     * @param loin    the player is far from his town: the count means nothing, the last answer holds
     */
    public boolean lire(final int caisses, final boolean loin, final long maintenant)
    {
        if (caisses > 0)
        {
            oublier();
        }
        else if (loin)
        {
            depuis = -1;
        }
        else
        {
            depuis = depuis < 0 ? maintenant : depuis;
            manque |= maintenant - depuis >= DELAI_MS;
        }
        return manque;
    }

    public void oublier()
    {
        manque = false;
        depuis = -1;
    }
}
