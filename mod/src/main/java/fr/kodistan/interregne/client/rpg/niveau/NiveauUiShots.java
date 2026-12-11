package fr.kodistan.interregne.client.rpg.niveau;

import com.minecolonies.api.colony.IColonyView;
import fr.kodistan.interregne.client.dev.UiScenarios;

import java.util.List;

/**
 * UiShot targets whose name starts with {@code niveau} (docs/outils-de-test.md), delegated from UiScenarios. Filled by
 * the lot that owns the screen.
 */
public final class NiveauUiShots
{
    private NiveauUiShots()
    {
    }

    /**
     * @param spec the whole spec as typed, lower case ({@code niveau}, {@code niveau-...}, {@code niveau:...})
     */
    public static void targets(final List<UiScenarios.Target> targets, final String spec, final IColonyView colony)
    {
    }
}
