package fr.kodistan.interregne.colony;

import fr.kodistan.interregne.garrison.Caserne;
import org.jetbrains.annotations.Nullable;

import java.nio.file.Path;

/**
 * Every blueprint of a style pack that we serve from our jar instead: the merged barracks, then the farms with their field.
 */
public final class BlueprintOverrides
{
    private BlueprintOverrides()
    {
    }

    /**
     * Our resource to read in place of this pack file, or null to read the pack's own.
     */
    @Nullable
    public static String override(final Path path)
    {
        final String barracks = Caserne.override(path);
        return barracks != null ? barracks : FarmPlans.override(path);
    }
}
