package fr.kodistan.interregne.mixin.spellengine;

import fr.kodistan.interregne.client.touches.Touches;
import net.minecraft.client.KeyMapping;
import net.spell_engine.client.gui.HudRenderHelper;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/**
 * The spell bar names each key as the player's keyboard prints it ({@link Touches#nom}): Spell Engine keeps the first letter
 * of each word of the key's name (« Alt » became « A »). Mouse buttons keep its drawings.
 */
@Mixin(value = HudRenderHelper.SpellHotBarWidget.KeyBindingViewModel.class, remap = false)
public abstract class BarreSortsNomsMixin
{
    @Inject(method = "from", at = @At("RETURN"), cancellable = true)
    private static void interregne$noms(final KeyMapping keyBinding, final CallbackInfoReturnable<HudRenderHelper.SpellHotBarWidget.KeyBindingViewModel> cir)
    {
        if (cir.getReturnValue().drawable() == null)
        {
            cir.setReturnValue(new HudRenderHelper.SpellHotBarWidget.KeyBindingViewModel(keyBinding == null || keyBinding.isUnbound() ? "-" : Touches.court(keyBinding, 4), null));
        }
    }
}
