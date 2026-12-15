package fr.kodistan.interregne.client.dev.arena;

import fr.kodistan.interregne.client.arena.ArenaKitScreen;
import fr.kodistan.interregne.client.dev.UiScenarios;
import fr.kodistan.interregne.network.ArenaKitsPayload;

import java.util.List;

/**
 * UiShot captures of the kits (T7): {@code arene-guichet} (the counter, enough Influence for the kits at 30, a kit
 * equipped and one bought), {@code arene-guichet-pauvre} (12 Influence, every paid kit grey with « 12/30 » in red, a
 * long kit name) and {@code arene-guichet-reapparition} (the menu from the respawn screen, its countdown). Nothing is
 * sent to the server.
 */
public final class KitShots
{
    private KitShots()
    {
    }

    /** @return whether {@code spec} is one of this feature's targets, which are then added */
    static boolean add(final List<UiScenarios.Target> targets, final String spec)
    {
        switch (spec)
        {
            case "arene-guichet" -> targets.add(new UiScenarios.Target("arene-guichet", 10,
              () -> ArenaKitScreen.openDemo(ArenaKitsPayload.Context.VENDOR, false, null)));
            case "arene-guichet-pauvre" -> targets.add(new UiScenarios.Target("arene-guichet-pauvre", 10,
              () -> ArenaKitScreen.openDemo(ArenaKitsPayload.Context.VENDOR, true, null)));
            case "arene-guichet-reapparition" -> targets.add(new UiScenarios.Target("arene-guichet-reapparition", 10,
              () -> ArenaKitScreen.openDemo(ArenaKitsPayload.Context.RESPAWN, false, null)));
            default ->
            {
                return false;
            }
        }
        return true;
    }
}
