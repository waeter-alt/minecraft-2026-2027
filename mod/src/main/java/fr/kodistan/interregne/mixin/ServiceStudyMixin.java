package fr.kodistan.interregne.mixin;

import com.minecolonies.api.entity.ai.statemachine.states.IAIState;
import com.minecolonies.core.entity.ai.workers.education.EntityAIStudy;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

import static com.minecolonies.api.entity.ai.statemachine.states.AIWorkerState.START_WORKING;

/**
 * The library gives its XP bonus on its own ({@code ServiceHuts}): its students never ask for study items.
 */
@Mixin(value = EntityAIStudy.class, remap = false)
public abstract class ServiceStudyMixin
{
    @Inject(method = "study", at = @At("HEAD"), cancellable = true)
    private void interregne$noRequest(final CallbackInfoReturnable<IAIState> cir)
    {
        cir.setReturnValue(START_WORKING);
    }
}
