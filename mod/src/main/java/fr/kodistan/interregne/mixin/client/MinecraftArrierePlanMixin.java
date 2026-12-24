package fr.kodistan.interregne.mixin.client;

import fr.kodistan.interregne.client.dev.ArrierePlan;
import fr.kodistan.interregne.client.dev.BancFps;
import fr.kodistan.interregne.client.dev.JoueurDirect;
import fr.kodistan.interregne.client.dev.JoueurHorloge;
import fr.kodistan.interregne.client.dev.PlayDriver;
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
        // Escape pressed by JoueurDirect's player opens the pause menu, as in a game; never a lost focus
        if (ArrierePlan.ACTIF && !JoueurDirect.toucheEnCours())
        {
            ci.cancel();
        }
    }

    /** JoueurDirect: a hidden window never has the focus, and the screens, the head turn and the held click all ask for it. */
    @Inject(method = "isWindowActive", at = @At("HEAD"), cancellable = true)
    private void interregne$fenetreActive(final CallbackInfoReturnable<Boolean> cir)
    {
        if (JoueurDirect.ACTIF)
        {
            cir.setReturnValue(true);
        }
    }

    @Inject(method = "getFramerateLimit", at = @At("RETURN"), cancellable = true)
    private void interregne$fpsMax(final CallbackInfoReturnable<Integer> cir)
    {
        if (PlayDriver.mesureFps() || BancFps.mesure())
        {
            // 260 is vanilla's « unlimited »: the real frame rate is what is measured
            cir.setReturnValue(260);
        }
        else if (ShaderBench.isMeasuring())
        {
            cir.setReturnValue(ArrierePlan.FPS_MESURE);
        }
        else if (ArrierePlan.ACTIF)
        {
            // A game frozen between two orders of JoueurDirect only needs a few frames to stay alive
            cir.setReturnValue(Math.min(cir.getReturnValue(), JoueurHorloge.figee() ? 10 : ArrierePlan.FPS_MAX));
        }
    }
}
