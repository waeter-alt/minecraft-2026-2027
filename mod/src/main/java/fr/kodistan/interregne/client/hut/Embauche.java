package fr.kodistan.interregne.client.hut;

import com.minecolonies.api.colony.IColonyView;

/**
 * Whether anyone is left to hire: a building without a worker is not the player's mistake while everyone has a trade.
 */
final class Embauche
{
    private Embauche()
    {
    }

    static boolean personneLibre(final IColonyView colony)
    {
        return colony.getCitizens().values().stream().noneMatch(citizen -> !citizen.isChild() && (citizen.getJob() == null || citizen.getJob().isEmpty()));
    }
}
