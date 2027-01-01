package fr.kodistan.interregne.mixin.client;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Pseudo;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/**
 * No « press … to set up » in the chat: the guide opens by itself ({@code GuideMicro}). This method does nothing else; the
 * voice mod's errors come from elsewhere and still show.
 */
@Pseudo
@Mixin(targets = "de.maxhenkel.voicechat.gui.onboarding.OnboardingManager", remap = false)
public abstract class AnnonceVoixMixin
{
    @Inject(method = "onConnecting", at = @At("HEAD"), cancellable = true, require = 0)
    private static void interregne$sansAnnonce(final CallbackInfo ci)
    {
        ci.cancel();
    }
}
