package fr.kodistan.interregne.mixin.client;

import net.minecraft.client.sounds.SoundEngine;
import net.minecraft.client.sounds.SoundManager;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Accessor;

@Mixin(value = SoundManager.class, remap = false)
public interface SoundManagerAccessor
{
    @Accessor("soundEngine")
    SoundEngine interregne$moteur();
}
