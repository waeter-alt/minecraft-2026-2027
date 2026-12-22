package fr.kodistan.interregne.mixin;

import com.minecolonies.core.colony.buildings.modules.MinerLevelManagementModule;
import com.minecolonies.core.entity.ai.workers.util.MineNode;
import com.minecolonies.core.entity.ai.workers.util.MinerLevel;
import fr.kodistan.interregne.mines.OreSeeker;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Redirect;

/**
 * The next gallery of the mine goes towards the ore chosen in the hut window.
 */
@Mixin(value = MinerLevelManagementModule.class, remap = false)
public abstract class MinerLevelManagementModuleMixin
{
    @Redirect(
      method = "getActiveNode",
      at = @At(value = "INVOKE", target = "Lcom/minecolonies/core/entity/ai/workers/util/MinerLevel;getRandomNode(Lcom/minecolonies/core/entity/ai/workers/util/MineNode;)Lcom/minecolonies/core/entity/ai/workers/util/MineNode;"))
    private MineNode interregne$towardsOre(final MinerLevel level, final MineNode last)
    {
        return OreSeeker.pick(((MinerLevelManagementModule) (Object) this).getBuilding(), level, last);
    }
}
