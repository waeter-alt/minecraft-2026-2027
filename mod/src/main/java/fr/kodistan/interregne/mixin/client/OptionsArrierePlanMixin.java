package fr.kodistan.interregne.mixin.client;

import fr.kodistan.interregne.client.dev.ArrierePlan;
import fr.kodistan.interregne.client.dev.MusicProbe;
import net.minecraft.client.Options;
import net.minecraft.sounds.SoundSource;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/**
 * Background mode: the hidden client is mute (Duncan heard the hens and cats of a check client while using his PC). Only
 * what the sound engine reads is zero, not the stored option: options.txt keeps the player's real volumes, and the next
 * visible client (Duncan's visit) has its sound back.
 */
@Mixin(value = Options.class, remap = false)
public abstract class OptionsArrierePlanMixin
{
    @Inject(method = "getSoundSourceVolume", at = @At("HEAD"), cancellable = true)
    private void interregne$muet(final SoundSource source, final CallbackInfoReturnable<Float> cir)
    {
        if (ArrierePlan.ACTIF)
        {
            if (ArrierePlan.muet())
            {
                cir.setReturnValue(0F);
            }
            else if (source == SoundSource.MASTER)
            {
                cir.setReturnValue(MusicProbe.SILENT);
            }
            else if (source != SoundSource.MUSIC)
            {
                cir.setReturnValue(0F);
            }
        }
    }
}
