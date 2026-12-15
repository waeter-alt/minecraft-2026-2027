package fr.kodistan.interregne.mixin.client;

import com.mojang.blaze3d.platform.InputConstants;
import fr.kodistan.interregne.client.dev.JoueurDirect;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/**
 * {@code JoueurDirect}: « is Shift down » reads GLFW live, and a hidden window never gets a key: the keys the driven
 * player holds answer instead (shift-click, Ctrl, the key bindings re-read when the mouse is grabbed).
 */
@Mixin(value = InputConstants.class, remap = false)
public abstract class InputConstantsJoueurMixin
{
    @Inject(method = "isKeyDown", at = @At("HEAD"), cancellable = true)
    private static void interregne$toucheTenue(final long window, final int key, final CallbackInfoReturnable<Boolean> cir)
    {
        if (JoueurDirect.ACTIF)
        {
            cir.setReturnValue(JoueurDirect.tenue(key));
        }
    }
}
