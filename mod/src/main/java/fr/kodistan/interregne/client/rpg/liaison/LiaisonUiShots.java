package fr.kodistan.interregne.client.rpg.liaison;

import com.minecolonies.api.colony.IColonyView;
import fr.kodistan.interregne.client.dev.UiScenarios;

import java.util.List;

/**
 * UiShot targets whose name starts with {@code liaison} (docs/outils-de-test.md), delegated from UiScenarios. Filled by
 * the lot that owns the screen.
 */
public final class LiaisonUiShots
{
    private LiaisonUiShots()
    {
    }

    /**
     * @param spec the whole spec as typed, lower case ({@code liaison}, {@code liaison-...}, {@code liaison:...})
     */
    public static void targets(final List<UiScenarios.Target> targets, final String spec, final IColonyView colony)
    {
    }
}
