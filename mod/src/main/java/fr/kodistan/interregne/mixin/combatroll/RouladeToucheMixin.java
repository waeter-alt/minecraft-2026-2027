package fr.kodistan.interregne.mixin.combatroll;

import fr.kodistan.interregne.client.touches.Touches;
import net.combat_roll.client.Keybindings;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/** The roll's icon names its key: Combat Roll keeps the first letter of each word, and « Alt » became « A », a spell's key. */
@Mixin(targets = "net.combat_roll.client.gui.HudRenderHelper$ViewModel", remap = false)
public abstract class RouladeToucheMixin
{
    @Inject(method = "acronym", at = @At("HEAD"), cancellable = true)
    private static void interregne$nom(final String phrase, final int longueur, final CallbackInfoReturnable<String> cir)
    {
        cir.setReturnValue(Keybindings.roll.isUnbound() ? "-" : Touches.court(Keybindings.roll, 5));
    }
}
