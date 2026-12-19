package fr.kodistan.interregne.mixin;

import fr.kodistan.interregne.ecurie.Montures;
import net.minecraft.world.entity.animal.horse.AbstractHorse;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Pseudo;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/**
 * The Friesian's rearing pushes nobody back in an arena or an assault.
 */
@Pseudo
@Mixin(targets = "icy.betterhorses.net.feature.breed.FriesianPresence", remap = false)
public abstract class MontureCabrageMixin
{
    @Inject(method = "dressage", at = @At("HEAD"), cancellable = true, require = 0)
    private void interregne$pasAuCombat(final AbstractHorse horse, final CallbackInfoReturnable<Boolean> cir)
    {
        if (Montures.enCombat(horse.getControllingPassenger()))
        {
            cir.setReturnValue(false);
        }
    }
}
