package fr.kodistan.interregne.client.dev.arena;

import fr.kodistan.interregne.cite.eglise.PortalStatePayload;
import fr.kodistan.interregne.client.cite.PortalScreen;
import fr.kodistan.interregne.client.dev.UiScenarios;

import java.util.List;

/**
 * UiShot captures of the portal keeper's window as the arena portal sees the arena: {@code portails-preparation} (being
 * placed) and {@code portails-fermee} (closed by an admin); {@code portails} (UiScenarios) shows it open. Nothing is sent
 * to the server.
 */
public final class PortalShots
{
    private PortalShots()
    {
    }

    /** @return whether {@code spec} is one of these targets, which are then added */
    static boolean add(final List<UiScenarios.Target> targets, final String spec)
    {
        switch (spec)
        {
            case "portails-preparation" -> targets.add(new UiScenarios.Target("portails-preparation", 10,
              () -> PortalScreen.openForUiShot(PortalStatePayload.PREPARING)));
            case "portails-fermee" -> targets.add(new UiScenarios.Target("portails-fermee", 10,
              () -> PortalScreen.openForUiShot(PortalStatePayload.CLOSED)));
            default ->
            {
                return false;
            }
        }
        return true;
    }
}
