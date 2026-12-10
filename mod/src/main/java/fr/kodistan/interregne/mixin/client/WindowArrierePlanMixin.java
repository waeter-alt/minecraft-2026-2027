package fr.kodistan.interregne.mixin.client;

import com.mojang.blaze3d.platform.Window;
import fr.kodistan.interregne.client.dev.ArrierePlan;
import org.lwjgl.glfw.GLFW;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/**
 * Background mode: the last window hints before the window is created. Only effective with NeoForge's early window
 * off (earlyWindowControl = false in fml.toml, written by the Gradle run task), since the early window is created by
 * the loader before any mixin applies; with it off, NeoForge's fallback creates the window right after these hints.
 */
@Mixin(value = Window.class, remap = false)
public abstract class WindowArrierePlanMixin
{
    @Inject(method = "<init>", at = @At(value = "INVOKE",
        target = "Lnet/neoforged/fml/loading/ImmediateWindowHandler;setupMinecraftWindow(Ljava/util/function/IntSupplier;Ljava/util/function/IntSupplier;Ljava/util/function/Supplier;Ljava/util/function/LongSupplier;)J"))
    private void interregne$cachee(final CallbackInfo ci)
    {
        if (ArrierePlan.ACTIF)
        {
            GLFW.glfwWindowHint(GLFW.GLFW_VISIBLE, GLFW.GLFW_FALSE);
            GLFW.glfwWindowHint(GLFW.GLFW_FOCUSED, GLFW.GLFW_FALSE);
            GLFW.glfwWindowHint(GLFW.GLFW_FOCUS_ON_SHOW, GLFW.GLFW_FALSE);
        }
    }
}
