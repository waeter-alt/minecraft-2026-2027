package fr.kodistan.interregne.mixin;

import com.minecolonies.api.entity.ai.statemachine.states.IAIState;
import com.minecolonies.core.entity.ai.workers.service.EntityAIWorkHealer;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

import static com.minecolonies.api.entity.ai.statemachine.states.AIWorkerState.DECIDE;

/**
 * The hospital cures on its own ({@code ServiceHuts}): the healer opens no patient file and never asks for remedies.
 */
@Mixin(value = EntityAIWorkHealer.class, remap = false)
public abstract class ServiceHealerMixin
{
    @Inject(method = "decide", at = @At("HEAD"), cancellable = true)
    private void interregne$noRequest(final CallbackInfoReturnable<IAIState> cir)
    {
        cir.setReturnValue(DECIDE);
    }
}
