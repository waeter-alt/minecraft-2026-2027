package fr.kodistan.interregne.mixin.client;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Pseudo;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/**
 * No announcement of {@code /partagerpacks} at each connection: this method does nothing else, and the command stays.
 */
@Pseudo
@Mixin(targets = "fr.kodistan.packs.ClientPackSharing", remap = false)
public abstract class AnnoncePacksMixin
{
    @Inject(method = "onLogin", at = @At("HEAD"), cancellable = true, require = 0)
    private static void interregne$sansAnnonce(final CallbackInfo ci)
    {
        ci.cancel();
    }
}
