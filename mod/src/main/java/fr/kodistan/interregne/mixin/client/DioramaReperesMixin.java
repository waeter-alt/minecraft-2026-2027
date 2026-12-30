package fr.kodistan.interregne.mixin.client;

import net.minecraft.network.chat.Component;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Pseudo;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/**
 * No {@code /diorama waypoint}, and no « add this waypoint » link behind the coordinates written in the chat: our map has no
 * waypoints.
 */
@Pseudo
@Mixin(targets = "dev.diorama.waypoint.WaypointShare", remap = false)
public abstract class DioramaReperesMixin
{
    @Inject(method = "register", at = @At("HEAD"), cancellable = true, require = 0)
    private static void interregne$sansCommande(final CallbackInfo ci)
    {
        ci.cancel();
    }

    @Inject(method = "withAddLink(Lnet/minecraft/network/chat/Component;Z)Lnet/minecraft/network/chat/Component;", at = @At("HEAD"), cancellable = true, require = 0)
    private static void interregne$sansLien(final Component message, final boolean arrive, final CallbackInfoReturnable<Component> cir)
    {
        cir.setReturnValue(message);
    }
}
