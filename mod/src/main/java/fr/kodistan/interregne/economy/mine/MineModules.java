package fr.kodistan.interregne.economy.mine;

import com.minecolonies.api.colony.buildings.registry.BuildingEntry;
import com.minecolonies.api.entity.citizen.Skill;
import com.minecolonies.core.colony.buildings.modules.BuildingModules;
import com.minecolonies.core.colony.buildings.modules.WorkerBuildingModule;
import com.minecolonies.core.colony.buildings.moduleviews.WorkerBuildingModuleView;

/**
 * The mine's building modules. MineColonies numbers every module producer in the order they are built and matches a
 * building's modules between server and client by that number: ours must be built at the same moment on both sides.
 * This class is only touched by the building entry's supplier (the registry event, same order everywhere), never by
 * client code, and makes sure MineColonies' own producers are all numbered first.
 */
final class MineModules
{
    @SuppressWarnings("unused")
    private static final Object MINECOLONIES_FIRST = BuildingModules.STATS_MODULE;

    /**
     * One miner, skills of MineColonies' miner (strength, stamina), works in the rain (the gold is underground).
     */
    static final BuildingEntry.ModuleProducer<WorkerBuildingModule, WorkerBuildingModuleView> WORK = new BuildingEntry.ModuleProducer<>(
      "interregne_mine_couronnes_work",
      () -> new WorkerBuildingModule(MineCouronnes.JOB.get(), Skill.Strength, Skill.Stamina, true, b -> 1),
      () -> WorkerBuildingModuleView::new);

    private MineModules()
    {
    }
}
