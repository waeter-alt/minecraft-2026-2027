package fr.kodistan.interregne.mixin.client;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Pseudo;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/**
 * Diorama offers in the chat to take over the waypoints of a former Xaero map: our map has none.
 */
@Pseudo
@Mixin(targets = "dev.diorama.waypoint.XaeroNotice", remap = false)
public abstract class DioramaAvisXaeroMixin
{
    @Inject(method = "tick", at = @At("HEAD"), cancellable = true, require = 0)
    private static void interregne$sansAvis(final CallbackInfo ci)
    {
        ci.cancel();
    }
}
