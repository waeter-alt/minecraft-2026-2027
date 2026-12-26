package fr.kodistan.interregne.mixin.client;

import com.minecolonies.core.client.gui.WindowSupplies;
import fr.kodistan.interregne.client.build.BuildMode;
import fr.kodistan.interregne.client.catalogue.ChoixStyle;
import fr.kodistan.interregne.client.catalogue.StylePacks;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/**
 * The starting camp and ship read their plan in the style the player chose, not in the one Structurize drew at the start of
 * the game. Nothing is read before he has chosen: the plan, arriving under the gallery, would be kept for the camp placed next.
 */
@Mixin(value = WindowSupplies.class, remap = false)
public abstract class WindowSuppliesMixin
{
    @Inject(method = "loadBlueprint", at = @At("HEAD"), cancellable = true)
    private void interregne$styleChoisi(final CallbackInfo ci)
    {
        if (ChoixStyle.doitChoisir())
        {
            ci.cancel();
        }
        else if (!BuildMode.changeDeStyle())
        {
            StylePacks.ensureOfferedSelection();
        }
    }
}
