package fr.kodistan.interregne.mixin;

import com.minecolonies.api.entity.ai.statemachine.states.IAIState;
import com.minecolonies.core.entity.ai.workers.production.agriculture.EntityAIWorkComposter;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

import static com.minecolonies.api.entity.ai.statemachine.states.AIWorkerState.START_WORKING;

/**
 * The composter works on its own ({@code ServiceHuts}): his barrels are scenery, never filled, so he never asks for compostables.
 */
@Mixin(value = EntityAIWorkComposter.class, remap = false)
public abstract class ServiceComposterMixin
{
    @Inject(method = "decideWhatToDo", at = @At("HEAD"), cancellable = true)
    private void interregne$noRequest(final CallbackInfoReturnable<IAIState> cir)
    {
        cir.setReturnValue(START_WORKING);
    }
}
