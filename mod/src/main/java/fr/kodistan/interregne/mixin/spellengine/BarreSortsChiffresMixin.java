package fr.kodistan.interregne.mixin.spellengine;

import net.minecraft.client.KeyMapping;
import net.minecraft.client.Minecraft;
import net.spell_engine.client.gui.HudRenderHelper;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/**
 * The spell bar writes the hotbar keys as digits: Spell Engine prints the key's own name, which on an AZERTY keyboard is
 * « & », « É », « " »… instead of 1, 2, 3.
 */
@Mixin(value = HudRenderHelper.SpellHotBarWidget.KeyBindingViewModel.class, remap = false)
public abstract class BarreSortsChiffresMixin
{
    @Inject(method = "from", at = @At("HEAD"), cancellable = true)
    private static void interregne$chiffres(final KeyMapping keyBinding, final CallbackInfoReturnable<HudRenderHelper.SpellHotBarWidget.KeyBindingViewModel> cir)
    {
        if (keyBinding == null)
        {
            return;
        }
        final KeyMapping[] slots = Minecraft.getInstance().options.keyHotbarSlots;
        for (int i = 0; i < slots.length; i++)
        {
            if (slots[i] == keyBinding)
            {
                cir.setReturnValue(new HudRenderHelper.SpellHotBarWidget.KeyBindingViewModel(String.valueOf(i + 1), null));
                return;
            }
        }
    }
}
