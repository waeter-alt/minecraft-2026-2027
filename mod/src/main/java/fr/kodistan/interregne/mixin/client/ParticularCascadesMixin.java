package fr.kodistan.interregne.mixin.client;

import org.spongepowered.asm.mixin.Pseudo;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/**
 * « Cascades: 0 » in the top-left corner comes from the Particular mod: a debug counter it draws only outside a packaged
 * game (FMLLoader.isProduction() false), so on every client started from Gradle, Duncan's « jouer » shortcut and the test
 * clients included. Particular has no setting for it (its config only turns the cascade particles off, not the counter):
 * the line is cut here. Players' packaged games never showed it. Nothing happens when the mod is absent.
 */
@Pseudo
@Mixin(targets = "com.leclowndu93150.particular.NeoForgeClientEvents$ForgeEvents", remap = false)
public abstract class ParticularCascadesMixin
{
    @Inject(method = "onRenderHUD", at = @At("HEAD"), cancellable = true, require = 0)
    private static void interregne$noDebugCounter(final net.neoforged.neoforge.client.event.RenderGuiEvent.Post event, final CallbackInfo ci)
    {
        ci.cancel();
    }
}
