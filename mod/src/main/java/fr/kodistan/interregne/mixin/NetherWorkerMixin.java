package fr.kodistan.interregne.mixin;

import com.minecolonies.api.entity.ai.statemachine.states.AIWorkerState;
import com.minecolonies.api.entity.ai.statemachine.states.IAIState;
import com.minecolonies.core.entity.ai.workers.AbstractEntityAIBasic;
import com.minecolonies.core.entity.ai.workers.production.EntityAIWorkNether;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/**
 * The Nether mine's trips are ours ({@code mines/NetherExpeditions}): MineColonies' worker no longer plans its own, nor
 * asks for food, armour or recipe materials. It waits at its hut until « Partir » is pressed.
 */
@Mixin(value = EntityAIWorkNether.class, remap = false)
public abstract class NetherWorkerMixin
{
    @Inject(method = "decide", at = @At("HEAD"), cancellable = true)
    private void interregne$waitForDeparture(final CallbackInfoReturnable<IAIState> cir)
    {
        ((AbstractEntityAIBasic<?, ?>) (Object) this).setDelay(100);
        cir.setReturnValue(AIWorkerState.IDLE);
    }
}
