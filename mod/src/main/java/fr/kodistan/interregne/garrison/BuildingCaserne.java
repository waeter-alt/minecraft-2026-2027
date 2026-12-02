package fr.kodistan.interregne.garrison;

import com.minecolonies.api.colony.IColony;
import com.minecolonies.api.colony.IColonyView;
import com.minecolonies.core.colony.buildings.AbstractBuildingGuards;
import net.minecraft.core.BlockPos;
import net.minecraft.core.HolderLookup;
import net.minecraft.nbt.CompoundTag;
import org.jetbrains.annotations.NotNull;

/**
 * The barracks as one guard building, put in place of MineColonies' {@code BuildingBarracks} for {@code minecolonies:barracks}
 * by {@code BuildingEntryMixin}. MineColonies' barracks only spawned tower buildings, which held the guards; a guard's AI drops
 * its job unless its workplace is an {@link AbstractBuildingGuards}, so the barracks has to be one to house them. Its places
 * ({@link Caserne#places}) are set in {@code WorkerBuildingModuleMixin}.
 */
public class BuildingCaserne extends AbstractBuildingGuards
{
    public BuildingCaserne(@NotNull final IColony colony, final BlockPos pos)
    {
        super(colony, pos);
    }

    @NotNull
    @Override
    public String getSchematicName()
    {
        return Caserne.ID;
    }

    @Override
    public int getMaxBuildingLevel()
    {
        return 5;
    }

    @Override
    public int getClaimRadius(final int newLevel)
    {
        return Caserne.claimRadius(newLevel);
    }

    @Override
    public void onDestroyed()
    {
        super.onDestroyed();
        colony.getBuildingManager().guardBuildingChangedAt(this, 0);
    }

    @Override
    public void onUpgradeComplete(final int newLevel)
    {
        super.onUpgradeComplete(newLevel);
        colony.getBuildingManager().guardBuildingChangedAt(this, newLevel);
    }

    @Override
    public boolean requiresManualTarget()
    {
        // As the guard tower: patrol round the barracks unless the player has set patrol points
        return (patrolTargets == null || patrolTargets.isEmpty() || tempNextPatrolPoint != null || !shallPatrolManually()) && tempNextPatrolPoint == null;
    }

    @Override
    public void deserializeNBT(@NotNull final HolderLookup.Provider provider, final CompoundTag compound)
    {
        super.deserializeNBT(provider, compound);
        // A barracks saved before it was a guard building has no guard position: null would crash the next save
        if (getGuardPos() == null)
        {
            setGuardPos(getID());
        }
    }

    public static class View extends AbstractBuildingGuards.View
    {
        public View(final IColonyView colony, @NotNull final BlockPos pos)
        {
            super(colony, pos);
        }
    }
}
