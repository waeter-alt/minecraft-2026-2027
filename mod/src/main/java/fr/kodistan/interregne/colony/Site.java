package fr.kodistan.interregne.colony;

import com.minecolonies.api.colony.buildings.IBuilding;
import org.jetbrains.annotations.Nullable;

/**
 * A timed, animated colony work (construction or demolition) run by {@link ConstructionManager}.
 */
interface Site
{
    /**
     * Opening effects, called once when the site is registered.
     */
    void start();

    /**
     * Advance one server tick.
     *
     * @return true once the work is over and the site can be dropped.
     */
    boolean tick();

    /**
     * Complete the work at once, used when the server stops so nothing is left half done.
     */
    void finishNow();

    /**
     * The building this site works on, or null for a decoration.
     */
    @Nullable
    IBuilding building();

    /**
     * The level the building will have once done: 0 for a demolition, its own level for a repair.
     */
    int targetLevel();

    /**
     * The town this site works for when it has no building (a wall: the town's center), null otherwise. What /admin
     * lists under a town besides its buildings.
     */
    @Nullable
    default net.minecraft.core.BlockPos home()
    {
        return null;
    }

    /** Where the site stands, the id /admin finishes it by. */
    net.minecraft.core.BlockPos anchor();

    /** The ground its plan covers, null when it only knows its anchor (a road, a wall). */
    @Nullable
    default net.minecraft.world.level.levelgen.structure.BoundingBox emprise()
    {
        return null;
    }

    /** Whether what stood here is the work's own: come loose while it runs, it does not fall as an item for anyone to pick up. */
    default boolean sien(final net.minecraft.core.BlockPos pos)
    {
        final net.minecraft.world.level.levelgen.structure.BoundingBox emprise = emprise();
        return emprise != null && emprise.isInside(pos);
    }

    /** How far it is, 0 to 1. */
    float progress();

    /** Ticks until it is done, -1 when it cannot tell. */
    default int ticksLeft()
    {
        return -1;
    }
}
