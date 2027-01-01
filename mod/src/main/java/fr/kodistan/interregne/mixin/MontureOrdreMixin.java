package fr.kodistan.interregne.mixin;

import fr.kodistan.interregne.ecurie.MontureEntites;
import net.minecraft.resources.ResourceKey;
import net.minecraft.server.level.ServerPlayer;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Pseudo;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** An order given from the saddle holds once the rider is down ({@link MontureEntites#retenirOrdre}). */
@Pseudo
@Mixin(targets = "icy.betterhorses.net.IcysBetterHorses", remap = false)
public abstract class MontureOrdreMixin
{
    @Inject(method = "handleRadialCommand(Lnet/minecraft/server/level/ServerPlayer;ILnet/minecraft/resources/ResourceKey;Ljava/lang/String;)V",
      at = @At("TAIL"), require = 0)
    private static void interregne$ordreEnSelle(final ServerPlayer player, final int horseId, final ResourceKey<?> command, final String abilityId, final CallbackInfo ci)
    {
        MontureEntites.retenirOrdre(player, horseId);
    }
}
