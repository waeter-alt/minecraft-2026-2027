package fr.kodistan.interregne.mixin.client;

import net.minecraft.client.MouseHandler;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Accessor;
import org.spongepowered.asm.mixin.gen.Invoker;

/**
 * {@code JoueurDirect}: the GLFW mouse callbacks themselves (the path a real mouse takes), and the grab state it fakes
 * in a hidden window, where the real cursor is never captured.
 */
@Mixin(value = MouseHandler.class, remap = false)
public interface MouseHandlerJoueurAccess
{
    @Invoker("onPress")
    void interregne$onPress(long window, int button, int action, int modifiers);

    @Invoker("onMove")
    void interregne$onMove(long window, double x, double y);

    @Invoker("onScroll")
    void interregne$onScroll(long window, double xOffset, double yOffset);

    @Accessor("mouseGrabbed")
    void interregne$setGrabbed(boolean grabbed);

    @Accessor("xpos")
    void interregne$setX(double x);

    @Accessor("ypos")
    void interregne$setY(double y);

    @Accessor("ignoreFirstMove")
    void interregne$setIgnoreFirstMove(boolean ignore);
}
