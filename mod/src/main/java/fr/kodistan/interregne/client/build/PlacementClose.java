package fr.kodistan.interregne.client.build;

import fr.kodistan.interregne.colony.UniqueHuts;
import org.jetbrains.annotations.Nullable;

import java.util.List;
import java.util.function.BooleanSupplier;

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

    /**
     * Whether the tutorial waits for the town's first decoration (objective open, action not done yet). Set by
     * {@code client/ui/FermetureEtape} at login: this class stays without Minecraft.
     */
    public static BooleanSupplier decorationDemandee = () -> false;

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
        return after(buildingId, tutoStepBuilding, tutoCount, placedOfType, decorationDemandee.getAsBoolean());
    }

    /**
     * @param decoration whether the tutorial waits for the town's first decoration: a plan without hut then closes the
     *                   mode, the player has nothing left to do there for the step (Duncan's window rule, tuto-interface)
     */
    public static Outcome after(@Nullable final String buildingId, @Nullable final String tutoStepBuilding, final int tutoCount, final int placedOfType,
      final boolean decoration)
    {
        if (buildingId == null || buildingId.isEmpty())
        {
            // Outside that step, decorations are placed in a row as before
            return decoration ? Outcome.CLOSE : Outcome.STAY;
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

    /**
     * The dock's line while the ghost follows the mouse in a series already begun: « Encore 4 : clique pour poser », or null.
     */
    @Nullable
    public static String dock(@Nullable final String buildingId, @Nullable final String tutoStepBuilding, final int tutoCount, final int placedOfType)
    {
        if (buildingId == null || !buildingId.equals(tutoStepBuilding) || tutoCount < 2 || placedOfType < 1 || placedOfType >= tutoCount)
        {
            return null;
        }
        final int reste = tutoCount - placedOfType;
        return (reste == 1 ? "Encore une" : "Encore " + reste) + " : clique pour poser";
    }

    /** Past this many blocks from the nearest finished building of the town, the sheet warns of the walk. */
    public static final int LOIN = 40;

    /**
     * « Loin de ta ville : 45 blocs » when the ghost's footprint stands more than {@link #LOIN} blocks from the nearest
     * finished building (flat distance from the footprint's edge, rounded to 5), or null: advice only, the spot is not
     * refused (naif-3, 142). Measured from the town hall alone, it warned beside the warehouse (naif-5b, 050, 084, 113).
     *
     * @param box   the footprint, {@code minX, minZ, maxX, maxZ}
     * @param huts  the finished buildings' hut blocks, {@code x, z} each
     */
    @Nullable
    public static String loin(final int[] box, final List<int[]> huts)
    {
        if (huts.isEmpty())
        {
            return null;
        }
        double best = Double.MAX_VALUE;
        for (final int[] hut : huts)
        {
            final double dx = Math.max(0, Math.max(box[0] - hut[0], hut[0] - box[2]));
            final double dz = Math.max(0, Math.max(box[1] - hut[1], hut[1] - box[3]));
            best = Math.min(best, Math.sqrt(dx * dx + dz * dz));
        }
        return best <= LOIN ? null : "Loin de ta ville : " + Math.round(best / 5) * 5 + " blocs";
    }
}
