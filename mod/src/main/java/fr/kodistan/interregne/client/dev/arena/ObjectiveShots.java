package fr.kodistan.interregne.client.dev.arena;

import fr.kodistan.interregne.client.dev.UiScenarios;

import java.util.List;

/**
 * UiShot captures of the objectives (arene-objectif-zone, arene-objectif-porteur). Empty until its task adds its targets here, never in {@link UiScenarios}.
 */
public final class ObjectiveShots
{
    private ObjectiveShots()
    {
    }

    /** @return whether {@code spec} is one of this feature's targets, which are then added */
    static boolean add(final List<UiScenarios.Target> targets, final String spec)
    {
        return false;
    }
}
