package fr.kodistan.interregne.mixin;

import fr.kodistan.interregne.ecurie.Montures;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.LivingEntity;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Pseudo;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/**
 * The Andalusian's second chance saves nobody in an arena or an assault.
 */
@Pseudo
@Mixin(targets = "icy.betterhorses.net.BhSecondChance", remap = false)
public abstract class MontureSecondeChanceMixin
{
    @Inject(method = "intercept", at = @At("HEAD"), cancellable = true, require = 0)
    private static void interregne$pasAuCombat(final ServerLevel level, final LivingEntity rider, final DamageSource source, final float amount,
      final CallbackInfoReturnable<Boolean> cir)
    {
        if (Montures.enCombat(rider))
        {
            cir.setReturnValue(false);
        }
    }
}
