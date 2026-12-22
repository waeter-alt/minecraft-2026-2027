package fr.kodistan.interregne.client.build;

import fr.kodistan.interregne.tutorial.Parcours;

/**
 * The tutorial's offered terraforming gesture as the client reads it, and what the tool's button writes for a price.
 * Without Minecraft, so the rule is tested alone. The server decides for good ({@code Tutorial.terrassementOffert}):
 * this only keeps the button from asking for money the server will not take.
 */
final class TerraOffre
{
    static final String OFFERT = "Offert";

    private TerraOffre()
    {
    }

    /**
     * The server's condition: the tutorial is on for this town, and « terraformation » is open (path traced) and not done.
     * As on the server, a player who skipped the tutorial keeps the offer: it is the town's.
     *
     * @param actif    the tutorial is on and the player's town is in it
     * @param saVille  the tool works on the player's reference town, the one the state speaks of
     */
    static boolean offert(final boolean actif, final boolean saVille, final Parcours.Etat etat)
    {
        final Parcours.Objectif objectif = Parcours.byId(Parcours.TERRAFORMATION);
        return actif && saVille && objectif != null && Parcours.ouvert(objectif, etat);
    }

    /**
     * The figure inside the button: « — » when the zone changes nothing, « Offert » before « gratuit » (creative), the
     * price when it can be paid, else what the player has against what it costs.
     */
    static String figure(final boolean rien, final boolean offert, final boolean gratuit, final long price, final long owned)
    {
        if (rien)
        {
            return "—";
        }
        if (offert)
        {
            return OFFERT;
        }
        if (gratuit)
        {
            return "gratuit";
        }
        return price <= owned ? Long.toString(price) : owned + " / " + price;
    }
}
