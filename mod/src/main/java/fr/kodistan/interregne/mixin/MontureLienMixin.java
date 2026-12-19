package fr.kodistan.interregne.mixin;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Pseudo;
import org.spongepowered.asm.mixin.injection.Constant;
import org.spongepowered.asm.mixin.injection.ModifyConstant;

/**
 * Icy's Better Horses gives 15 % more speed and jump per step of bond, +75 % at the top: a ridden horse would leave the breeds'
 * differences behind. Five steps of 3 % instead, +15 % at the top.
 */
@Pseudo
@Mixin(targets = "icy.betterhorses.net.BhHorseTraits", remap = false)
public abstract class MontureLienMixin
{
    @ModifyConstant(method = "applyBondAttributes", constant = @Constant(doubleValue = 0.15), require = 0)
    private static double interregne$lienPlafonne(final double pas)
    {
        return 0.03;
    }
}
