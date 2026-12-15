package fr.kodistan.interregne.mixin.spellengine;

import fr.kodistan.interregne.rpg.liaison.LiaisonServeur;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.player.Player;
import net.spell_engine.spellbinding.SpellBindingScreenHandler;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/**
 * Couronnes check before Spell Engine binds a spell (docs/rpg-liaison.md, « Prix »): a player short of the price is
 * refused, otherwise the price is remembered for LiaisonServeur to take once the spell is bound. At the head, because
 * Spell Engine consumes the scroll during the binding.
 */
@Mixin(value = SpellBindingScreenHandler.class, remap = false)
public abstract class SpellBindingClickMixin
{
    @Inject(method = "clickMenuButton", at = @At("HEAD"), cancellable = true)
    private void interregne$prixEnCouronnes(final Player player, final int id, final CallbackInfoReturnable<Boolean> cir)
    {
        if (player instanceof ServerPlayer serverPlayer && !LiaisonServeur.avantClic((SpellBindingScreenHandler) (Object) this, serverPlayer, id))
        {
            cir.setReturnValue(false);
        }
    }
}
