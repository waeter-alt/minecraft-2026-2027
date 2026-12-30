package fr.kodistan.interregne.mixin;

import fr.kodistan.interregne.deplacement.Deplacement;
import net.minecraft.server.MinecraftServer;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/**
 * Un déplacement qui n'a pas fini de s'écrire finit avant que l'arrêt décharge ses chunks. Pas dans ServerStoppingEvent : un serveur
 * qui plante ne l'envoie pas.
 */
@Mixin(MinecraftServer.class)
public abstract class ArretRetenueMixin
{
    @Inject(method = "stopServer", at = @At("HEAD"))
    private void interregne$finir(final CallbackInfo ci)
    {
        Deplacement.finirAvantArret((MinecraftServer) (Object) this);
    }
}
