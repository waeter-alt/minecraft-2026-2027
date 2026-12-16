package fr.kodistan.interregne.mixin.client;

import net.minecraft.client.Minecraft;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Accessor;

/**
 * {@code JoueurDirect}: the grab of the mouse it fakes sets this, as {@code MouseHandler.grabMouse} does.
 */
@Mixin(value = Minecraft.class, remap = false)
public interface MinecraftJoueurAccess
{
    @Accessor("missTime")
    void interregne$setMissTime(int ticks);
}
