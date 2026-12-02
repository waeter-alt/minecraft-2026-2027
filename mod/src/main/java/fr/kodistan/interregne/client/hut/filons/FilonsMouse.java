package fr.kodistan.interregne.client.hut.filons;

import com.mojang.blaze3d.platform.InputConstants;
import net.minecraft.client.Minecraft;
import org.lwjgl.glfw.GLFW;

/**
 * Takes the mouse for a game of Les filons: the cursor hidden and unbounded, with raw motion (the mouse's own counts, no
 * Windows acceleration) where the computer has it, while the hut window stays open.
 * <p>
 * Never through {@code MouseHandler.grabMouse()}: it closes the screen, and while Minecraft believes the mouse grabbed it
 * turns the camera with every move. Setting GLFW's cursor mode directly leaves {@code isMouseGrabbed()} false, so the
 * camera behind the window does not move. Whatever ends a game must {@link #release()} it, or the player is left without a
 * cursor: the end of the game, Escape, the window closing, the window losing focus.
 */
public final class FilonsMouse
{
    private static boolean captured;
    private static boolean raw;
    private static double lastX;
    private static double lastY;
    /** Frames left before counting moves: the jump to the centre must not move the crosshair. */
    private static int settle;

    private FilonsMouse()
    {
    }

    public static void capture()
    {
        final Minecraft mc = Minecraft.getInstance();
        final long window = mc.getWindow().getWindow();
        InputConstants.grabOrReleaseMouse(window, GLFW.GLFW_CURSOR_DISABLED, mc.getWindow().getScreenWidth() / 2.0, mc.getWindow().getScreenHeight() / 2.0);
        raw = InputConstants.isRawMouseInputSupported();
        if (raw)
        {
            InputConstants.updateRawMouseInput(window, true);
        }
        captured = true;
        settle = 3;
    }

    public static void release()
    {
        if (!captured)
        {
            return;
        }
        captured = false;
        final Minecraft mc = Minecraft.getInstance();
        final long window = mc.getWindow().getWindow();
        InputConstants.grabOrReleaseMouse(window, GLFW.GLFW_CURSOR_NORMAL, mc.getWindow().getScreenWidth() / 2.0, mc.getWindow().getScreenHeight() / 2.0);
        InputConstants.updateRawMouseInput(window, mc.options.rawMouseInput().get());
    }

    public static boolean captured()
    {
        return captured;
    }

    /**
     * Whether this computer gives raw mouse motion: without it Windows' acceleration bends the sensitivity.
     */
    public static boolean rawSupported()
    {
        return InputConstants.isRawMouseInputSupported();
    }

    /**
     * The mouse's move since the last call, in counts {x, y}; nothing while not captured.
     */
    public static double[] poll()
    {
        if (!captured)
        {
            return new double[2];
        }
        final Minecraft mc = Minecraft.getInstance();
        final double x = mc.mouseHandler.xpos();
        final double y = mc.mouseHandler.ypos();
        final double[] moved = settle > 0 ? new double[2] : new double[] {x - lastX, y - lastY};
        if (settle > 0)
        {
            settle--;
        }
        lastX = x;
        lastY = y;
        return moved;
    }
}
