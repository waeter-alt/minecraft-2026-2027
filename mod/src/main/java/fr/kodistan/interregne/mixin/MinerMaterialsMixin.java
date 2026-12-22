package fr.kodistan.interregne.mixin;

import com.minecolonies.core.colony.buildings.workerbuildings.BuildingMiner;
import com.minecolonies.core.entity.ai.workers.AbstractEntityAIBasic;
import com.minecolonies.core.entity.ai.workers.AbstractEntityAIStructureWithWorkOrder;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/**
 * The miner lists no material for a gallery before digging it: nothing is asked of the warehouse or the couriers.
 */
@Mixin(value = AbstractEntityAIStructureWithWorkOrder.class, remap = false)
public abstract class MinerMaterialsMixin
{
    @Shadow
    private boolean recalculated;

    @Inject(method = "requestMaterialsState", at = @At("HEAD"), cancellable = true)
    private void interregne$minerRequestsNothing(final CallbackInfo ci)
    {
        if (((AbstractEntityAIBasic<?, ?>) (Object) this).building instanceof BuildingMiner)
        {
            recalculated = true;
            ci.cancel();
        }
    }
}
