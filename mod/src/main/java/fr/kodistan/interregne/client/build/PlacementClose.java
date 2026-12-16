package fr.kodistan.interregne.client.build;

import fr.kodistan.interregne.colony.UniqueHuts;
import org.jetbrains.annotations.Nullable;

/**
 * What the build mode does once « Valider la construction » sent a building (conception tutoriel-1b, 2.7; Duncan's points
 * 2, 3 and 10). Pure rule, without Minecraft: {@code PlacementCloseTest}.
 */
public final class PlacementClose
{
    /** The town hall: MineColonies' founding window answers the order, and closes the mode itself. */
    public static final String TOWN_HALL = "townhall";

    public enum Outcome
    {
        /** The mode closes (once the building shows, or after a short wait without refusal). */
        CLOSE,
        /** The ghost goes back to following the mouse, for the next one: the behaviour before the tutorial. */
        STAY,
        /** The town hall: nothing is armed, the founding window that replaces the mode does the closing. */
        FOUNDING
    }

    private PlacementClose()
    {
    }

    /**
     * @param buildingId       the building just sent ({@code "lumberjack"}), or null for a plan without hut or a path
     * @param tutoStepBuilding the building the tutorial's current step asks to place, or null outside a placing step
     * @param tutoCount        how many of it the step asks for (5 for the habitations, 1 otherwise)
     * @param placedOfType     how many of this building the colony had placed before this one
     */
    public static Outcome after(@Nullable final String buildingId, @Nullable final String tutoStepBuilding, final int tutoCount, final int placedOfType)
    {
        if (buildingId == null || buildingId.isEmpty())
        {
            return Outcome.STAY;
        }
        if (TOWN_HALL.equals(buildingId))
        {
            return Outcome.FOUNDING;
        }
        if (buildingId.equals(tutoStepBuilding))
        {
            // The habitations: the screen stays open between two, and closes with the last one asked
            return placedOfType + 1 < Math.max(1, tutoCount) ? Outcome.STAY : Outcome.CLOSE;
        }
        // Outside the step: a colony has only one of a unique building, there is no next one to place
        return UniqueHuts.isUnique(buildingId) ? Outcome.CLOSE : Outcome.STAY;
    }

    /**
     * The count shown in the build mode while the tutorial asks a series of this building (the five houses), or null:
     * « Habitations : 1 / 5 ».
     *
     * @param nom the building's name, for a series other than the houses
     */
    @Nullable
    public static String serie(@Nullable final String buildingId, final String nom, @Nullable final String tutoStepBuilding, final int tutoCount,
      final int placedOfType)
    {
        if (buildingId == null || !buildingId.equals(tutoStepBuilding) || tutoCount < 2)
        {
            return null;
        }
        final String label = "residence".equals(buildingId) ? "Habitations" : nom;
        return label + " : " + Math.min(placedOfType, tutoCount) + " / " + tutoCount;
    }
}
