package fr.kodistan.interregne.mixin;

import fr.kodistan.interregne.ecurie.Montures;
import net.minecraft.server.level.ServerPlayer;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Pseudo;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/**
 * The whistle of Icy's Better Horses (its key, its sound, its message) calls the mount of our stables, under our rules.
 */
@Pseudo
@Mixin(targets = "icy.betterhorses.net.HorseManagement", remap = false)
public abstract class MontureSiffletMixin
{
    @Inject(method = "callNearestHorse", at = @At("HEAD"), cancellable = true, require = 0)
    private static void interregne$notreSifflet(final ServerPlayer player, final CallbackInfo ci)
    {
        Montures.siffler(player);
        ci.cancel();
    }
}
