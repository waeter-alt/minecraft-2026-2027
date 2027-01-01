package fr.kodistan.interregne.mixin.client;

import net.minecraft.client.player.LocalPlayer;
import net.minecraft.world.entity.animal.horse.AbstractHorse;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Pseudo;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/**
 * In the saddle, the horse mod's wheel is about the horse ridden: the mod only looks for one in front of the player, and never
 * finds the mount. On foot the same key casts a spell (docs/rpg-liaison.md).
 */
@Pseudo
@Mixin(targets = "icy.betterhorses.net.IcysBetterHorsesClient", remap = false)
public abstract class MontureMenuMixin
{
    @Inject(method = "bh_lookedAtHorse", at = @At("HEAD"), cancellable = true, require = 0)
    private static void interregne$laMonture(final LocalPlayer player, final CallbackInfoReturnable<AbstractHorse> cir)
    {
        if (player.getVehicle() instanceof AbstractHorse monture)
        {
            cir.setReturnValue(monture);
        }
    }
}
