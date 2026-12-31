package fr.kodistan.interregne.mixin.spellengine;

import fr.kodistan.interregne.client.rpg.barre.BarreSorts;
import net.minecraft.client.Options;
import net.minecraft.client.player.LocalPlayer;
import net.spell_engine.client.input.SpellHotbar;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/**
 * Spell bar keys (docs/rpg-liaison.md, « Touches de la barre de sorts »): Spell Engine gives them by rank in the list, so a
 * shield or a worn relic slid every spell by one; {@link BarreSorts#ranger} gives them by role.
 */
@Mixin(value = SpellHotbar.class, remap = false)
public abstract class BarreSortsTouchesMixin
{
    @Inject(method = "update", at = @At("HEAD"), cancellable = true)
    private void interregne$parRole(final LocalPlayer player, final Options options, final CallbackInfoReturnable<Boolean> cir)
    {
        cir.setReturnValue(BarreSorts.ranger((SpellHotbar) (Object) this, player, options));
    }

    /** Hid the shield from its own slot, because Spell Engine's bar drew it: ours does not. */
    @Inject(method = "isShowingItemUse", at = @At("HEAD"), cancellable = true)
    private void interregne$bouclierASaPlace(final CallbackInfoReturnable<Boolean> cir)
    {
        cir.setReturnValue(false);
    }
}
