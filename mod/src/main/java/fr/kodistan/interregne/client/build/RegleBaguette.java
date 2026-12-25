package fr.kodistan.interregne.client.build;

import org.jetbrains.annotations.Nullable;

/**
 * Where the build wand opens (Duncan, 2026-12-25): in one's town, not out of it. Everything is refused there anyway, and the
 * view from above flew over a neighbour's town. A player without a town opens it wherever he may look for a spot, or no town
 * would ever be founded.
 */
final class RegleBaguette
{
    /** Building at the edge, the player often stands a few steps out of his land. */
    static final int MARGE = 16;

    /**
     * What the rule looks at.
     *
     * @param admin        in creative
     * @param ville        the name of his town, empty when it is not known here, null without a town
     * @param surSesTerres on land where he may build, {@link #MARGE} included
     * @param distance     blocks to his town's centre, or null when it is not known (another dimension)
     * @param cite         inside the imperial city
     * @param chezAutrui   on another town's land
     * @param fondation    why a town may not be founded here, or null
     */
    record Lieu(boolean admin, @Nullable String ville, boolean surSesTerres, @Nullable Integer distance, boolean cite, boolean chezAutrui,
                @Nullable String fondation)
    {
    }

    private RegleBaguette()
    {
    }

    /** Why the wand stays closed here, with the way out of it, or null when it opens. */
    @Nullable
    static String refus(final Lieu lieu)
    {
        if (lieu.admin() || lieu.surSesTerres())
        {
            return null;
        }
        if (lieu.ville() != null)
        {
            return (lieu.ville().isBlank() ? "Rentre dans ta ville" : "Rentre à " + lieu.ville()) + " pour construire"
                     + (lieu.distance() == null ? "" : " (" + lieu.distance() + " blocs)");
        }
        if (!lieu.cite() && !lieu.chezAutrui())
        {
            return null;
        }
        return lieu.fondation() != null ? lieu.fondation() : lieu.cite() ? "Sors de la cité impériale pour fonder ta ville" : "Éloigne-toi de cette ville pour fonder la tienne";
    }
}
