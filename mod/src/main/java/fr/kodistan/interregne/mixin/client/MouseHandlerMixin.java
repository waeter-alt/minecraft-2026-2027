package fr.kodistan.interregne.mixin.client;

import fr.kodistan.interregne.client.dev.ArrierePlan;
import fr.kodistan.interregne.client.dev.DevOverrides;
import fr.kodistan.interregne.client.dev.JoueurDirect;
import net.minecraft.client.Minecraft;
import net.minecraft.client.MouseHandler;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/**
 * Dev captures only: while {@link DevOverrides#hover} is set, every screen (ours and MineColonies') sees the mouse
 * there, so a capture never shows a stray hover from wherever the real cursor sits. In background mode
 * ({@link ArrierePlan}) the mouse is never grabbed: the cursor stays Duncan's, never locked to the test window.
 */
@Mixin(value = MouseHandler.class, remap = false)
public abstract class MouseHandlerMixin
{
    @Inject(method = "xpos", at = @At("HEAD"), cancellable = true)
    private void interregne$devX(final CallbackInfoReturnable<Double> cir)
    {
        final int[] hover = DevOverrides.hover;
        if (hover != null)
        {
            cir.setReturnValue(hover[0] * Minecraft.getInstance().getWindow().getGuiScale());
        }
    }

    @Inject(method = "ypos", at = @At("HEAD"), cancellable = true)
    private void interregne$devY(final CallbackInfoReturnable<Double> cir)
    {
        final int[] hover = DevOverrides.hover;
        if (hover != null)
        {
            cir.setReturnValue(hover[1] * Minecraft.getInstance().getWindow().getGuiScale());
        }
    }

    @Inject(method = "grabMouse", at = @At("HEAD"), cancellable = true)
    private void interregne$jamaisCapturee(final CallbackInfo ci)
    {
        if (JoueurDirect.ACTIF)
        {
            // The driven player's grab is faked (no GLFW cursor mode): the head turns and the click holds as in a game
            ci.cancel();
            JoueurDirect.capturerSouris((MouseHandler) (Object) this);
        }
        else if (ArrierePlan.ACTIF)
        {
            ci.cancel();
        }
    }

    @Inject(method = "releaseMouse", at = @At("HEAD"), cancellable = true)
    private void interregne$relacheeSansGlfw(final CallbackInfo ci)
    {
        if (JoueurDirect.ACTIF)
        {
            ci.cancel();
            JoueurDirect.relacherSouris((MouseHandler) (Object) this);
        }
    }
}
