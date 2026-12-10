package fr.kodistan.interregne.mixin.client;

import fr.kodistan.interregne.client.dev.ArrierePlan;
import fr.kodistan.interregne.client.dev.ShaderBench;
import net.minecraft.client.Minecraft;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/**
 * Background mode: a hidden window never has the focus, so the game would pause itself (pause menu in every capture),
 * and with no visible window to throttle it the frame rate would run unbounded beside Duncan's own game.
 */
@Mixin(value = Minecraft.class, remap = false)
public abstract class MinecraftArrierePlanMixin
{
    @Inject(method = "pauseGame", at = @At("HEAD"), cancellable = true)
    private void interregne$pasDePause(final boolean pauseOnly, final CallbackInfo ci)
    {
        if (ArrierePlan.ACTIF)
        {
            ci.cancel();
        }
    }

    @Inject(method = "getFramerateLimit", at = @At("RETURN"), cancellable = true)
    private void interregne$fpsMax(final CallbackInfoReturnable<Integer> cir)
    {
        if (ShaderBench.isMeasuring())
        {
            cir.setReturnValue(ArrierePlan.FPS_MESURE);
        }
        else if (ArrierePlan.ACTIF)
        {
            cir.setReturnValue(Math.min(cir.getReturnValue(), ArrierePlan.FPS_MAX));
        }
    }
}
