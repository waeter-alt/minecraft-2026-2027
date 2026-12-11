package fr.kodistan.interregne.mixin.spellengine;

import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import net.spell_engine.spellbinding.SpellBinding;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

import java.util.List;

/**
 * Spell Binding Table offers without vanilla costs (docs/rpg-liaison.md): no spell book creation from a vanilla book,
 * whatever Spell Engine's config says, and no levels, level requirement, lapis or bookshelves for any bound spell. The
 * price is in Couronnes instead, checked by SpellBindingClickMixin and paid by LiaisonServeur.
 */
@Mixin(value = SpellBinding.class, remap = false)
public abstract class SpellBindingOffersMixin
{
    @Inject(method = "offersFor", at = @At("RETURN"), cancellable = true)
    private static void interregne$offresSansCoutVanilla(final Level world, final boolean creative, final ItemStack itemStack, final ItemStack consumableStack,
      final int libraryPower, final CallbackInfoReturnable<SpellBinding.OfferResult> cir)
    {
        final SpellBinding.OfferResult resultat = cir.getReturnValue();
        if (resultat == null)
        {
            return;
        }
        if (resultat.mode() == SpellBinding.Mode.BOOK)
        {
            cir.setReturnValue(new SpellBinding.OfferResult(SpellBinding.Mode.BOOK, List.of()));
            return;
        }
        final List<SpellBinding.Offer> offres = resultat.offers().stream()
          .map(offre -> new SpellBinding.Offer(offre.id(), 0, 0, 0, true))
          .toList();
        cir.setReturnValue(new SpellBinding.OfferResult(resultat.mode(), offres));
    }
}
