package fr.kodistan.interregne.mixin.client;

import fr.kodistan.interregne.client.build.BuildMode;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Pseudo;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/**
 * Distant Horizons melts the game's own blocks into its distant picture, by their distance from the camera: whatever the
 * game drew past it is painted over, which hides the ghost of the build mode seen from high up. No fade while the mode is
 * on. The setting (vanillaFadeMode) is not in its API; without this method the ghost only fades again.
 */
@Pseudo
@Mixin(targets = "com.seibel.distanthorizons.core.api.internal.ClientApi", remap = false)
public abstract class DistantHorizonsFonduMixin
{
    @Inject(method = "renderFadePass", at = @At("HEAD"), cancellable = true, require = 0)
    private void interregne$sansFondu(final CallbackInfo ci)
    {
        if (BuildMode.active())
        {
            ci.cancel();
        }
    }
}
