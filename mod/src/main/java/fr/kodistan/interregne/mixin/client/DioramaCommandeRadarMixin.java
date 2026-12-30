package fr.kodistan.interregne.mixin.client;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Pseudo;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/**
 * No {@code /diorama radar}: there is no radar.
 */
@Pseudo
@Mixin(targets = "dev.diorama.serverapi.RadarCommand", remap = false)
public abstract class DioramaCommandeRadarMixin
{
    @Inject(method = "register", at = @At("HEAD"), cancellable = true, require = 0)
    private static void interregne$sansCommande(final CallbackInfo ci)
    {
        ci.cancel();
    }
}
