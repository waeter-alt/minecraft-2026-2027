package fr.kodistan.interregne.mixin.client;

import net.minecraft.client.resources.sounds.SoundInstance;
import net.minecraft.client.sounds.ChannelAccess;
import net.minecraft.client.sounds.SoundEngine;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Accessor;

import java.util.Map;

/**
 * Minecraft's own music has no fade of its own in 1.21.1: its volume is turned down on its channel (client/music/VanillaFade).
 */
@Mixin(value = SoundEngine.class, remap = false)
public interface SoundEngineAccessor
{
    @Accessor("instanceToChannel")
    Map<SoundInstance, ChannelAccess.ChannelHandle> interregne$canaux();
}
