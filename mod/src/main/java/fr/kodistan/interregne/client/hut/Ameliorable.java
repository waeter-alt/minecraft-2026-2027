package fr.kodistan.interregne.client.hut;

import com.minecolonies.api.colony.buildings.views.IBuildingView;

/**
 * Whether a building's « Passer au niveau n » button can be pressed now, as its window says it ({@link UpgradeOffer}): the
 * tutorial invites to upgrade only then (tour 1, T7).
 */
public final class Ameliorable
{
    private Ameliorable()
    {
    }

    public static boolean maintenant(final IBuildingView building)
    {
        try
        {
            return UpgradeOffer.of(building).canBuy();
        }
        catch (final RuntimeException e)
        {
            return false;
        }
    }
}
