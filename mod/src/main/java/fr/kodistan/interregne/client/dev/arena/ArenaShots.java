package fr.kodistan.interregne.client.dev.arena;

import fr.kodistan.interregne.client.dev.UiScenarios;

import java.util.List;

/**
 * The UiShot captures of the PvP mode, one file per feature (docs/oneshot/mode-pvp-conception.md, 16): each feature
 * adds its targets in its own file, none edits {@link UiScenarios}.
 */
public final class ArenaShots
{
    private ArenaShots()
    {
    }

    /**
     * @param spec the whole spec, lower case ({@code arene-hud}, {@code arene-guichet}…)
     * @return whether a feature knew the spec and added its targets
     */
    public static boolean add(final List<UiScenarios.Target> targets, final String spec)
    {
        return HudShots.add(targets, spec)
          || KitShots.add(targets, spec)
          || PickupShots.add(targets, spec)
          || BatShots.add(targets, spec)
          || ReinforcementShots.add(targets, spec)
          || AirdropShots.add(targets, spec)
          || SafeZoneShots.add(targets, spec)
          || ObjectiveShots.add(targets, spec)
          || CommonShots.add(targets, spec)
          || TrapShots.add(targets, spec)
          || ModelShots.add(targets, spec);
    }
}
