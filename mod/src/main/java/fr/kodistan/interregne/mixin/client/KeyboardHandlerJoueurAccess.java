package fr.kodistan.interregne.mixin.client;

import net.minecraft.client.KeyboardHandler;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Invoker;

/**
 * {@code JoueurDirect}: the GLFW character callback (keyPress, the key callback, is public).
 */
@Mixin(value = KeyboardHandler.class, remap = false)
public interface KeyboardHandlerJoueurAccess
{
    @Invoker("charTyped")
    void interregne$charTyped(long window, int codePoint, int modifiers);
}
