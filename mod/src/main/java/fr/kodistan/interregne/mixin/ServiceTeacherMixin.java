package fr.kodistan.interregne.mixin;

import com.minecolonies.api.entity.ai.statemachine.states.IAIState;
import com.minecolonies.core.entity.ai.workers.education.EntityAIWorkTeacher;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

import static com.minecolonies.api.entity.ai.statemachine.states.AIWorkerState.START_WORKING;

/**
 * The school gives its XP bonus on its own ({@code ServiceHuts}): the teacher never asks for paper.
 */
@Mixin(value = EntityAIWorkTeacher.class, remap = false)
public abstract class ServiceTeacherMixin
{
    @Inject(method = "decide", at = @At("HEAD"), cancellable = true)
    private void interregne$noRequest(final CallbackInfoReturnable<IAIState> cir)
    {
        cir.setReturnValue(START_WORKING);
    }
}
