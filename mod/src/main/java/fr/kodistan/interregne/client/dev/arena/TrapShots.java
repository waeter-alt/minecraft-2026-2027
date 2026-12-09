package fr.kodistan.interregne.client.dev.arena;

import fr.kodistan.interregne.client.dev.UiScenarios;

import java.util.List;

/**
 * UiShot captures of the traps and consoles. Empty until its task adds its targets here, never in {@link UiScenarios}.
 */
public final class TrapShots
{
    private TrapShots()
    {
    }

    /** @return whether {@code spec} is one of this feature's targets, which are then added */
    static boolean add(final List<UiScenarios.Target> targets, final String spec)
    {
        return false;
    }
}
